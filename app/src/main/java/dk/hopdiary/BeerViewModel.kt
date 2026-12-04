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
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import java.text.Collator
import java.util.Locale

enum class Sort(@androidx.annotation.StringRes val label: Int) { NEWEST(R.string.sort_newest), BEST(R.string.sort_best), NAME(R.string.sort_name), BREWERY(R.string.sort_brewery) }

data class Stats(val beers: Int, val countries: Int, val tastings: Int, val avgRating: Double?)

class BeerViewModel(app: Application) : AndroidViewModel(app) {
    val library = Library(app)
    val query = MutableStateFlow("")
    val sort = MutableStateFlow(Sort.NEWEST)
    val all = library.dao.all().stateIn(viewModelScope, SharingStarted.Eagerly, null)
    private val collator = Collator.getInstance(Locale.getDefault())
    val wishlist = MutableStateFlow(false) // which list the main screen shows
    /** Tasted beers only: what stats, map, calendar and achievements are about. */
    val tasted = all.map { l -> l?.filter { !it.wish } }.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val wishCount = all.map { l -> l.orEmpty().count { it.wish } }.stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    /** null until the database has loaded. */
    val beers = combine(all, query, sort, wishlist) { list, q, s, w ->
        list?.filter { b -> b.wish == w && (q.isBlank() || listOf(b.name, b.brewery, b.style, b.country, b.place, b.notes, b.barcode).any { it.contains(q.trim(), ignoreCase = true) }) }
            ?.sortedWith(
                when (s) {
                    Sort.NEWEST -> compareByDescending<Beer> { it.date }.thenByDescending { it.id }
                    Sort.BEST -> compareByDescending { it.rating }
                    Sort.NAME -> compareBy(collator) { it.name }
                    Sort.BREWERY -> compareBy(collator) { it.brewery }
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
        locateJob = viewModelScope.launch {
            val list = all.filterNotNull().first()
            val todo = list.filter { it.lat == null && it.place.isNotBlank() }
                .groupBy { listOf(it.place.trim(), it.country.trim()).filter(String::isNotEmpty).joinToString(", ") }
                .filterKeys { it !in notFound }
            var i = 0
            for ((query, beers) in todo) {
                locating.value = str(R.string.locating, ++i, todo.size)
                val p = Places.find(getApplication(), query)
                if (p == null) notFound += query
                else beers.forEach { library.dao.upsert(it.copy(lat = p.first, lng = p.second)) }.also { changed = true }
            }
            locating.value = null
        }
    }

    fun beer(id: Long) = all.value?.firstOrNull { it.id == id }
    fun byBarcode(code: String) = all.value?.firstOrNull { it.barcode == code }

    val backup = MutableStateFlow(library.backupInfo())
    private var changed = false // since the last automatic backup

    fun save(beer: Beer, before: Beer?) = viewModelScope.launch { library.save(beer, before); changed = true }
    fun delete(beer: Beer) = viewModelScope.launch {
        library.delete(beer)
        changed = true
        _messages.send(str(R.string.beer_deleted, beer.name))
    }

    fun setBackupTarget(uri: Uri?) = report {
        library.setBackupTarget(uri)
        if (uri == null) str(R.string.sync_turned_off)
        else syncLocked().let { o -> o.status + (o.changes?.let { ": $it" } ?: "") }
    }.also { it.invokeOnCompletion { backup.value = library.backupInfo() } }

    fun backupNow() = report { syncLocked().status }

    private val syncLock = kotlinx.coroutines.sync.Mutex()
    private suspend fun syncLocked() = syncLock.withLock { library.backupNow() }.also { backup.value = library.backupInfo() }

    /** On returning to the app: pick up what other phones have written to the shared file. */
    fun syncOnStart() {
        if (library.backupTarget() == null) return
        viewModelScope.launch { syncLocked().changes?.let { _messages.send(str(R.string.synced_changes, it)) } }
    }

    /** On leaving the app after changes: write them to the shared file. */
    fun autoBackup() {
        if (!changed || library.backupTarget() == null) return
        changed = false
        viewModelScope.launch { syncLocked() }
    }

    fun importFolder(uri: Uri) = report { changed = true; library.importFolder(uri).let { imported(it) } }
    fun importFile(uri: Uri) = report { changed = true; library.importFile(uri).let { imported(it) } }
    fun export(uri: Uri) = report { library.export(uri).let { str(R.string.backup_saved, plural(R.plurals.beers_count, it)) } }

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

    /** Automatic checks run at most once a day; [manual] (the About screen) always checks and reports the result. */
    fun checkForUpdate(manual: Boolean = false) = viewModelScope.launch {
        val prefs = getApplication<Application>().getSharedPreferences("settings", 0)
        val now = System.currentTimeMillis()
        if (!manual && now - prefs.getLong("update_checked", 0) < 24 * 3600_000L) return@launch
        runCatching { Updater.latest() }
            .onSuccess { r ->
                prefs.edit().putLong("update_checked", now).apply()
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
