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

    sealed interface LogoutResult { data object Done : LogoutResult; data class Unsent(val count: Int) : LogoutResult }
    data class SyncOutcome(val rejected: List<Rejected>)

    private fun api(base: String = this.base ?: throw ApiError(401, "session_expired")) = ServerApi(base) { prefs.getString("token", null) }

    private fun loadUser(): User? {
        if (prefs.getString("token", null) == null) return null
        val o = runCatching { JSONObject(prefs.getString("user", null) ?: return null) }.getOrNull() ?: return null
        return User(o.getLong("id"), o.getString("username"), o.getString("display_name"), o.getBoolean("is_admin"))
    }

    /** A 401 means the token is gone (signed out elsewhere, or disabled): forget it, keep the data until the user logs out. */
    private suspend fun <T> guarded(block: suspend () -> T): T = try { block() } catch (e: ApiError) {
        if (e.status == 401) { prefs.edit().remove("token").apply(); _signedIn.value = null }
        throw e
    }

    suspend fun login(base: String, username: String, password: String) {
        val b = ServerApi.normalize(base)
        val (token, user) = ServerApi(b) { null }.login(username.trim(), password, Build.MODEL ?: "Android")
        // a different account or server: the old copies belong to someone else
        if (this.base != b || prefs.getLong("user_id", -1) != user.id) wipeLocal()
        prefs.edit().putString("base", b).putString("token", token).putLong("user_id", user.id)
            .putString("user", JSONObject().put("id", user.id).put("username", user.username).put("display_name", user.displayName).put("is_admin", user.isAdmin).toString())
            .apply()
        _signedIn.value = user
        refreshMe()
    }

    /** Collections and their members; collections I was taken out of are dropped from the phone. */
    suspend fun refreshMe(): Me = guarded {
        val me = api().me()
        db.withTransaction {
            val revs = dao.collectionsNow().associate { it.id to it.rev }
            dao.upsertCollections(me.collections.map { it.copy(rev = revs[it.id] ?: 0) })
            val keep = me.collections.map { it.id }
            dao.dropTastingsExcept(keep); dao.dropBeersExcept(keep); dao.dropCollectionsExcept(keep)
        }
        _signedIn.value = me.user
        me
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
            val beers = dao.beersNow(c)
            val tastings = dao.tastingsNow(c)
            for (name in beers.flatMap { it.pendingAdd }.distinct()) {
                val f = library.imageFile(name)
                if (f.exists()) api.putImage(c, name, f) // a missing file is refused as missing_image, and the full pull below repairs it
            }
            var rejected = emptyList<Rejected>()
            var full = false
            if (ServerMerge.pending(beers, tastings)) {
                val sendB = beers.filter(ServerMerge::unsent)
                val sendT = tastings.filter(ServerMerge::unsent)
                val res = api.push(ServerJson.push(c, sendB, sendT))
                db.withTransaction {
                    val ab = ServerMerge.ackBeers(sendB.map { it.uid to it.edits }, dao.beersNow(c))
                    val at = ServerMerge.ackTastings(sendT.map { (it.beerUid to it.userId) to it.edits }, dao.tastingsNow(c))
                    dao.upsertBeers(ab.clear); dao.upsertTastings(at.clear)
                    at.remove.forEach { dao.deleteTasting(it.beerUid, it.userId) }
                    ab.remove.map { it.uid }.takeIf { it.isNotEmpty() }?.let { dao.deleteTastingsOf(it); dao.deleteBeers(it) }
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

    /** Sends what it can first. With changes still unsent and no [force], nothing is deleted. */
    suspend fun logout(force: Boolean): LogoutResult {
        if (_signedIn.value != null) for (c in dao.collectionsNow()) runCatching { sync(c.id) }
        val unsent = hasUnsent()
        if (unsent > 0 && !force) return LogoutResult.Unsent(unsent)
        runCatching { api().logout() }
        wipeLocal()
        prefs.edit().clear().apply()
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

    /** Saves the shared facts and, when [withTasting], my tasting from the edit form's [beer]. */
    suspend fun save(c: Long, row: ServerRow?, beer: Beer, withTasting: Boolean) = db.withTransaction {
        val old = row?.source?.let { dao.beer(it.uid) }
        val fields = diffBeer(old, beer)
        val oldImages = old?.images.orEmpty()
        val added = beer.images - oldImages.toSet()
        val removed = oldImages - beer.images.toSet()
        if (fields.isNotEmpty() || added.isNotEmpty() || removed.isNotEmpty()) {
            val base = old ?: ServerBeer(uid = beer.uid, collectionId = c, createdBy = me)
            dao.upsertBeer(base.copy(
                name = beer.name, brewery = beer.brewery, style = beer.style, country = beer.country, abv = beer.abv, ibu = beer.ibu,
                blg = beer.blg, ebc = beer.ebc, bottleSize = beer.bottleSize, barcode = beer.barcode, images = beer.images,
                dirty = addDirty(base.dirty, fields),
                pendingAdd = (base.pendingAdd + added).distinct() - removed.toSet(),
                pendingRemove = (base.pendingRemove + removed).distinct() - added.toSet(),
                edits = base.edits + 1,
            ))
        }
        if (!withTasting) return@withTransaction
        val oldT = dao.tasting(beer.uid, me)
        val tf = diffTasting(oldT?.takeUnless { it.pendingDelete }, beer)
        if (tf.isEmpty() && oldT?.pendingDelete != true) return@withTransaction
        val t = oldT ?: ServerTasting(beerUid = beer.uid, userId = me, collectionId = c)
        dao.upsertTasting(t.copy(
            rating = beer.rating, notes = beer.notes, date = beer.date, place = beer.place, lat = beer.lat, lng = beer.lng,
            count = beer.count, price = beer.price, currency = beer.currency, wish = beer.wish,
            dirty = addDirty(t.dirty, if (t.pendingDelete) ServerImport.TASTING_FIELDS.split(',').toSet() else tf),
            pendingDelete = false, edits = t.edits + 1,
        ))
    }

    suspend fun removeMine(uid: String) = db.withTransaction {
        val t = dao.tasting(uid, me) ?: return@withTransaction
        if (t.rev == 0L) dao.deleteTasting(uid, me) // never reached the server
        else dao.upsertTasting(t.copy(pendingDelete = true, dirty = "", edits = t.edits + 1))
    }

    suspend fun deleteBeer(uid: String) = db.withTransaction {
        val b = dao.beer(uid) ?: return@withTransaction
        if (b.rev == 0L) { dao.deleteTastingsOf(listOf(uid)); dao.deleteBeers(listOf(uid)) }
        else dao.upsertBeer(b.copy(pendingDelete = true, edits = b.edits + 1))
    }

    /** A planned import or first upload: photos get the server's names, rows go in as unsent local changes. */
    suspend fun applyImport(plan: ServerImport.Plan, photo: (String) -> String?) = db.withTransaction {
        for (item in plan.items) {
            item.beer?.let { b ->
                val names = item.images.mapNotNull(photo).distinct()
                dao.upsertBeer(b.copy(images = names, pendingAdd = names))
            }
            item.tasting?.let { dao.upsertTasting(it) }
        }
    }

    companion object {
        private fun ServerBeer.value(f: String): Any? = when (f) {
            "name" -> name; "brewery" -> brewery; "style" -> style; "country" -> country; "abv" -> abv; "ibu" -> ibu; "blg" -> blg
            "ebc" -> ebc; "bottle_size" -> bottleSize; "barcode" -> barcode; else -> error(f)
        }
        private fun Beer.beerValue(f: String): Any? = when (f) {
            "name" -> name; "brewery" -> brewery; "style" -> style; "country" -> country; "abv" -> abv; "ibu" -> ibu; "blg" -> blg
            "ebc" -> ebc; "bottle_size" -> bottleSize; "barcode" -> barcode; else -> error(f)
        }
        private fun ServerTasting.value(f: String): Any? = when (f) {
            "rating" -> rating; "notes" -> notes; "date" -> date; "place" -> place; "lat" -> lat; "lng" -> lng; "count" -> count
            "price" -> price; "currency" -> currency; "wish" -> wish; else -> error(f)
        }
        private fun Beer.tastingValue(f: String): Any? = when (f) {
            "rating" -> rating; "notes" -> notes; "date" -> date; "place" -> place; "lat" -> lat; "lng" -> lng; "count" -> count
            "price" -> price; "currency" -> currency; "wish" -> wish; else -> error(f)
        }

        /** API names of the shared fields [new] changes; everything for a beer not on the phone yet. */
        fun diffBeer(old: ServerBeer?, new: Beer): Set<String> =
            ServerImport.BEER_FIELDS.split(',').filter { old == null || old.value(it) != new.beerValue(it) }.toSet()

        fun diffTasting(old: ServerTasting?, new: Beer): Set<String> =
            ServerImport.TASTING_FIELDS.split(',').filter { old == null || old.value(it) != new.tastingValue(it) }.toSet()

        fun addDirty(dirty: String, more: Set<String>) = (ServerJson.fields(dirty) + more).distinct().joinToString(",")
    }
}
