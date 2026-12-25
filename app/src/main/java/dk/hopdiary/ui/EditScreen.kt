package dk.hopdiary.ui

import androidx.compose.ui.text.style.TextOverflow
import dk.hopdiary.R
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import android.Manifest
import android.net.Uri
import android.widget.Toast
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import dk.hopdiary.data.OpenFoodFacts
import dk.hopdiary.data.Vision
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.FilledTonalButton
import dk.hopdiary.data.Places
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material.icons.filled.TravelExplore
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import dk.hopdiary.data.Beer
import dk.hopdiary.data.Suggest
import kotlinx.coroutines.launch
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EditScreen(
    original: Beer,
    imageFile: (String) -> File,
    addPhoto: suspend (Uri) -> String,
    byBarcode: (String) -> Beer?,
    known: List<Beer>, // the collection: its values are offered while typing
    onOpenOther: (other: Beer, draft: Beer) -> Unit, // jump to a beer already in the collection
    onSave: (Beer) -> Unit,
    onCancel: (Beer) -> Unit, // gets the draft so photos taken during editing can be cleaned up
    onDelete: () -> Unit,
    startScan: Boolean = false, // opened from the list's scan button: scan right away
    server: ServerEdit? = null, // a beer of a server collection
    ai: () -> Vision.Ai? = { null }, // own key, else the server's; null: neither
) {
    var b by remember { mutableStateOf(original) }
    val nums = remember {
        mutableStateMapOf("abv" to fmt(original.abv), "ibu" to fmt(original.ibu), "blg" to fmt(original.blg),
            "price" to fmt(original.price), "count" to original.count.toString())
    }
    val breweries = remember { Suggest.distinct(known.map { it.brewery }) }
    val styles = remember { Suggest.distinct(known.map { it.style }) }
    val countries = remember { Suggest.distinct(known.map { it.country }) }
    val places = remember { Suggest.distinct(known.map { it.place }) }
    val currencies = remember { Suggest.distinct(known.map { it.currency }) }
    val sizes = remember { Suggest.distinct(known.map { it.bottleSize }) }
    var confirmDelete by remember { mutableStateOf(false) }
    var confirmRemoveMine by remember { mutableStateOf(false) }
    var sharing by remember { mutableStateOf(false) }
    var pickDate by remember { mutableStateOf(false) }
    var searchOnline by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current

    fun addUris(uris: List<Uri>) = scope.launch {
        for (u in uris) if (b.images.size < 4) runCatching { addPhoto(u) }.onSuccess { b = b.copy(images = b.images + it) }
    }
    val cameraUri = remember {
        FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", File(ctx.cacheDir, "camera/shot.jpg").apply { parentFile?.mkdirs() })
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> if (ok) addUris(listOf(cameraUri)) }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(4)) { addUris(it) }

    var lookingUp by remember { mutableStateOf(false) }
    fun toast(msg: String) = Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
    // label photo -> vision model -> fields; the photo is kept as the beer's picture when there's room
    val labelCamera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (!ok) return@rememberLauncherForActivityResult
        val provider = ai() ?: return@rememberLauncherForActivityResult toast(ctx.getString(R.string.label_no_key))
        scope.launch {
            lookingUp = true
            runCatching {
                val name = addPhoto(cameraUri)
                val jpeg = imageFile(name).readBytes()
                if (b.images.size < 4) b = b.copy(images = b.images + name) else imageFile(name).delete()
                provider.read(jpeg)
            }.onFailure {
                toast(when (it) {
                    is Vision.BadKey -> ctx.getString(R.string.label_bad_key, provider.label)
                    is Vision.Quota -> ctx.getString(R.string.label_quota, provider.label)
                    is Vision.DailyLimit -> ctx.getString(R.string.ai_daily_limit)
                    else -> ctx.getString(R.string.label_failed, it.message ?: it.javaClass.simpleName)
                })
            }.onSuccess { l ->
                if (l == Vision.Label()) return@onSuccess toast(ctx.getString(R.string.label_nothing))
                b = b.copy(name = l.name.ifBlank { b.name }, brewery = l.brewery.ifBlank { b.brewery }, style = l.style.ifBlank { b.style },
                    country = l.country.ifBlank { b.country }, bottleSize = l.size.ifBlank { b.bottleSize })
                l.abv?.let { nums["abv"] = fmt(it) }
                l.ibu?.let { nums["ibu"] = fmt(it) }
            }
            lookingUp = false
        }
    }
    fun readLabel() =
        if (ai() == null) toast(ctx.getString(R.string.label_no_key)) else labelCamera.launch(cameraUri)
    var offerLabel by remember { mutableStateOf<String?>(null) } // barcode not found: offer to search the web or read the label instead

    // what is filled in (barcode, name, brewery) -> AI with web search -> only the empty fields
    fun searchWeb() {
        val provider = ai() ?: return toast(ctx.getString(R.string.label_no_key))
        scope.launch {
            lookingUp = true
            runCatching { provider.search(Vision.Query(b.barcode, b.name, b.brewery)) }
                .onFailure {
                    toast(when (it) {
                        is Vision.BadKey -> ctx.getString(R.string.label_bad_key, provider.label)
                        is Vision.Quota -> ctx.getString(R.string.label_quota, provider.label)
                        is Vision.DailyLimit -> ctx.getString(R.string.ai_daily_limit)
                        else -> ctx.getString(R.string.search_web_failed)
                    })
                }.onSuccess { l ->
                    val f = Vision.fillEmpty(l, b, nums["abv"]!!, nums["ibu"]!!)
                    b = f.beer
                    f.abv?.let { nums["abv"] = fmt(it) }
                    f.ibu?.let { nums["ibu"] = fmt(it) }
                    val names = f.filled.map { ctx.getString(FIELD_LABEL.getValue(it)) }
                    toast(if (names.isEmpty()) ctx.getString(R.string.search_web_nothing) else ctx.getString(R.string.search_web_filled, names.joinToString(", ")))
                }
            lookingUp = false
        }
    }

    var typeCode by remember { mutableStateOf<String?>(null) } // non-null: manual barcode dialog, holds the reason
    var duplicate by remember { mutableStateOf<Pair<Beer, String?>?>(null) } // second: the scanned barcode; null when found by name
    fun lookup(code: String, checkDuplicate: Boolean = true) = scope.launch {
        if (checkDuplicate) byBarcode(code)?.takeIf { it.id != original.id }?.let { duplicate = it to code; return@launch }
        lookingUp = true
        b = b.copy(barcode = code)
        runCatching { OpenFoodFacts.lookup(code) }
            .onFailure { toast(ctx.getString(R.string.lookup_failed, it.message ?: it.javaClass.simpleName)) }
            .onSuccess { p ->
                if (p == null) return@onSuccess if (ai() != null) offerLabel = code
                    else toast(ctx.getString(R.string.barcode_not_found, code))
                b = b.copy(name = p.name.ifBlank { b.name }, brewery = p.brand.ifBlank { b.brewery }, bottleSize = p.quantity.ifBlank { b.bottleSize })
                p.abv?.let { nums["abv"] = fmt(it) }
                if (p.imageUrl.isNotBlank() && b.images.size < 4) runCatching {
                    val f = File(ctx.cacheDir, "off.jpg")
                    OpenFoodFacts.download(p.imageUrl, f)
                    addPhoto(Uri.fromFile(f)).also { f.delete() }
                }.onSuccess { b = b.copy(images = b.images + it) }
            }
        lookingUp = false
    }
    fun scan(closeOnCancel: Boolean = false) = GmsBarcodeScanning.getClient(
        ctx,
        GmsBarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_EAN_13, Barcode.FORMAT_EAN_8, Barcode.FORMAT_UPC_A, Barcode.FORMAT_UPC_E).build(),
    ).startScan()
        .addOnSuccessListener { bc -> bc.rawValue?.let { lookup(it) } }
        // no Play Services, or the scanner module is still downloading: let the user type the digits instead
        .addOnFailureListener { typeCode = ctx.getString(R.string.scanner_not_ready) }
        .addOnCanceledListener { if (closeOnCancel) onCancel(b) }
    LaunchedEffect(Unit) { if (startScan) scan(closeOnCancel = true) }

    var locating by remember { mutableStateOf(false) }
    var quietLocate by remember { mutableStateOf(false) } // the automatic fetch for a new beer: no messages, and never over a place typed meanwhile
    fun locate() = scope.launch {
        val quiet = quietLocate.also { quietLocate = false }
        locating = true
        val loc = Places.current(ctx)
        if (loc == null) { if (!quiet) toast(ctx.getString(R.string.no_location)) }
        else if (!quiet || (b.place.isBlank() && b.lat == null)) {
            val name = if (b.place.isBlank()) Places.describe(ctx, loc.latitude, loc.longitude) else null
            b = b.copy(lat = loc.latitude, lng = loc.longitude, place = name ?: b.place)
        }
        locating = false
    }
    val locationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
        if (granted.values.none { it }) { if (!quietLocate) toast(ctx.getString(R.string.no_location_permission)); quietLocate = false }
        else locate()
    }
    val locationPerms = arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
    // a new beer (not a wish) gets its place by itself; while the scanner opens, only when no permission dialog is needed
    LaunchedEffect(Unit) {
        if (original.id != 0L || original.wish || original.place.isNotBlank() || original.lat != null) return@LaunchedEffect
        quietLocate = true
        val granted = locationPerms.any { androidx.core.content.ContextCompat.checkSelfPermission(ctx, it) == android.content.pm.PackageManager.PERMISSION_GRANTED }
        when {
            granted -> locate()
            !startScan -> locationPermission.launch(locationPerms)
            else -> quietLocate = false
        }
    }

    fun draft() = b.copy(
        name = b.name.trim(),
        abv = nums["abv"]!!.toDecimal(), ibu = nums["ibu"]!!.toDecimal(), blg = nums["blg"]!!.toDecimal(),
        price = nums["price"]!!.toDecimal(), count = nums["count"]!!.toDecimal()?.toInt()?.coerceAtLeast(1) ?: 1,
    )
    BackHandler { onCancel(draft()) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(when {
                    original.wish -> if (original.id == 0L) R.string.new_wish else R.string.edit_wish
                    else -> if (original.id == 0L) R.string.new_beer else R.string.edit_beer
                }), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { IconButton({ onCancel(draft()) }) { Icon(Icons.Filled.Close, stringResource(R.string.cancel)) } },
                actions = {
                    if (lookingUp) CircularProgressIndicator(Modifier.padding(12.dp).size(24.dp), strokeWidth = 2.dp)
                    else IconButton({ scan() }) { Icon(Icons.Filled.QrCodeScanner, stringResource(R.string.scan_barcode)) }
                    if (original.id != 0L) IconButton({ sharing = true }) { Icon(Icons.Filled.Share, stringResource(R.string.share)) }
                    if (original.id != 0L && server?.canDelete != false) IconButton({ confirmDelete = true }) { Icon(Icons.Filled.Delete, stringResource(R.string.delete)) }
                    TextButton(onClick = {
                        // a new beer in a shared collection: warn when someone already added it (same name and brewery)
                        val same = if (server != null && original.id == 0L) server.byName(b.name, b.brewery) else null
                        if (same != null) duplicate = same to null else onSave(draft())
                    }, enabled = b.name.isNotBlank()) { Text(stringResource(R.string.save)) }
                },
            )
        },
    ) { pad ->
        Column(
            Modifier.padding(pad).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // tasting a wish moves it to the collection, dated today
            if (original.wish && original.id != 0L) Button(
                { onSave(draft().copy(wish = false, date = java.time.LocalDate.now().toString())) },
                Modifier.fillMaxWidth(), enabled = b.name.isNotBlank(),
            ) { Icon(Icons.Filled.Check, null, Modifier.padding(end = 8.dp)); Text(stringResource(R.string.mark_tasted)) }
            var viewing by remember { mutableStateOf<String?>(null) }
            viewing?.let { PhotoViewer(imageFile(it)) { viewing = null } }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(b.images) { i, name ->
                    Box {
                        BeerPhoto(imageFile(name), 112.dp, Modifier.clickable(onClickLabel = stringResource(R.string.share_photo, i + 1)) {
                            if (imageFile(name).exists()) viewing = name // not fetched from the server yet: nothing to show
                        })
                        FilledTonalIconButton(
                            onClick = { b = b.copy(images = b.images.filterIndexed { j, _ -> j != i }) },
                            modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).size(32.dp),
                            colors = IconButtonDefaults.filledTonalIconButtonColors(),
                        ) { Icon(Icons.Filled.Close, stringResource(R.string.remove_photo), Modifier.size(18.dp)) }
                    }
                }
            }
            if (b.images.size < 4) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { camera.launch(cameraUri) }) {
                    Icon(Icons.Filled.PhotoCamera, null, Modifier.padding(end = 8.dp)); Text(stringResource(R.string.camera))
                }
                OutlinedButton(onClick = { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                    Icon(Icons.Filled.PhotoLibrary, null, Modifier.padding(end = 8.dp)); Text(stringResource(R.string.gallery))
                }
                FilledTonalButton({ readLabel() }) {
                    Icon(Icons.Filled.AutoAwesome, null, Modifier.padding(end = 8.dp)); Text(stringResource(R.string.read_label))
                }
            }
            if (b.barcode.isNotBlank() || b.name.isNotBlank()) OutlinedButton({ searchWeb() }, enabled = !lookingUp) {
                Icon(Icons.Filled.TravelExplore, null, Modifier.padding(end = 8.dp)); Text(stringResource(R.string.search_web))
            }

            OutlinedTextField(
                value = b.name, onValueChange = { b = b.copy(name = it) }, label = { Text(stringResource(R.string.field_name)) },
                singleLine = true, modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                trailingIcon = {
                    IconButton({ searchOnline = true }, enabled = b.name.isNotBlank()) { Icon(Icons.Filled.TravelExplore, stringResource(R.string.search_online)) }
                },
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Field(stringResource(R.string.field_brewery), b.brewery, Modifier.weight(1f), known = breweries) { b = b.copy(brewery = it) }
                Field(stringResource(R.string.field_style), b.style, Modifier.weight(1f), known = styles) { b = b.copy(style = it) }
            }

            // the fields one by one, so a server beer can show the shared ones first and "your tasting" below
            val rating: @Composable () -> Unit = {
                Text(stringResource(R.string.rating), style = MaterialTheme.typography.labelLarge)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    for (i in 1..5) IconButton({
                        // tap a star to set it; tap the same star again for a half star
                        b = b.copy(rating = if (b.rating == i.toDouble()) i - 0.5 else i.toDouble())
                    }) { Icon(starIcon(b.rating, i), pluralStringResource(R.plurals.stars, i, i), tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp)) }
                    Text(if (b.rating > 0) fmt(b.rating) else "", style = MaterialTheme.typography.titleMedium)
                    if (b.rating > 0) TextButton({ b = b.copy(rating = 0.0) }) { Text(stringResource(R.string.reset)) }
                }
            }
            val dateAndCount: @Composable () -> Unit = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = b.date, onValueChange = {}, readOnly = true, label = { Text(stringResource(R.string.field_date)) },
                        trailingIcon = { IconButton({ pickDate = true }) { Icon(Icons.Filled.CalendarMonth, stringResource(R.string.pick_date)) } },
                        modifier = Modifier.weight(1f),
                    )
                    Field(stringResource(R.string.field_count), nums["count"]!!, Modifier.weight(1f), KeyboardType.Number) { nums["count"] = it }
                }
            }
            val country: @Composable (Modifier) -> Unit = { m -> Field(stringResource(R.string.field_country), b.country, m, known = countries) { b = b.copy(country = it) } }
            val place: @Composable (Modifier) -> Unit = { m ->
                Field(
                    stringResource(R.string.field_place), b.place, m, known = places,
                    trailing = {
                        if (locating) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        else IconButton({ quietLocate = false; locationPermission.launch(locationPerms) }) {
                            Icon(if (b.lat != null) Icons.Filled.LocationOn else Icons.Filled.MyLocation, stringResource(R.string.use_my_location))
                        }
                    },
                ) { b = b.copy(place = it, lat = null, lng = null) } // typing a place drops old coordinates, so the map looks the new name up instead
            }
            val abvIbuBlgEbc: @Composable () -> Unit = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Field(stringResource(R.string.field_abv), nums["abv"]!!, Modifier.weight(1f), KeyboardType.Decimal) { nums["abv"] = it }
                    Field(stringResource(R.string.field_ibu), nums["ibu"]!!, Modifier.weight(1f), KeyboardType.Decimal) { nums["ibu"] = it }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Field(stringResource(R.string.field_blg), nums["blg"]!!, Modifier.weight(1f), KeyboardType.Decimal) { nums["blg"] = it }
                    Field(stringResource(R.string.field_ebc), b.ebc, Modifier.weight(1f)) { b = b.copy(ebc = it) }
                }
            }
            val price: @Composable (Modifier) -> Unit = { m -> Field(stringResource(R.string.field_price), nums["price"]!!, m, KeyboardType.Decimal) { nums["price"] = it } }
            val currency: @Composable (Modifier) -> Unit = { m -> Field(stringResource(R.string.field_currency), b.currency, m, known = currencies) { b = b.copy(currency = it) } }
            val size: @Composable (Modifier) -> Unit = { m -> Field(stringResource(R.string.field_size), b.bottleSize, m, known = sizes) { b = b.copy(bottleSize = it) } }
            val barcode: @Composable () -> Unit = {
                Field(stringResource(R.string.field_barcode), b.barcode, keyboard = KeyboardType.Number) { v -> b = b.copy(barcode = v.filter { it.isDigit() }) }
            }
            val notes: @Composable () -> Unit = {
                OutlinedTextField(
                    value = b.notes, onValueChange = { b = b.copy(notes = it) }, label = { Text(stringResource(R.string.field_notes)) },
                    minLines = 4, modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                )
            }

            val flavors: @Composable () -> Unit = {
                OccasionChips(b.occasion) { b = b.copy(occasion = it) }
                FlavorChips(b.tags) { b = b.copy(tags = it) }
                BuyAgainChips(b.buyAgain) { b = b.copy(buyAgain = it) }
            }

            if (server == null) {
                rating()
                dateAndCount()
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { country(Modifier.weight(1f)); place(Modifier.weight(1f)) }
                abvIbuBlgEbc()
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { price(Modifier.weight(1f)); currency(Modifier.weight(1f)); size(Modifier.weight(1f)) }
                barcode()
                if (!b.wish) flavors()
                notes()
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { country(Modifier.weight(1f)); size(Modifier.weight(1f)) }
                abvIbuBlgEbc()
                barcode()
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                Text(stringResource(R.string.your_tasting), style = MaterialTheme.typography.titleMedium)
                rating()
                dateAndCount()
                place(Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { price(Modifier.weight(1f)); currency(Modifier.weight(1f)) }
                if (!b.wish) flavors()
                notes()
                if (server.hasMine) TextButton({ confirmRemoveMine = true }) { Text(stringResource(R.string.remove_my_tasting)) }
                if (server.members.isNotEmpty()) {
                    HorizontalDivider(Modifier.padding(vertical = 4.dp))
                    Votes(server)
                }
                if (server.others.isNotEmpty()) {
                    HorizontalDivider(Modifier.padding(vertical = 4.dp))
                    Text(stringResource(R.string.others_tastings), style = MaterialTheme.typography.titleMedium)
                    server.others.forEach { o ->
                        val t = o.tasting
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(o.name ?: stringResource(R.string.member_n, t.userId), style = MaterialTheme.typography.labelLarge)
                                if (t.wish) Text(stringResource(R.string.wishlist), style = MaterialTheme.typography.bodySmall)
                                else Stars(t.rating)
                            }
                            val line = listOf(t.date, t.place).filter { it.isNotBlank() }.joinToString(" · ")
                            if (line.isNotEmpty()) Text(line, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            flavorLine(t.tags, t.buyAgain, t.occasion).takeIf { it.isNotEmpty() }?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                            if (t.notes.isNotBlank()) Text(t.notes, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
    }

    if (pickDate) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = runCatching { LocalDate.parse(b.date).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli() }.getOrNull(),
        )
        DatePickerDialog(
            onDismissRequest = { pickDate = false },
            confirmButton = {
                TextButton({
                    state.selectedDateMillis?.let { b = b.copy(date = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toString()) }
                    pickDate = false
                }) { Text(stringResource(android.R.string.ok)) }
            },
            dismissButton = { TextButton({ pickDate = false }) { Text(stringResource(R.string.cancel)) } },
        ) { DatePicker(state) }
    }
    if (searchOnline) OnlineSearchSheet(
        listOf(b.brewery, b.name).filter { it.isNotBlank() }.joinToString(" "),
        onPick = { h ->
            // fill from Catalog.beer, but never wipe what the user typed with an empty value
            b = b.copy(
                name = h.name.ifBlank { b.name }, brewery = h.brewer.ifBlank { b.brewery }, style = h.style.ifBlank { b.style },
                notes = b.notes.ifBlank { h.description },
            )
            h.abv?.let { nums["abv"] = fmt(it) }
            h.ibu?.let { nums["ibu"] = fmt(it) }
        },
    ) { searchOnline = false }
    duplicate?.let { (other, code) ->
        AlertDialog(
            onDismissRequest = { duplicate = null },
            icon = { Icon(Icons.Filled.Warning, null, tint = MaterialTheme.colorScheme.error) },
            title = { Text(stringResource(if (other.wish) R.string.on_wishlist_title else R.string.duplicate_title)) },
            text = {
                Text(
                    if (other.wish) stringResource(R.string.on_wishlist_text, other.name) else stringResource(
                        R.string.duplicate_text,
                        if (other.brewery.isNotBlank()) stringResource(R.string.name_from_brewery, other.name, other.brewery) else "\"${other.name}\"",
                        listOfNotNull(
                            other.date.ifBlank { null }?.let { stringResource(R.string.tasted_on, it) },
                            pluralStringResource(R.plurals.times, other.count, other.count),
                            other.rating.takeIf { it > 0 }?.let { stringResource(R.string.rating_stars, fmt(it)) },
                        ).joinToString(", "),
                    ),
                )
            },
            confirmButton = { TextButton({ duplicate = null; onOpenOther(other, draft()) }) { Text(stringResource(R.string.open_it)) } },
            dismissButton = { TextButton({ duplicate = null; if (code == null) onSave(draft()) else lookup(code, checkDuplicate = false) }) { Text(stringResource(R.string.create_anyway)) } },
        )
    }
    typeCode?.let { reason ->
        var code by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { typeCode = null },
            icon = { Icon(Icons.Filled.QrCodeScanner, null) },
            title = { Text(stringResource(R.string.field_barcode)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(reason)
                    OutlinedTextField(code, { v -> code = v.filter { it.isDigit() } }, label = { Text(stringResource(R.string.barcode_digits)) },
                        singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                }
            },
            confirmButton = { TextButton({ typeCode = null; lookup(code) }, enabled = code.length >= 8) { Text(stringResource(R.string.look_up)) } },
            dismissButton = { TextButton({ typeCode = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    offerLabel?.let { code ->
        AlertDialog(
            onDismissRequest = { offerLabel = null },
            icon = { Icon(Icons.Filled.AutoAwesome, null) },
            title = { Text(stringResource(R.string.label_offer_title)) },
            text = { Text(stringResource(R.string.web_offer_text, code, ai()?.label.orEmpty())) },
            confirmButton = {
                Row {
                    TextButton({ offerLabel = null; searchWeb() }) { Text(stringResource(R.string.search_web)) }
                    TextButton({ offerLabel = null; readLabel() }) { Text(stringResource(R.string.take_photo)) }
                }
            },
            dismissButton = { TextButton({ offerLabel = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    if (sharing) ShareDialog(draft(), imageFile) { sharing = false }
    if (confirmRemoveMine) AlertDialog(
        onDismissRequest = { confirmRemoveMine = false },
        title = { Text(stringResource(R.string.remove_my_tasting)) },
        confirmButton = { TextButton({ confirmRemoveMine = false; server?.onRemoveMine?.invoke() }) { Text(stringResource(R.string.remove_my_tasting)) } },
        dismissButton = { TextButton({ confirmRemoveMine = false }) { Text(stringResource(R.string.cancel)) } },
    )
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        icon = { Icon(Icons.Filled.Delete, null) },
        title = { Text(stringResource(R.string.delete_title, original.name)) },
        text = { Text(stringResource(R.string.delete_text)) },
        confirmButton = { TextButton({ confirmDelete = false; onDelete() }) { Text(stringResource(R.string.delete)) } },
        dismissButton = { TextButton({ confirmDelete = false }) { Text(stringResource(R.string.cancel)) } },
    )
}

/** A text field with a menu of the [known] values that match what is typed; it opens on typing only, and picking one fills the field. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Field(
    label: String, value: String, modifier: Modifier = Modifier.fillMaxWidth(),
    keyboard: KeyboardType = KeyboardType.Text, known: List<String> = emptyList(),
    trailing: (@Composable () -> Unit)? = null, onChange: (String) -> Unit,
) {
    var typing by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val found = if (typing) Suggest.match(known, value) else emptyList()
    ExposedDropdownMenuBox(found.isNotEmpty(), {}, modifier) {
        OutlinedTextField(
            value = value, onValueChange = { typing = true; onChange(it) }, label = { Text(label) }, singleLine = true, trailingIcon = trailing,
            modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryEditable),
            keyboardOptions = KeyboardOptions(
                keyboardType = keyboard,
                capitalization = if (keyboard == KeyboardType.Text) KeyboardCapitalization.Sentences else KeyboardCapitalization.None,
            ),
        )
        ExposedDropdownMenu(found.isNotEmpty(), { typing = false }) {
            found.forEach { v -> DropdownMenuItem({ Text(v) }, { typing = false; onChange(v); focus.clearFocus() }) }
        }
    }
}

private fun String.toDecimal() = trim().replace(',', '.').toDoubleOrNull()

/** Every member's vote; with [ServerEdit.canProxy] the others' can be set here. My own is set under "Your tasting". */
@Composable
private fun Votes(server: ServerEdit) {
    val given = server.votes.values
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.votes), style = MaterialTheme.typography.titleMedium)
        if (given.isNotEmpty()) Stars(dk.hopdiary.data.server.ServerView.roundHalf(given.average()))
    }
    server.members.forEach { (id, name) ->
        val v = server.votes[id] ?: 0.0
        Column {
            Text(name, style = MaterialTheme.typography.labelLarge)
            when {
                id == server.meId -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Stars(v)
                    Text(stringResource(R.string.own_vote_above), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                server.canProxy -> Row(verticalAlignment = Alignment.CenterVertically) {
                    for (i in 1..5) IconButton({ server.onVote(id, if (v == i.toDouble()) i - 0.5 else i.toDouble()) }, Modifier.size(40.dp)) {
                        Icon(starIcon(v, i), pluralStringResource(R.plurals.stars, i, i), tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
                    }
                    if (v > 0) TextButton({ server.onVote(id, 0.0) }) { Text(stringResource(R.string.remove_vote)) }
                }
                v > 0 -> Stars(v)
                else -> Text(stringResource(R.string.no_vote), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** A beer of a server collection: the others' tastings (read only), who may delete it, and the name + brewery duplicate check. */
class ServerEdit(
    val others: List<dk.hopdiary.data.server.Other>,
    val hasMine: Boolean,
    val canDelete: Boolean,
    val byName: (name: String, brewery: String) -> Beer?,
    val onRemoveMine: () -> Unit,
    val members: List<Pair<Long, String>> = emptyList(),
    val votes: Map<Long, Double> = emptyMap(),
    val meId: Long = -1,
    val canProxy: Boolean = false, // may set the others' votes here
    val onVote: (userId: Long, rating: Double) -> Unit = { _, _ -> },
)

/** Field names from Vision.fillEmpty, for the "filled in from the web" message. */
private val FIELD_LABEL = mapOf(
    "name" to R.string.field_name, "brewery" to R.string.field_brewery, "style" to R.string.field_style, "country" to R.string.field_country,
    "size" to R.string.field_size, "abv" to R.string.field_abv, "ibu" to R.string.field_ibu,
)
