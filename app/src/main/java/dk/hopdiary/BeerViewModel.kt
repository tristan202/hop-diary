package dk.hopdiary

import dk.hopdiary.ui.texts
import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dk.hopdiary.data.Beer
import dk.hopdiary.data.Library
import dk.hopdiary.data.Places
import dk.hopdiary.data.Updater
import dk.hopdiary.ui.ThemeMode
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.ExperimentalCoroutinesApi
import dk.hopdiary.data.server.ApiError
import dk.hopdiary.data.server.ServerImport
import dk.hopdiary.data.server.ServerRepo
import dk.hopdiary.data.server.ServerView
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import java.text.Collator
import java.util.Locale

enum class Sort(@androidx.annotation.StringRes val label: Int) { NEWEST(R.string.sort_newest), BEST(R.string.sort_best), NAME(R.string.sort_name), BREWERY(R.string.sort_brewery),
    STRONGEST(R.string.sort_strongest), MOST(R.string.sort_most) }

data class Stats(val beers: Int, val countries: Int, val tastings: Int, val avgRating: Double?)

/** Which collection the app shows: the phone's own, or one of the server's. */
sealed interface Source {
    data object Local : Source
    data class Server(val id: Long) : Source
}

class BeerViewModel(app: Application) : AndroidViewModel(app) {
    val library = Library(app)
    val server = ServerRepo(app, library)
    val query = MutableStateFlow("")
    val sort = MutableStateFlow(Sort.NEWEST)

    private val _source = MutableStateFlow(prefs.getLong("source", -1).let { if (it < 0) Source.Local else Source.Server(it) })
    /** The phone's collection unless signed in and a server collection is chosen. */
    val source = combine(_source, server.signedIn) { s, u -> if (u == null) Source.Local else s }
        .stateIn(viewModelScope, SharingStarted.Eagerly, Source.Local)
    fun setSource(s: Source) {
        picked.value = null
        _source.value = s
        prefs.edit().putLong("source", (s as? Source.Server)?.id ?: -1).apply()
        syncServer()
    }
    /** The beers (uids) chosen to be moved or copied to another collection; null = not choosing. */
    val picked = MutableStateFlow<Set<String>?>(null)
    val collections = server.collections.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Server collections only: the beers with average, my tasting and the others'. Null for the phone's collection. */
    @OptIn(ExperimentalCoroutinesApi::class)
    // source and signedIn update one after the other, so either may be ahead of the other here
    val rows = combine(source, server.signedIn) { s, u -> if (s is Source.Server && u != null) s.id to u.id else null }.flatMapLatest { sel ->
        if (sel == null) flowOf(null)
        else combine(server.dao.beers(sel.first), server.dao.tastings(sel.first), server.collections, server.sending) { b, t, cols, sending ->
            ServerView.rows(b, t, sel.second, sending.guests[sel.first].orEmpty() + ServerView.members(cols.firstOrNull { it.id == sel.first }))
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Every beer of the chosen collection in the list's shape (for a server collection: shared facts + my tasting). */
    @OptIn(ExperimentalCoroutinesApi::class)
    val all = source.flatMapLatest { s -> if (s == Source.Local) library.dao.all() else rows.map { r -> r?.map { it.beer } } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Stats, map, calendar and achievements of a server collection: my tastings, or the whole collection's. */
    val scopeAll = MutableStateFlow(prefs.getBoolean("scope_all", false))
    fun setScopeAll(v: Boolean) { scopeAll.value = v; prefs.edit().putBoolean("scope_all", v).apply() }
    fun row(id: Long) = rows.value?.firstOrNull { it.beer.id == id }
    private val collator = Collator.getInstance(Locale.getDefault())
    val wishlist = MutableStateFlow(false) // which list the main screen shows
    /** Tasted beers only: what stats, map, calendar and achievements are about. */
    val tasted = combine(all, rows, scopeAll) { l, r, a -> if (r != null) ServerView.tasted(r, a) else l?.filter { !it.wish } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)
    /** What the filter menus offer: taken from the list being shown (collection or wishlist). */
    val filterOptions = combine(all, wishlist) { l, w -> dk.hopdiary.data.ListFilter.options(l.orEmpty().filter { it.wish == w }) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, dk.hopdiary.data.ListFilter.options(emptyList()))
    val wishCount = all.map { l -> l.orEmpty().count { it.wish } }.stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    /** null until the database has loaded. */
    val filter = MutableStateFlow(dk.hopdiary.data.ListFilter())
    val beers = combine(all, query, sort, wishlist, filter) { list, q, s, w, f ->
        list?.filter { b -> b.wish == w && f.matches(b) && (q.isBlank() || listOf(b.name, b.brewery, b.style, b.country, b.place, b.notes, b.barcode).any { it.contains(q.trim(), ignoreCase = true) }) }
            ?.sortedWith(
                when (s) {
                    Sort.NEWEST -> compareByDescending<Beer> { it.date }.thenByDescending { it.id }
                    Sort.BEST -> compareByDescending { it.rating }
                    Sort.NAME -> compareBy(collator) { it.name }
                    Sort.BREWERY -> compareBy(collator) { it.brewery }
                    Sort.STRONGEST -> compareByDescending<Beer> { it.abv ?: -1.0 }.thenBy(collator) { it.name }
                    Sort.MOST -> compareByDescending<Beer> { it.count }.thenBy(collator) { it.name }
                }
            )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val stats = tasted.map { l ->
        val list = l.orEmpty()
        val rated = list.filter { it.rating > 0 }
        Stats(list.size, list.map { it.country }.filter { it.isNotBlank() }.toSet().size, list.sumOf { it.count },
            rated.takeIf { it.isNotEmpty() }?.map { it.rating }?.average())
    }.stateIn(viewModelScope, SharingStarted.Eagerly, Stats(0, 0, 0, null))

    /** Only computed while the statistics screen is open. */
    val collection = tasted.map { dk.hopdiary.data.collectionStats(it.orEmpty()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Flavor words and "would buy again" for the statistics screen; every member's tastings in the whole-collection view. */
    val flavors = combine(all, rows, scopeAll) { l, r, a ->
        dk.hopdiary.data.flavorStats(if (r != null) ServerView.tastes(r, a)
            else l.orEmpty().filterNot { it.wish }.map { dk.hopdiary.data.Taste(it.tags, it.buyAgain, it.rating) })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages = _messages.receiveAsFlow()

    val achievements = tasted.filterNotNull().map { dk.hopdiary.data.achievements(it) }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    // announce each achievement once, when it is first unlocked (seen ids live in prefs, like the old app's "seen" column)
    init {
        viewModelScope.launch {
            achievements.filterNotNull().collect { list ->
                val prefs = app.getSharedPreferences("settings", 0)
                val seen = prefs.getStringSet("achievements_seen", emptySet()).orEmpty()
                val new = list.filter { it.done && it.id !in seen }
                if (new.isEmpty()) return@collect
                prefs.edit().putStringSet("achievements_seen", seen + new.map { it.id }).apply()
                _messages.send(
                    if (new.size == 1) str(R.string.ach_unlocked_one, new[0].texts(res).caption, plural(R.plurals.points, new[0].points))
                    else str(R.string.ach_unlocked_many, new.size, plural(R.plurals.points, new.sumOf { it.points }))
                )
            }
        }
    }

    /** Progress text while place names are being looked up for the map, else null. */
    val locating = MutableStateFlow<String?>(null)
    private var locateJob: kotlinx.coroutines.Job? = null
    private val notFound = mutableSetOf<String>() // place names the geocoder had no answer for, this session

    /** Gives beers that have a place name but no coordinates a position, one lookup per distinct place. */
    fun locatePlaces() {
        if (locateJob?.isActive == true) return
        val s = source.value
        locateJob = viewModelScope.launch {
            // in a shared collection only my own tastings can be written; others' places stay as their phones left them
            val list = if (s is Source.Server) rows.filterNotNull().first().filter { it.mine != null }.map { it.beer } else all.filterNotNull().first()
            val todo = list.filter { it.lat == null && it.place.isNotBlank() }
                .groupBy { listOf(it.place.trim(), it.country.trim()).filter(String::isNotEmpty).joinToString(", ") }
                .filterKeys { it !in notFound }
            var i = 0
            for ((query, beers) in todo) {
                locating.value = str(R.string.locating, ++i, todo.size)
                val p = Places.find(getApplication(), query)
                if (p == null) notFound += query
                else if (s is Source.Server) beers.forEach { b -> server.save(s.id, row(b.id), b, b.copy(lat = p.first, lng = p.second), true) }.also { syncSoon(s.id) }
                else beers.forEach { library.dao.upsert(it.copy(lat = p.first, lng = p.second)) }.also { changed = true }
            }
            locating.value = null
        }
    }

    fun beer(id: Long) = all.value?.firstOrNull { it.id == id }
    fun byBarcode(code: String) = all.value?.firstOrNull { it.barcode == code }

    val backup = MutableStateFlow(library.backupInfo())
    private var changed = false // since the last automatic backup

    fun save(beer: Beer, before: Beer?) = viewModelScope.launch {
        when (val s = source.value) {
            Source.Local -> { library.save(beer, before); changed = true }
            is Source.Server -> {
                val row = before?.let { row(it.id) }
                // like the web app: a tasting only when there is one already, the beer is new, it is a wish, or something was filled in
                val withTasting = row?.mine != null || row == null || beer.wish ||
                    beer.rating > 0 || beer.notes.isNotBlank() || beer.date.isNotEmpty() || beer.place.isNotBlank() ||
                    beer.tags.isNotBlank() || beer.buyAgain != null || beer.occasion.isNotEmpty()
                server.save(s.id, row, before, beer, withTasting)
                syncSoon(s.id)
            }
        }
    }
    fun delete(beer: Beer) = viewModelScope.launch {
        if (source.value == Source.Local) { library.delete(beer); changed = true }
        else { server.deleteBeer(beer.uid); syncSoon() }
        _messages.send(str(R.string.beer_deleted, beer.name))
    }
    fun removeMine(beer: Beer) = viewModelScope.launch { server.removeMine(beer.uid); syncSoon() }
    /** Another member's vote on [beer], entered for them; 0 removes it. */
    fun setVote(beer: Beer, userId: Long, rating: Double) {
        val c = (source.value as? Source.Server)?.id ?: return
        viewModelScope.launch { server.setVote(c, beer.uid, userId, rating); syncSoon(c) }
    }

    /** A move or copy under way ([done] of [all]), then its outcome in [text]. */
    data class Transfer(val done: Int = 0, val all: Int = 0, val text: String? = null)
    val transfer = MutableStateFlow<Transfer?>(null)

    /** Asks the owner of [to] to take the chosen beers; nothing changes until they do. */
    fun sendRequest(to: Long, owner: String, move: Boolean) {
        val from = (source.value as? Source.Server)?.id ?: return
        val uids = picked.value?.toList().orEmpty()
        if (uids.isEmpty()) return
        working { server.sendRequest(from, to, uids, move).let { n -> picked.value = null; str(R.string.request_sent, owner, n.toString()) } }
    }
    fun answerRequest(r: dk.hopdiary.data.server.Request, approve: Boolean) = working {
        val (done, kept) = server.answerRequest(r.id, approve)
        syncServer()
        if (!approve) null
        else listOfNotNull(str(R.string.request_added, r.collection, done.toString()), str(R.string.request_kept, kept.toString()).takeIf { kept > 0 }).joinToString("\n\n")
    }
    fun removeRequest(r: dk.hopdiary.data.server.Request) = working { server.removeRequest(r.id); null }
    /** The request's beers, one line each, or why they could not be fetched. */
    suspend fun requestBeers(id: Long): List<String> = runCatching { server.requestBeers(id) }.getOrElse { listOf(requestError(it)) }

    /** Runs [block] behind the dialog that stays until it is done, then shows its text; null just closes. */
    private fun working(block: suspend () -> String?) {
        if (transfer.value != null) return
        transfer.value = Transfer()
        viewModelScope.launch { transfer.value = runCatching { block() }.getOrElse(::requestError)?.let { Transfer(text = it) } }
    }
    private fun requestError(e: Throwable) = when ((e as? ApiError)?.code) {
        "nothing_to_send" -> str(R.string.nothing_to_send)
        "already_answered", "not_found" -> str(R.string.already_answered)
        else -> serverError(e)
    }

    fun transfer(to: Long, move: Boolean) {
        val from = (source.value as? Source.Server)?.id ?: return
        val uids = picked.value?.toList().orEmpty()
        if (uids.isEmpty() || transfer.value != null) return
        transfer.value = Transfer()
        viewModelScope.launch {
            val text = runCatching { server.transfer(from, to, uids, move) { n, all -> transfer.value = Transfer(n, all) } }
                .onSuccess { picked.value = null }
                .fold({ r ->
                    (listOfNotNull(str(if (move) R.string.moved_n else R.string.copied_n, r.done.toString()),
                        str(R.string.transfer_kept, r.kept.toString()).takeIf { r.kept > 0 }) + r.rejected.map(::rejectedText)).joinToString("\n\n")
                }, { serverError(it) + "\n\n" + str(R.string.transfer_stopped) })
            transfer.value = Transfer(text = text)
        }
    }

    private var syncDelay: kotlinx.coroutines.Job? = null
    private val syncWaiting = mutableSetOf<Long>()
    /**
     * After a save: wait a moment, so several quick edits go in one push. Only the wait is restarted by the next save; a sync
     * already under way runs to the end in its own job, so its confirmation and pull are never thrown away.
     */
    private fun syncSoon(c: Long? = (source.value as? Source.Server)?.id) {
        syncWaiting += c ?: return
        syncDelay?.cancel()
        syncDelay = viewModelScope.launch {
            kotlinx.coroutines.delay(3_000)
            val due = syncWaiting.toList().also { syncWaiting.clear() }
            viewModelScope.launch { due.forEach { syncServerNow(manual = false, c = it) } }
        }
    }

    /** Sync the chosen server collection; [manual] also reports network errors. */
    fun syncServer(manual: Boolean = false) { viewModelScope.launch { syncServerNow(manual) } }

    private suspend fun syncServerNow(manual: Boolean, c: Long? = (source.value as? Source.Server)?.id) {
        runCatching { server.sync(c ?: return) }
            .onSuccess { o ->
                dk.hopdiary.ui.photoVersion.intValue++
                o.rejected.map { it.reason }.distinct().forEach { _messages.send(rejectedText(it)) } }
            .onFailure { e ->
                when {
                    e is ApiError && e.status == 401 -> _messages.send(str(R.string.session_expired))
                    manual -> _messages.send(serverError(e))
                }
            }
    }

    private fun rejectedText(reason: String): String {
        @Suppress("DiscouragedApi") val id = res.getIdentifier("rejected_$reason", "string", getApplication<Application>().packageName)
        return if (id != 0) res.getString(id) else str(R.string.server_error, reason)
    }
    fun serverError(e: Throwable): String = when {
        e is ApiError && e.status == 0 -> str(R.string.network_error)
        e is ApiError && (e.code == "bad_login" || e.code == "too_many_attempts" || e.code == "session_expired") ->
            str(if (e.code == "bad_login") R.string.bad_login else if (e.code == "too_many_attempts") R.string.too_many_attempts else R.string.session_expired)
        e is ApiError -> str(R.string.server_error, e.code)
        else -> str(R.string.error_prefix, e.message ?: e.javaClass.simpleName)
    }

    fun setBackupTarget(uri: Uri?) = report {
        library.setBackupTarget(uri)
        if (uri == null) str(R.string.sync_turned_off)
        else syncLocked().let { o -> o.status + (o.changes?.let { ": $it" } ?: "") }
    }.also { it.invokeOnCompletion { backup.value = library.backupInfo() } }

    fun backupNow() = report { syncLocked().status }

    private val syncLock = kotlinx.coroutines.sync.Mutex()
    private suspend fun syncLocked() = syncLock.withLock { library.backupNow() }.also { backup.value = library.backupInfo() }

    /** On returning to the app: pick up what other phones have written to the shared file, and the server's news. */
    fun syncOnStart() {
        // the chosen collection, and any other with changes still waiting (edited offline, or left within the 3 seconds)
        if (server.signedIn.value != null) viewModelScope.launch {
            runCatching { server.refreshMe() }
            val chosen = (source.value as? Source.Server)?.id
            server.dao.collectionsNow().map { it.id }.filter { it == chosen || server.hasUnsent(it) > 0 }.forEach { syncServerNow(false, it) }
        }
        if (library.backupTarget() == null) return
        viewModelScope.launch { syncLocked().changes?.let { _messages.send(str(R.string.synced_changes, it)) } }
    }

    /** On leaving the app after changes: write them to the shared file. */
    fun autoBackup() {
        if (!changed || library.backupTarget() == null) return
        changed = false
        viewModelScope.launch { syncLocked() }
    }

    // import and export work on the chosen collection
    fun importFolder(uri: Uri) = report {
        when (val s = source.value) {
            is Source.Server -> library.readFolder(uri) { e, open -> importToServer(s.id, e, open) }
            Source.Local -> { changed = true; imported(library.importFolder(uri)) }
        }
    }
    fun importFile(uri: Uri) = report {
        when (val s = source.value) {
            is Source.Server -> library.readFile(uri) { e, open -> importToServer(s.id, e, open) }
            Source.Local -> { changed = true; imported(library.importFile(uri)) }
        }
    }
    fun export(uri: Uri) = report {
        // a server collection: my own beers and wishes, in the same Beer Library format
        val of = rows.value?.let { r -> ServerView.tasted(r, all = false) + r.filter { it.mine?.wish == true }.map { it.beer } }
        library.export(uri, of).let { str(R.string.backup_saved, plural(R.plurals.beers_count, it)) }
    }

    private suspend fun importToServer(c: Long, entries: List<dk.hopdiary.data.LegacyBackup.Entry>, open: (String) -> java.io.InputStream?): String {
        val plan = ServerImport.plan(entries, server.rowsNow(c), server.signedIn.value!!.id, c)
        val names = plan.items.flatMap { it.images }.distinct().associateWith { n -> open(n)?.use(library::savePhoto) }
        server.applyImport(plan) { names[it] }
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) { syncSoon(c) } // runs on the backup reader's IO thread
        return str(R.string.import_preview, plan.newBeers, plan.matched, plan.tastings)
    }

    // ---- server account (Settings) ----
    val loginError = MutableStateFlow<String?>(null)
    val serverBusy = MutableStateFlow(false)
    val serverStatus = MutableStateFlow("")
    /** Set when logging out would lose this many unsent changes; the settings screen asks first. */
    val unsent = MutableStateFlow<Int?>(null)
    /** After logging in with beers on the phone: offer to upload them to a collection. */
    val uploadOffer = MutableStateFlow(false)
    val serverBase get() = server.base
    val hasLocal = library.dao.all().map { it.isNotEmpty() }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private fun busy(block: suspend () -> Unit) = viewModelScope.launch {
        serverBusy.value = true
        try { block() } finally { serverBusy.value = false }
    }

    fun login(base: String, username: String, password: String) = busy {
        loginError.value = null
        runCatching { server.login(base, username, password) }
            .onSuccess { blocked ->
                when {
                    blocked > 0 -> unsent.value = blocked // the old account's unsent changes: the dialog offers to log out and delete
                    library.dao.snapshot().isNotEmpty() && server.dao.collectionsNow().isNotEmpty() -> uploadOffer.value = true
                }
            }
            .onFailure { loginError.value = serverError(it) }
    }

    fun logout(force: Boolean) = busy {
        unsent.value = null
        when (val r = server.logout(force)) {
            is ServerRepo.LogoutResult.Unsent -> unsent.value = r.count
            ServerRepo.LogoutResult.Done -> { serverStatus.value = ""; loginError.value = null }
        }
    }

    fun syncAll() = busy {
        serverStatus.value = runCatching {
            server.refreshMe()
            val rejected = server.dao.collectionsNow().flatMap { server.sync(it.id).rejected }
            dk.hopdiary.ui.photoVersion.intValue++
            rejected.map { it.reason }.distinct().forEach { _messages.send(rejectedText(it)) }
            str(R.string.synced_ok)
        }.getOrElse(::serverError)
    }

    /** The first upload: the phone's beers go into [c] by the import rule; the phone's own collection is left as it is. */
    fun uploadLocal(c: Long) = report {
        uploadOffer.value = false
        val plan = ServerImport.plan(ServerImport.localEntries(library.dao.snapshot()), server.rowsNow(c), server.signedIn.value!!.id, c)
        val names = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            plan.items.flatMap { it.images }.distinct()
                .associateWith { n -> library.imageFile(n).takeIf { it.exists() }?.inputStream()?.use(library::savePhoto) }
        }
        server.applyImport(plan) { names[it] }
        setSource(Source.Server(c))
        str(R.string.import_preview, plan.newBeers, plan.matched, plan.tastings)
    }

    private fun imported(r: dk.hopdiary.data.ImportResult) = listOfNotNull(
        str(R.string.imported, plural(R.plurals.beers_count, r.added)),
        plural(R.plurals.already_existed, r.skipped).takeIf { r.skipped > 0 },
        plural(R.plurals.images_missing, r.missingImages).takeIf { r.missingImages > 0 },
    ).joinToString(", ")

    private val prefs get() = getApplication<Application>().getSharedPreferences("settings", 0)
    val theme = MutableStateFlow(runCatching { ThemeMode.valueOf(prefs.getString("theme", null)!!) }.getOrDefault(ThemeMode.SYSTEM))
    fun setTheme(t: ThemeMode) { theme.value = t; prefs.edit().putString("theme", t.name).apply() }

    /** A newer release found on GitHub; the app offers to install it. */
    val update = MutableStateFlow<Updater.Release?>(null)
    val downloading = MutableStateFlow(false)

    private var updateChecked = false
    /** The automatic check runs once each time the app is started (not on coming back to it); [manual] (the About screen) always checks and reports the result. */
    fun checkForUpdate(manual: Boolean = false) = viewModelScope.launch {
        if (!manual && updateChecked) return@launch
        updateChecked = true
        runCatching { Updater.latest() }
            .onSuccess { r ->
                if (r != null && Updater.isNewer(r.version, BuildConfig.VERSION_NAME)) update.value = r
                else if (manual) _messages.send(str(R.string.update_none))
            }
            .onFailure { if (manual) _messages.send(str(R.string.update_failed, it.message ?: it.javaClass.simpleName)) }
    }

    fun installUpdate(r: Updater.Release) = viewModelScope.launch {
        update.value = null
        downloading.value = true
        runCatching { Updater.install(getApplication(), Updater.download(r, getApplication())) }
            .onFailure { _messages.send(str(R.string.update_failed, it.message ?: it.javaClass.simpleName)) }
        downloading.value = false
    }

    private val res get() = getApplication<Application>().resources
    private fun str(id: Int, vararg args: Any) = res.getString(id, *args)
    private fun plural(id: Int, n: Int) = res.getQuantityString(id, n, n)

    private fun report(block: suspend () -> String) = viewModelScope.launch {
        _messages.send(runCatching { block() }.getOrElse { str(R.string.error_prefix, it.message ?: it.javaClass.simpleName) })
    }
}
