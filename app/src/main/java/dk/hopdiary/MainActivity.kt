package dk.hopdiary

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle
import androidx.compose.runtime.DisposableEffect
import android.graphics.Color
import dk.hopdiary.ui.isDark
import androidx.activity.viewModels
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dk.hopdiary.data.Beer
import dk.hopdiary.ui.AboutScreen
import dk.hopdiary.ui.AchievementsScreen
import dk.hopdiary.ui.DownloadingDialog
import dk.hopdiary.ui.UpdateDialog
import dk.hopdiary.ui.CalendarScreen
import dk.hopdiary.ui.EditScreen
import dk.hopdiary.ui.ListScreen
import dk.hopdiary.ui.MapScreen
import dk.hopdiary.ui.OlTheme
import dk.hopdiary.ui.SettingsScreen
import dk.hopdiary.ui.StatsScreen
import java.time.LocalDate

class MainActivity : ComponentActivity() {
    private val vm: BeerViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val mode by vm.theme.collectAsStateWithLifecycle()
            val dark = mode.isDark()
            // status and navigation bar icons follow the app's choice, not only the system's
            DisposableEffect(dark) {
                enableEdgeToEdge(
                    SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark },
                    SystemBarStyle.auto(LIGHT_SCRIM, DARK_SCRIM) { dark },
                )
                onDispose {}
            }
            OlTheme(dark) { App(vm) }
        }
    }

    // coming back: other phones may have synced in the meantime
    override fun onStart() {
        super.onStart()
        vm.syncOnStart()
        vm.checkForUpdate()
    }

    // leaving the app is the natural moment to refresh the online backup
    override fun onStop() {
        super.onStop()
        vm.autoBackup()
    }
}

private const val NEW = 0L
private const val SCAN = -1L
// the defaults enableEdgeToEdge uses behind 3-button navigation
private val LIGHT_SCRIM = Color.argb(0xe6, 0xFF, 0xFF, 0xFF)
private val DARK_SCRIM = Color.argb(0x80, 0x1b, 0x1b, 0x1b)

@androidx.compose.runtime.Composable
private fun App(vm: BeerViewModel) {
    val beers by vm.beers.collectAsStateWithLifecycle()
    val stats by vm.stats.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle()
    val sort by vm.sort.collectAsStateWithLifecycle()
    val wishlist by vm.wishlist.collectAsStateWithLifecycle()
    val wishCount by vm.wishCount.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var editingId by rememberSaveable { mutableStateOf<Long?>(null) } // NEW = new beer, SCAN = new beer, scanning first
    var prefill by remember { mutableStateOf<Beer?>(null) } // a new beer filled in from Catalog.beer
    var settings by rememberSaveable { mutableStateOf(false) }
    var statsOpen by rememberSaveable { mutableStateOf(false) }
    var mapOpen by rememberSaveable { mutableStateOf(false) }
    var achievementsOpen by rememberSaveable { mutableStateOf(false) }
    var calendarOpen by rememberSaveable { mutableStateOf(false) }
    var aboutOpen by rememberSaveable { mutableStateOf(false) }
    val update by vm.update.collectAsStateWithLifecycle()
    val downloading by vm.downloading.collectAsStateWithLifecycle()
    update?.let { UpdateDialog(it, onUpdate = { vm.installUpdate(it) }, onLater = { vm.update.value = null }) }
    if (downloading) DownloadingDialog()

    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }

    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { it?.let(vm::importFolder) }
    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(vm::importFile) }
    val saveFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { it?.let(vm::export) }

    val id = editingId
    val editing: Beer? = when {
        id == null -> null
        id == NEW || id == SCAN -> (prefill ?: Beer()).let { if (wishlist) it.copy(wish = true) else it.copy(date = LocalDate.now().toString()) }
        else -> vm.beer(id)
    }
    // a beer opened from the map returns to the map, so editing comes first
    if (editing != null) key(editing.id, id) { // fresh form state when jumping between beers
        fun close() { editingId = null; prefill = null }
        EditScreen(
            startScan = id == SCAN,
            original = editing,
            imageFile = vm.library::imageFile,
            addPhoto = vm.library::addPhoto,
            byBarcode = vm::byBarcode,
            onOpenOther = { other, draft -> vm.library.deleteImages(draft.images - editing.images.toSet()); prefill = null; editingId = other.id },
            onSave = { vm.save(it, editing.takeIf { it.id != NEW }); close() },
            onCancel = { draft -> vm.library.deleteImages(draft.images - editing.images.toSet()); close() },
            onDelete = { vm.delete(editing); close() },
        )
    } else if (mapOpen) {
        val all by vm.tasted.collectAsStateWithLifecycle()
        val locating by vm.locating.collectAsStateWithLifecycle()
        LaunchedEffect(Unit) { vm.locatePlaces() }
        MapScreen(all.orEmpty(), locating, imageFile = vm.library::imageFile, onOpen = { editingId = it.id }, onBack = { mapOpen = false })
    } else if (calendarOpen) {
        val all by vm.tasted.collectAsStateWithLifecycle()
        CalendarScreen(all.orEmpty(), imageFile = vm.library::imageFile, onOpen = { editingId = it.id }, onBack = { calendarOpen = false })
    } else if (aboutOpen) {
        AboutScreen(onCheckUpdate = { vm.checkForUpdate(manual = true) }, snackbar = snackbar, onBack = { aboutOpen = false })
    } else if (achievementsOpen) {
        val list by vm.achievements.collectAsStateWithLifecycle()
        list?.let { AchievementsScreen(it, onBack = { achievementsOpen = false }) }
    } else if (statsOpen) {
        val collection by vm.collection.collectAsStateWithLifecycle()
        collection?.let { StatsScreen(it, onBack = { statsOpen = false }) }
    } else if (settings) {
        val backup by vm.backup.collectAsStateWithLifecycle()
        val theme by vm.theme.collectAsStateWithLifecycle()
        SettingsScreen(
            theme = theme, onTheme = vm::setTheme,
            backup = backup,
            onPickBackup = vm::setBackupTarget,
            onBackupNow = vm::backupNow,
            onBackupOff = { vm.setBackupTarget(null) },
            onBack = { settings = false },
        )
    } else {
        ListScreen(
            beers = beers, stats = stats,
            wishlist = wishlist, wishCount = wishCount, onWishlist = { vm.wishlist.value = it },
            query = query, onQuery = { vm.query.value = it },
            sort = sort, onSort = { vm.sort.value = it },
            imageFile = vm.library::imageFile,
            snackbar = snackbar,
            onOpen = { editingId = it.id },
            onAdd = { editingId = NEW },
            onScan = { editingId = SCAN },
            onAddFrom = { h ->
                prefill = Beer(name = h.name, brewery = h.brewer, style = h.style, abv = h.abv, ibu = h.ibu, notes = h.description)
                editingId = NEW
            },
            onImportFolder = { pickFolder.launch(null) },
            onImportFile = { pickFile.launch(arrayOf("application/zip", "text/xml", "application/xml", "application/octet-stream")) },
            onExport = { saveFile.launch("hopdiary-${LocalDate.now()}.zip") },
            onSettings = { settings = true },
            onStats = { statsOpen = true },
            onMap = { mapOpen = true },
            onAchievements = { achievementsOpen = true },
            onCalendar = { calendarOpen = true },
            onAbout = { aboutOpen = true },
        )
    }
}
