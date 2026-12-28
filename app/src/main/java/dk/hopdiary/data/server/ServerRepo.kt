package dk.hopdiary.data.server

import android.content.Context
import android.os.Build
import androidx.room.withTransaction
import dk.hopdiary.data.Beer
import dk.hopdiary.data.BeerDb
import dk.hopdiary.data.Library
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject

/**
 * The phone's side of the server: sign-in, local edits queued as unsent fields, and sync (upload photos, push, confirm,
 * pull, fetch photos). Edits are written locally at once and work offline; [sync] sends them when there is a connection.
 * The token lives in the "server" preferences, which Android's backup leaves out (res/xml/backup_rules.xml).
 */
class ServerRepo(ctx: Context, private val library: Library) {
    private val db = BeerDb.get(ctx)
    val dao = db.server()
    private val prefs = ctx.getSharedPreferences("server", Context.MODE_PRIVATE)
    private val lock = Mutex()

    private val _signedIn = MutableStateFlow(loadUser())
    val signedIn: StateFlow<User?> = _signedIn
    val base: String? get() = prefs.getString("base", null)
    val collections = dao.collections()
    private val _sending = MutableStateFlow(prefs.getString("me", null)?.let { runCatching { ServerJson.parseMe(it).sending }.getOrNull() } ?: Sending())
    /** Where beers can be sent, and the requests waiting or answered, as of the last [refreshMe]. */
    val sending: StateFlow<Sending> = _sending

    sealed interface LogoutResult { data object Done : LogoutResult; data class Unsent(val count: Int) : LogoutResult }
    data class SyncOutcome(val rejected: List<Rejected>)

    private fun api(base: String = this.base ?: throw ApiError(401, "session_expired")) = ServerApi(base) { prefs.getString("token", null) }

    private fun loadUser(): User? {
        if (prefs.getString("token", null) == null) return null
        val o = runCatching { JSONObject(prefs.getString("user", null) ?: return null) }.getOrNull() ?: return null
        return User(o.getLong("id"), o.getString("username"), o.getString("display_name"), o.getBoolean("is_admin"), o.optBoolean("can_proxy"))
    }

    /** A 401 means the token is gone (signed out elsewhere, or disabled): forget it, keep the data until the user logs out. */
    private suspend fun <T> guarded(block: suspend () -> T): T = try { block() } catch (e: ApiError) {
        if (e.status == 401) { prefs.edit().remove("token").apply(); _signedIn.value = null }
        throw e
    }

    /**
     * Returns 0 when signed in. A different account or server means the old copies belong to someone else and go; while they
     * hold unsent changes, nothing happens and their count is returned, so the user decides first (log out and delete).
     */
    suspend fun login(base: String, username: String, password: String): Int {
        val b = ServerApi.normalize(base)
        val (token, user) = ServerApi(b) { null }.login(username.trim(), password, Build.MODEL ?: "Android")
        val other = this.base != null && (this.base != b || prefs.getLong("user_id", -1) != user.id)
        if (other) {
            val unsent = hasUnsent()
            if (unsent > 0) { runCatching { ServerApi(b) { token }.logout() }; return unsent }
            wipeLocal()
        }
        prefs.edit().putString("base", b).putString("token", token).putLong("user_id", user.id)
            .putString("user", JSONObject().put("id", user.id).put("username", user.username).put("display_name", user.displayName).put("is_admin", user.isAdmin).put("can_proxy", user.canProxy).toString())
            .apply()
        _signedIn.value = user
        refreshMe()
        return 0
    }

    /** Collections and their members; collections I was taken out of are dropped from the phone. */
    suspend fun refreshMe(): Me = guarded {
        val raw = api().me()
        val me = ServerJson.parseMe(raw)
        db.withTransaction {
            val revs = dao.collectionsNow().associate { it.id to it.rev }
            dao.upsertCollections(me.collections.map { it.copy(rev = revs[it.id] ?: 0) })
            val keep = me.collections.map { it.id }
            dao.dropTastingsExcept(keep); dao.dropBeersExcept(keep); dao.dropCollectionsExcept(keep)
        }
        _signedIn.value = me.user
        prefs.edit().putString("ai", me.ai).putString("me", raw).apply()
        _sending.value = me.sending
        // the rights can change on the server (can_proxy is set by an administrator): keep the stored copy in step
        prefs.getString("user", null)?.let { s -> prefs.edit().putString("user", JSONObject(s).put("is_admin", me.user.isAdmin).put("can_proxy", me.user.canProxy).toString()).apply() }
        me
    }

    /** The server's AI key, for label reading and web search, while signed in to a server that has one (as of the last refresh). */
    fun ai(): dk.hopdiary.data.Vision.Ai? {
        val name = prefs.getString("ai", null) ?: return null
        if (_signedIn.value == null) return null
        return object : dk.hopdiary.data.Vision.Ai {
            override val label = name
            override suspend fun read(jpeg: ByteArray) = remote { api().readLabel(jpeg) }
            override suspend fun search(q: dk.hopdiary.data.Vision.Query) = remote { api().searchWeb(q) }
            private suspend fun remote(block: suspend () -> dk.hopdiary.data.Vision.Label) =
                try { guarded(block) } catch (e: ApiError) { throw ServerJson.aiError(e) }
        }
    }

    /** The collection as the list shows it, for planning an import against it. */
    suspend fun rowsNow(c: Long): List<ServerRow> =
        ServerView.rows(dao.beersNow(c), dao.tastingsNow(c), me, ServerView.members(dao.collection(c)))

    suspend fun hasUnsent(collection: Long? = null): Int {
        val beers = if (collection == null) dao.allBeersNow() else dao.beersNow(collection)
        val tastings = if (collection == null) dao.allTastingsNow() else dao.tastingsNow(collection)
        return beers.count(ServerMerge::unsent) + tastings.count(ServerMerge::unsent)
    }

    suspend fun sync(c: Long): SyncOutcome = lock.withLock {
        guarded {
            val api = api()
            // a photo gone from the phone, or one the server refuses (not a JPEG, too large), leaves its beer instead of
            // blocking every later sync; the rest of the beer is still sent
            val bad = mutableSetOf<String>()
            for (name in dao.beersNow(c).flatMap { it.pendingAdd }.distinct()) {
                val f = library.imageFile(name)
                if (!f.exists()) bad += name
                else try { api.putImage(c, name, f) } catch (e: ApiError) { if (e.status in 400..499 && e.status != 401) bad += name else throw e }
            }
            if (bad.isNotEmpty()) db.withTransaction { dao.upsertBeers(ServerMerge.withoutPhotos(dao.beersNow(c), bad)) }
            val beers = dao.beersNow(c)
            val tastings = dao.tastingsNow(c)
            var rejected = emptyList<Rejected>()
            var full = false
            if (ServerMerge.pending(beers, tastings)) {
                val sendB = beers.filter(ServerMerge::unsent)
                val sendT = tastings.filter(ServerMerge::unsent)
                val res = api.push(ServerJson.push(c, sendB, sendT))
                db.withTransaction {
                    val refused = res.rejected.associate { it.uid to it.reason }
                    val ab = ServerMerge.ackBeers(sendB.map { it.uid to it.edits }, dao.beersNow(c), refused)
                    val keep = sendB.filter { it.rev == 0L && it.uid in refused }.map { it.uid }.toSet()
                    val at = ServerMerge.ackTastings(sendT.map { (it.beerUid to it.userId) to it.edits }, dao.tastingsNow(c), keep)
                    dao.upsertBeers(ab.clear); dao.upsertTastings(at.clear)
                    at.remove.forEach { dao.deleteTasting(it.beerUid, it.userId) }
                    ab.remove.map { it.uid }.takeIf { it.isNotEmpty() }?.let { dao.deleteTastingsOf(it); dao.deleteBeers(it) }
                    // the full pull is needed even if this sync stops before it: the next one starts from zero
                    if (refused.isNotEmpty()) dao.collection(c)?.let { dao.upsertCollection(it.copy(rev = 0)) }
                }
                rejected = res.rejected
                full = ServerMerge.needsFullPull(res)
            }
            val since = if (full) 0L else dao.collection(c)?.rev ?: 0L
            val pull = api.pull(c, since)
            db.withTransaction {
                val ch = ServerMerge.applyPull(dao.beersNow(c), dao.tastingsNow(c), pull, full = since == 0L)
                dao.upsertBeers(ch.upsertBeers); dao.upsertTastings(ch.upsertTastings)
                ch.deleteTastings.forEach { (uid, user) -> dao.deleteTasting(uid, user) }
                if (ch.deleteBeers.isNotEmpty()) dao.deleteBeers(ch.deleteBeers.toList())
                dao.collection(c)?.let { dao.upsertCollection(it.copy(rev = pull.rev)) }
            }
            for (name in dao.beersNow(c).flatMap { it.images }.distinct()) {
                val f = library.imageFile(name)
                if (!f.exists()) runCatching { api.getImage(c, name, f) } // one missing photo must not stop the sync
            }
            SyncOutcome(rejected)
        }
    }

    /** Moves or copies my beers [uids] to another collection on the server; both are synced before (unsent edits go along) and after. */
    suspend fun transfer(from: Long, to: Long, uids: List<String>, move: Boolean, onProgress: (Int, Int) -> Unit): ServerTransfer.Result {
        sync(from); sync(to)
        return try {
            lock.withLock {
                guarded {
                    val api = api()
                    ServerTransfer.run(object : ServerTransfer.Remote {
                        override suspend fun rows(c: Long) = api.pull(c, 0).let { ServerView.rows(it.beers, it.tastings, me, emptyMap()) }
                        override suspend fun photo(from: Long, to: Long, name: String): Boolean {
                            val f = library.imageFile(name)
                            if (!f.exists()) try { api.getImage(from, name, f) } catch (e: ApiError) { if (e.status == 404) return false; throw e }
                            api.putImage(to, name, f)
                            return true
                        }
                        override suspend fun push(json: String) = api.push(json).rejected
                    }, me, from, to, uids, move, onProgress = onProgress)
                }
            }
        } finally { runCatching { sync(from); sync(to) } } // the next sync catches up
    }

    /** Offers my beers [uids] to a collection someone else owns; unsent edits go to the server first. The number sent. */
    suspend fun sendRequest(from: Long, to: Long, uids: List<String>, move: Boolean): Int {
        sync(from)
        return guarded { api().sendRequest(from, to, uids, move) }.also { runCatching { refreshMe() } }
    }
    suspend fun requestBeers(id: Long) = guarded { api().request(id) }
    suspend fun answerRequest(id: Long, approve: Boolean) = try { guarded { api().answerRequest(id, approve) } } finally { runCatching { refreshMe() } }
    suspend fun removeRequest(id: Long) = try { guarded { api().removeRequest(id) } } finally { runCatching { refreshMe() } }

    /** Sends what it can first. With changes still unsent and no [force], nothing is deleted. */
    suspend fun logout(force: Boolean): LogoutResult {
        if (_signedIn.value != null) for (c in dao.collectionsNow()) runCatching { sync(c.id) }
        val unsent = hasUnsent()
        if (unsent > 0 && !force) return LogoutResult.Unsent(unsent)
        runCatching { api().logout() }
        wipeLocal()
        prefs.edit().clear().apply()
        _sending.value = Sending()
        _signedIn.value = null
        return LogoutResult.Done
    }

    private suspend fun wipeLocal() {
        val local = library.dao.snapshot().flatMap { it.images }.toSet() // the phone's own collection keeps its photos
        library.deleteImages(dao.allBeersNow().flatMap { it.images + it.pendingAdd }.filterNot { it in local })
        dao.clearAll()
    }

    // ---- local edits: written at once, sent by the next sync ----

    private val me get() = _signedIn.value?.id ?: prefs.getLong("user_id", -1)

    /**
     * Saves the shared facts and, when [withTasting], my tasting from the edit form's [beer]. [original] is the beer as the
     * editor opened it: only what differs from it is mine to send, so a change another member made meanwhile stays.
     */
    suspend fun save(c: Long, row: ServerRow?, original: Beer?, beer: Beer, withTasting: Boolean) = db.withTransaction {
        val old = row?.source?.let { dao.beer(it.uid) }
        val base = old ?: ServerBeer(uid = beer.uid, collectionId = c, createdBy = me)
        val from = original.takeIf { old != null }
        val (edited, fields) = if (from == null) applyBeerEdit(base, Beer(), beer).let { it.first to ServerImport.BEER_FIELDS.split(',').toSet() }
            else applyBeerEdit(base, from, beer)
        val added = beer.images - from?.images.orEmpty().toSet()
        val removed = from?.images.orEmpty() - beer.images.toSet()
        if (fields.isNotEmpty() || added.isNotEmpty() || removed.isNotEmpty()) {
            dao.upsertBeer(ServerImport.clean(edited.copy(
                dirty = addDirty(base.dirty, fields),
                pendingAdd = (base.pendingAdd + added).distinct() - removed.toSet(),
                pendingRemove = (base.pendingRemove + removed).distinct() - added.toSet(),
                edits = base.edits + 1,
            )))
        }
        if (!withTasting) return@withTransaction
        val oldT = dao.tasting(beer.uid, me)
        val fresh = oldT == null || oldT.pendingDelete || from == null || row?.mine == null
        val t = oldT ?: ServerTasting(beerUid = beer.uid, userId = me, collectionId = c)
        val (editedT, tf) = if (fresh) applyTastingEdit(t, Beer(), beer).first to ServerImport.TASTING_FIELDS.split(',').toSet()
            else applyTastingEdit(t, from!!, beer)
        if (tf.isEmpty()) return@withTransaction
        dao.upsertTasting(ServerImport.clean(editedT.copy(dirty = addDirty(t.dirty, tf), pendingDelete = false, edits = t.edits + 1)))
    }

    suspend fun removeMine(uid: String) = db.withTransaction {
        val t = dao.tasting(uid, me) ?: return@withTransaction
        if (t.rev == 0L) dao.deleteTasting(uid, me) // never reached the server
        else dao.upsertTasting(t.copy(pendingDelete = true, dirty = "", edits = t.edits + 1))
    }

    /** Another member's vote, entered for them: written at once, sent by the next sync. 0 removes it. */
    suspend fun setVote(c: Long, uid: String, userId: Long, rating: Double) = db.withTransaction {
        if (rating <= 0) return@withTransaction removeVote(uid, userId)
        dao.upsertTasting(ServerImport.clean(vote(dao.tasting(uid, userId), uid, userId, c, rating, java.time.LocalDate.now().toString())))
    }

    suspend fun removeVote(uid: String, userId: Long) = db.withTransaction {
        val t = dao.tasting(uid, userId) ?: return@withTransaction
        unvote(t)?.let { dao.upsertTasting(it) } ?: dao.deleteTasting(uid, userId)
    }

    suspend fun deleteBeer(uid: String) = db.withTransaction {
        val b = dao.beer(uid) ?: return@withTransaction
        if (b.rev == 0L) { dao.deleteTastingsOf(listOf(uid)); dao.deleteBeers(listOf(uid)) }
        else dao.upsertBeer(b.copy(pendingDelete = true, edits = b.edits + 1))
    }

    /** A planned import or first upload: photos get the server's names, rows go in as unsent local changes. */
    suspend fun applyImport(plan: ServerImport.Plan, photo: (String) -> String?) = db.withTransaction {
        for (item in plan.items) {
            val names = item.images.mapNotNull(photo).distinct()
            if (item.beer != null) dao.upsertBeer(item.beer.copy(images = names, pendingAdd = names))
            else if (names.isNotEmpty()) dao.beer(item.uid)?.let { b -> // on the phone already, without photos
                dao.upsertBeer(b.copy(images = (b.images + names).distinct(), pendingAdd = (b.pendingAdd + names).distinct(),
                    pendingRemove = b.pendingRemove - names.toSet(), edits = b.edits + 1))
            }
            item.tasting?.let { dao.upsertTasting(it) }
        }
    }

    companion object {
        internal fun ServerBeer.value(f: String): Any? = when (f) {
            "name" -> name; "brewery" -> brewery; "style" -> style; "country" -> country; "abv" -> abv; "ibu" -> ibu; "blg" -> blg
            "ebc" -> ebc; "bottle_size" -> bottleSize; "barcode" -> barcode; else -> error(f)
        }
        private fun Beer.beerValue(f: String): Any? = when (f) {
            "name" -> name; "brewery" -> brewery; "style" -> style; "country" -> country; "abv" -> abv; "ibu" -> ibu; "blg" -> blg
            "ebc" -> ebc; "bottle_size" -> bottleSize; "barcode" -> barcode; else -> error(f)
        }
        internal fun ServerTasting.value(f: String): Any? = when (f) {
            "rating" -> rating; "notes" -> notes; "date" -> date; "place" -> place; "lat" -> lat; "lng" -> lng; "count" -> count
            "price" -> price; "currency" -> currency; "wish" -> wish; "tags" -> tags; "buy_again" -> buyAgain; "occasion" -> occasion; else -> error(f)
        }
        private fun Beer.tastingValue(f: String): Any? = when (f) {
            "rating" -> rating; "notes" -> notes; "date" -> date; "place" -> place; "lat" -> lat; "lng" -> lng; "count" -> count
            "price" -> price; "currency" -> currency; "wish" -> wish; "tags" -> tags; "buy_again" -> buyAgain; "occasion" -> occasion; else -> error(f)
        }

        /** API names of the shared fields [new] changes; everything for a beer not on the phone yet. */
        fun diffBeer(old: ServerBeer?, new: Beer): Set<String> =
            ServerImport.BEER_FIELDS.split(',').filter { old == null || old.value(it) != new.beerValue(it) }.toSet()

        fun diffTasting(old: ServerTasting?, new: Beer): Set<String> =
            ServerImport.TASTING_FIELDS.split(',').filter { old == null || old.value(it) != new.tastingValue(it) }.toSet()

        private fun ServerBeer.with(f: String, b: Beer) = when (f) {
            "name" -> copy(name = b.name); "brewery" -> copy(brewery = b.brewery); "style" -> copy(style = b.style)
            "country" -> copy(country = b.country); "abv" -> copy(abv = b.abv); "ibu" -> copy(ibu = b.ibu); "blg" -> copy(blg = b.blg)
            "ebc" -> copy(ebc = b.ebc); "bottle_size" -> copy(bottleSize = b.bottleSize); "barcode" -> copy(barcode = b.barcode); else -> error(f)
        }
        private fun ServerTasting.with(f: String, b: Beer) = when (f) {
            "rating" -> copy(rating = b.rating); "notes" -> copy(notes = b.notes); "date" -> copy(date = b.date); "place" -> copy(place = b.place)
            "lat" -> copy(lat = b.lat); "lng" -> copy(lng = b.lng); "count" -> copy(count = b.count); "price" -> copy(price = b.price)
            "currency" -> copy(currency = b.currency); "wish" -> copy(wish = b.wish); "tags" -> copy(tags = b.tags)
            "buy_again" -> copy(buyAgain = b.buyAgain); "occasion" -> copy(occasion = b.occasion); else -> error(f)
        }

        /** [fresh] with the shared fields and photos that [form] changed against [original]; the changed field names. */
        fun applyBeerEdit(fresh: ServerBeer, original: Beer, form: Beer): Pair<ServerBeer, Set<String>> {
            val fields = ServerImport.BEER_FIELDS.split(',').filter { original.beerValue(it) != form.beerValue(it) }.toSet()
            val removed = original.images - form.images.toSet()
            val images = (fresh.images - removed.toSet() + (form.images - original.images.toSet())).distinct()
            return fields.fold(fresh) { r, f -> r.with(f, form) }.copy(images = images) to fields
        }

        fun applyTastingEdit(fresh: ServerTasting, original: Beer, form: Beer): Pair<ServerTasting, Set<String>> {
            val fields = ServerImport.TASTING_FIELDS.split(',').filter { original.tastingValue(it) != form.tastingValue(it) }.toSet()
            return fields.fold(fresh) { r, f -> r.with(f, form) } to fields
        }

        /**
         * A vote on [old] (null: none yet). A new one gets the rating and [today]; otherwise only the rating changes, so their notes
         * stay. One removed here but not yet sent comes back as new, keeping its rev so a later remove still reaches the server.
         */
        fun vote(old: ServerTasting?, uid: String, userId: Long, c: Long, rating: Double, today: String): ServerTasting = when {
            old == null -> ServerTasting(beerUid = uid, userId = userId, collectionId = c, rating = rating, date = today, dirty = "rating,date", edits = 1)
            old.pendingDelete -> old.copy(rating = rating, date = today, pendingDelete = false, dirty = "rating,date", edits = old.edits + 1)
            else -> old.copy(rating = rating, wish = false, dirty = addDirty(old.dirty, setOf("rating")), edits = old.edits + 1) // the server clears wish too
        }

        /** Without the vote: a tasting with more in it keeps the rest; one holding only the vote goes (null: never sent, drop it here). */
        fun unvote(t: ServerTasting): ServerTasting? {
            val more = t.notes.isNotBlank() || t.place.isNotBlank() || t.price != null || t.lat != null || t.currency.isNotBlank() || t.wish || t.count > 1 ||
                t.tags.isNotBlank() || t.buyAgain != null || t.occasion.isNotEmpty()
            return when {
                more -> t.copy(rating = 0.0, dirty = addDirty(t.dirty, setOf("rating")), edits = t.edits + 1)
                t.rev == 0L -> null
                else -> t.copy(pendingDelete = true, dirty = "", edits = t.edits + 1)
            }
        }

        fun addDirty(dirty: String, more: Set<String>) = (ServerJson.fields(dirty) + more).distinct().joinToString(",")
    }
}
