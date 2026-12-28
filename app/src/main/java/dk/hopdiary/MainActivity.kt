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
    val filter by vm.filter.collectAsStateWithLifecycle()
    val filterOptions by vm.filterOptions.collectAsStateWithLifecycle()
    val wishlist by vm.wishlist.collectAsStateWithLifecycle()
    val wishCount by vm.wishCount.collectAsStateWithLifecycle()
    val source by vm.source.collectAsStateWithLifecycle()
    val rows by vm.rows.collectAsStateWithLifecycle()
    val collections by vm.collections.collectAsStateWithLifecycle()
    val user by vm.server.signedIn.collectAsStateWithLifecycle()
    val scopeAll by vm.scopeAll.collectAsStateWithLifecycle()
    val res = androidx.compose.ui.platform.LocalContext.current.resources
    // statistics, map, calendar and achievements of a server collection: mine or the whole collection's
    val scopeChip: (@androidx.compose.runtime.Composable () -> Unit)? = if (source is Source.Server) {
        {
            androidx.compose.material3.AssistChip(
                onClick = { vm.setScopeAll(!scopeAll) },
                label = { androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(if (scopeAll) R.string.scope_all else R.string.scope_mine)) },
            )
        }
    } else null
    val picked by vm.picked.collectAsStateWithLifecycle()
    val transfer by vm.transfer.collectAsStateWithLifecycle()
    val sending by vm.server.sending.collectAsStateWithLifecycle()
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
    transfer?.let { dk.hopdiary.ui.TransferDialog(it) { vm.transfer.value = null } }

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
        val opened = remember { editing } // as it was when the editor opened; a sync may change the row meanwhile
        val row = if (source is Source.Server && editing.id != NEW && editing.id != SCAN) vm.row(editing.id) else null
        EditScreen(
            startScan = id == SCAN,
            original = editing,
            imageFile = vm.library::imageFile,
            addPhoto = { uri -> vm.library.addPhoto(uri, sha = source is Source.Server) },
            byBarcode = vm::byBarcode,
            known = remember { vm.all.value.orEmpty() },
            onOpenOther = { other, draft -> vm.library.deleteImages(draft.images - editing.images.toSet()); prefill = null; editingId = other.id },
            onSave = { vm.save(it, opened.takeIf { it.id != NEW }); close() },
            onCancel = { draft -> vm.library.deleteImages(draft.images - editing.images.toSet()); close() },
            onDelete = { vm.delete(editing); close() },
            ai = { dk.hopdiary.data.Vision.own(vm.getApplication()) ?: vm.server.ai() },
            server = if (source !is Source.Server) null else dk.hopdiary.ui.ServerEdit(
                others = row?.others.orEmpty(),
                hasMine = row?.mine != null,
                // the server refuses while another member has a tasting, unless you are an administrator
                canDelete = row == null || row.others.isEmpty() || user?.isAdmin == true,
                byName = { n, br ->
                    val k = dk.hopdiary.data.server.ServerImport.normKey(n, br)
                    rows?.firstOrNull { dk.hopdiary.data.server.ServerImport.normKey(it.beer.name, it.beer.brewery) == k }?.beer
                },
                onRemoveMine = { vm.removeMine(editing); close() },
                members = dk.hopdiary.data.server.ServerView.members(collections.firstOrNull { it.id == (source as Source.Server).id }).toList(),
                votes = row?.tastings.orEmpty().filter { it.rating > 0 }.associate { it.userId to it.rating },
                meId = user?.id ?: -1,
                canProxy = row != null && (user?.isAdmin == true || user?.canProxy == true),
                onVote = { userId, rating -> vm.setVote(editing, userId, rating) },
            ),
        )
    } else if (mapOpen) {
        val all by vm.tasted.collectAsStateWithLifecycle()
        val locating by vm.locating.collectAsStateWithLifecycle()
        LaunchedEffect(Unit) { vm.locatePlaces() }
        MapScreen(all.orEmpty(), locating, imageFile = vm.library::imageFile, onOpen = { editingId = it.id }, onBack = { mapOpen = false }, scope = scopeChip)
    } else if (calendarOpen) {
        val all by vm.tasted.collectAsStateWithLifecycle()
        CalendarScreen(all.orEmpty(), imageFile = vm.library::imageFile, onOpen = { editingId = it.id }, onBack = { calendarOpen = false }, scope = scopeChip)
    } else if (aboutOpen) {
        AboutScreen(onCheckUpdate = { vm.checkForUpdate(manual = true) }, snackbar = snackbar, onBack = { aboutOpen = false })
    } else if (achievementsOpen) {
        val list by vm.achievements.collectAsStateWithLifecycle()
        list?.let { AchievementsScreen(it, onBack = { achievementsOpen = false }, scope = scopeChip) }
    } else if (statsOpen) {
        val collection by vm.collection.collectAsStateWithLifecycle()
        val flavors by vm.flavors.collectAsStateWithLifecycle()
        collection?.let { StatsScreen(it, flavors, onBack = { statsOpen = false }, scope = scopeChip) }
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
            localOnly = user != null,
            server = {
                val status by vm.serverStatus.collectAsStateWithLifecycle()
                val busy by vm.serverBusy.collectAsStateWithLifecycle()
                val error by vm.loginError.collectAsStateWithLifecycle()
                val unsent by vm.unsent.collectAsStateWithLifecycle()
                val offer by vm.uploadOffer.collectAsStateWithLifecycle()
                val hasLocal by vm.hasLocal.collectAsStateWithLifecycle()
                dk.hopdiary.ui.ServerSection(
                    user = user, base = vm.serverBase, status = status, busy = busy, error = error, unsent = unsent,
                    uploadOffer = offer, collections = collections, hasLocal = hasLocal,
                    onLogin = vm::login, onSync = vm::syncAll, onLogout = { vm.logout(it) },
                    onDismissUnsent = { vm.unsent.value = null },
                    onUpload = { vm.uploadLocal(it) }, onOfferUpload = { vm.uploadOffer.value = it },
                )
            },
        )
    } else {
        ListScreen(
            beers = beers, stats = stats,
            wishlist = wishlist, wishCount = wishCount, onWishlist = { vm.wishlist.value = it },
            query = query, onQuery = { vm.query.value = it },
            sort = sort, onSort = { vm.sort.value = it },
            filter = filter, filterOptions = filterOptions, onFilter = { vm.filter.value = it },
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
            collections = if (user == null) emptyList() else listOf(null to res.getString(R.string.on_phone)) + collections.map { it.id to it.name },
            selected = (source as? Source.Server)?.id,
            onCollection = { vm.setSource(if (it == null) Source.Local else Source.Server(it)) },
            ratingLine = rows?.associateBy { it.beer.id }?.let { byId ->
                { b: Beer ->
                    byId[b.id]?.let { r ->
                        listOfNotNull(
                            res.getString(R.string.votes_n, r.n.toString()).takeIf { r.n > 0 },
                            r.mine?.rating?.takeIf { it > 0 }?.let { res.getString(R.string.rating_mine, dk.hopdiary.ui.fmt(it)) },
                        ).joinToString(" · ").ifEmpty { null }
                    }
                }
            },
            pick = (source as? Source.Server)?.let { s ->
                dk.hopdiary.ui.Pick(
                    targets = sending.targets(s.id, user?.id ?: -1), chosen = picked,
                    mine = rows.orEmpty().filter { it.mine != null }.map { it.beer.uid }.toSet(),
                    onChosen = { vm.picked.value = it },
                    onTransfer = { to, move -> if (to.approval) vm.sendRequest(to.target.id, to.target.owner, move) else vm.transfer(to.target.id, move) },
                )
            }?.takeIf { it.targets.isNotEmpty() },
            requests = if (user == null) null else dk.hopdiary.ui.Requests(sending.requests, vm::requestBeers, { r, yes -> vm.answerRequest(r, yes) }, { vm.removeRequest(it) }),
            listRating = rows?.associateBy { it.beer.id }?.let { byId -> { b: Beer -> byId[b.id]?.score } },
        )
    }
}
