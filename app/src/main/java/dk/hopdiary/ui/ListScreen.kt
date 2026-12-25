package dk.hopdiary.ui

import dk.hopdiary.R
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import dk.hopdiary.data.ListFilter
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.TextButton
import dk.hopdiary.data.CatalogBeer
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.TravelExplore
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dk.hopdiary.Sort
import dk.hopdiary.Stats
import dk.hopdiary.data.Beer
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ListScreen(
    beers: List<Beer>?,
    stats: Stats,
    wishlist: Boolean,
    wishCount: Int,
    onWishlist: (Boolean) -> Unit,
    query: String,
    onQuery: (String) -> Unit,
    sort: Sort,
    onSort: (Sort) -> Unit,
    filter: ListFilter = ListFilter(),
    filterOptions: ListFilter.Options = ListFilter.options(emptyList()),
    onFilter: (ListFilter) -> Unit = {},
    imageFile: (String) -> File,
    snackbar: SnackbarHostState,
    onOpen: (Beer) -> Unit,
    onAdd: () -> Unit,
    onScan: () -> Unit,
    onAddFrom: (CatalogBeer.Hit) -> Unit, // a Catalog.beer result picked from the online search
    onImportFolder: () -> Unit,
    onImportFile: () -> Unit,
    onExport: () -> Unit,
    onSettings: () -> Unit,
    onStats: () -> Unit,
    onMap: () -> Unit,
    onAchievements: () -> Unit,
    onCalendar: () -> Unit,
    onAbout: () -> Unit,
    collections: List<Pair<Long?, String>> = emptyList(), // shown as a picker when signed in; null id = the phone's own
    selected: Long? = null,
    onCollection: (Long?) -> Unit = {},
    ratingLine: ((Beer) -> String?)? = null, // server collections: "votes: 2 · yours: 4"
    listRating: ((Beer) -> Double?)? = null, // server collections: the lodge's rating, shown as the stars
) {
    val scroll = TopAppBarDefaults.enterAlwaysScrollBehavior()
    var sortMenu by remember { mutableStateOf(false) }
    var moreMenu by remember { mutableStateOf(false) }
    var searchOnline by remember { mutableStateOf(false) }
    if (searchOnline) OnlineSearchSheet(query.trim(), onPick = onAddFrom) { searchOnline = false }
    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = {
            TopAppBar(
                title = {
                    if (collections.size < 2) Text(stringResource(R.string.app_name))
                    else Box {
                        var open by remember { mutableStateOf(false) }
                        TextButton({ open = true }) {
                            Text(collections.firstOrNull { it.first == selected }?.second ?: stringResource(R.string.on_phone),
                                style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Icon(Icons.Filled.ArrowDropDown, stringResource(R.string.choose_collection))
                        }
                        DropdownMenu(open, { open = false }) {
                            collections.forEach { (id, name) ->
                                DropdownMenuItem({ Text(name) }, { open = false; onCollection(id) },
                                    trailingIcon = { if (id == selected) Icon(Icons.Filled.Check, null) })
                            }
                        }
                    }
                },
                scrollBehavior = scroll,
                actions = {
                    IconButton(onClick = onMap) { Icon(Icons.Filled.Map, stringResource(R.string.map)) }
                    IconButton(onClick = onStats) { Icon(Icons.Filled.BarChart, stringResource(R.string.stats)) }
                    IconButton(onClick = onAchievements) { Icon(Icons.Filled.EmojiEvents, stringResource(R.string.achievements)) }
                    Box {
                        IconButton(onClick = { sortMenu = true }) { Icon(Icons.AutoMirrored.Filled.Sort, stringResource(R.string.sort)) }
                        DropdownMenu(sortMenu, { sortMenu = false }) {
                            Sort.entries.forEach { s ->
                                DropdownMenuItem(
                                    text = { Text(stringResource(s.label)) },
                                    onClick = { onSort(s); sortMenu = false },
                                    trailingIcon = { if (s == sort) Icon(Icons.Filled.Check, null) },
                                )
                            }
                        }
                    }
                    Box {
                        IconButton(onClick = { moreMenu = true }) { Icon(Icons.Filled.MoreVert, stringResource(R.string.more_options)) }
                        DropdownMenu(moreMenu, { moreMenu = false }) {
                            DropdownMenuItem({ Text(stringResource(R.string.menu_import_folder)) }, { moreMenu = false; onImportFolder() },
                                leadingIcon = { Icon(Icons.Filled.FolderOpen, null) })
                            DropdownMenuItem({ Text(stringResource(R.string.menu_import_file)) }, { moreMenu = false; onImportFile() },
                                leadingIcon = { Icon(Icons.Filled.UploadFile, null) })
                            DropdownMenuItem({ Text(stringResource(R.string.menu_export)) }, { moreMenu = false; onExport() },
                                leadingIcon = { Icon(Icons.Filled.Save, null) })
                            DropdownMenuItem({ Text(stringResource(R.string.calendar)) }, { moreMenu = false; onCalendar() },
                                leadingIcon = { Icon(Icons.Filled.CalendarMonth, null) })
                            DropdownMenuItem({ Text(stringResource(R.string.settings)) }, { moreMenu = false; onSettings() },
                                leadingIcon = { Icon(Icons.Filled.Settings, null) })
                            DropdownMenuItem({ Text(stringResource(R.string.about)) }, { moreMenu = false; onAbout() },
                                leadingIcon = { Icon(Icons.Filled.Info, null) })
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                SmallFloatingActionButton(onScan) { Icon(Icons.Filled.QrCodeScanner, stringResource(R.string.scan_barcode)) }
                ExtendedFloatingActionButton(onClick = onAdd, icon = { Icon(Icons.Filled.Add, null) }, text = { Text(stringResource(if (wishlist) R.string.add_wish else R.string.add_beer)) })
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            OutlinedTextField(
                value = query,
                onValueChange = onQuery,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                placeholder = { Text(stringResource(R.string.search_hint)) },
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                trailingIcon = { if (query.isNotEmpty()) IconButton({ onQuery("") }) { Icon(Icons.Filled.Clear, stringResource(R.string.clear_search)) } },
                singleLine = true,
                shape = CircleShape,
            )
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp)) {
                SegmentedButton(!wishlist, { onWishlist(false) }, SegmentedButtonDefaults.itemShape(0, 2)) { Text(stringResource(R.string.collection)) }
                SegmentedButton(wishlist, { onWishlist(true) }, SegmentedButtonDefaults.itemShape(1, 2)) {
                    Text(stringResource(R.string.wishlist) + if (wishCount > 0) " ($wishCount)" else "")
                }
            }
            FilterRow(filter, filterOptions, wishlist, onFilter)
            if (wishlist) Text(
                pluralStringResource(R.plurals.wishes_count, wishCount, wishCount),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            ) else Text(
                listOfNotNull(
                    pluralStringResource(R.plurals.beers_count, stats.beers, stats.beers),
                    pluralStringResource(R.plurals.countries_count, stats.countries, stats.countries),
                    pluralStringResource(R.plurals.tastings_count, stats.tastings, stats.tastings),
                    stats.avgRating?.let { stringResource(R.string.avg_rating, "%.1f".format(it)) },
                ).joinToString(" · "),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            )
            when {
                beers == null -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
                beers.isEmpty() -> Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        stringResource(when {
                            wishlist && wishCount == 0 -> R.string.wishlist_empty
                            !wishlist && stats.beers == 0 -> R.string.list_empty
                            else -> R.string.list_no_match
                        }),
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (query.isNotBlank()) FilledTonalButton({ searchOnline = true }, Modifier.padding(top = 16.dp)) {
                        Icon(Icons.Filled.TravelExplore, null, Modifier.padding(end = 8.dp)); Text(stringResource(R.string.search_online_for, query.trim()))
                    }
                }
                else -> LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 160.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(beers, key = { it.id }) { b -> BeerRow(b, imageFile, ratingLine, listRating) { onOpen(b) } }
                    if (query.isNotBlank()) item {
                        TextButton({ searchOnline = true }, Modifier.fillMaxWidth()) {
                            Icon(Icons.Filled.TravelExplore, null, Modifier.padding(end = 8.dp)); Text(stringResource(R.string.search_online_for, query.trim()))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BeerRow(b: Beer, imageFile: (String) -> File, ratingLine: ((Beer) -> String?)?, listRating: ((Beer) -> Double?)?, onClick: () -> Unit) {
    ElevatedCard(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        ListItem(
            colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            leadingContent = { BeerPhoto(b.images.firstOrNull()?.let(imageFile), 56.dp) },
            headlineContent = { Text(b.name.ifBlank { stringResource(R.string.untitled) }, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            supportingContent = {
                Column {
                    val sub = listOf(b.brewery, b.style, b.country).filter { it.isNotBlank() }.joinToString(" · ")
                    if (sub.isNotEmpty()) Text(sub, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val shared = ratingLine?.invoke(b)
                    if (shared != null) Row(verticalAlignment = Alignment.CenterVertically) {
                        listRating?.invoke(b)?.let { Stars(it); Text("  ", style = MaterialTheme.typography.bodySmall) }
                        Text(listOfNotNull(shared, b.date.ifBlank { null }).joinToString(" · "), style = MaterialTheme.typography.bodySmall)
                    }
                    else Row(verticalAlignment = Alignment.CenterVertically) {
                        Stars(b.rating)
                        Text(
                            listOfNotNull(fmt(b.rating).takeIf { b.rating > 0 }, b.date.ifBlank { null }, "×${b.count}".takeIf { b.count > 1 })
                                .joinToString(" · ").let { if (it.isEmpty()) it else "  $it" },
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            },
        )
    }
}

/** Style, country, flavor and "would buy again" as chips with a menu each; flavor and buy-again only for tasted beers. */
@Composable
private fun FilterRow(f: ListFilter, o: ListFilter.Options, wishlist: Boolean, onFilter: (ListFilter) -> Unit) {
    val countryName = { c: String -> if (c.length == 2) java.util.Locale("", c).displayCountry.ifEmpty { c } else c }
    val flavorName = @Composable { k: String -> flavorLabel(k)?.let { stringResource(it) } ?: k }
    val yes = stringResource(R.string.answer_yes); val no = stringResource(R.string.answer_no)
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterMenu(stringResource(R.string.field_style), f.style, o.styles, { it }) { onFilter(f.copy(style = it)) }
        FilterMenu(stringResource(R.string.field_country), f.country, o.countries, countryName) { onFilter(f.copy(country = it)) }
        if (!wishlist) {
            val names = o.flavors.associateWith { flavorName(it) }
            FilterMenu(stringResource(R.string.flavors), f.flavor, o.flavors, { names[it] ?: it }) { onFilter(f.copy(flavor = it)) }
            FilterMenu(stringResource(R.string.buy_again), f.buyAgain?.toString().orEmpty(), listOf("true", "false"), { if (it == "true") yes else no }) {
                onFilter(f.copy(buyAgain = it.toBooleanStrictOrNull()))
            }
            val occasions = dk.hopdiary.data.Beer.OCCASIONS.associateWith { stringResource(occasionLabel(it)!!) }
            FilterMenu(stringResource(R.string.occasion), f.occasion, dk.hopdiary.data.Beer.OCCASIONS, { occasions[it] ?: it }) { onFilter(f.copy(occasion = it)) }
        }
        if (f.active) TextButton({ onFilter(ListFilter()) }) { Text(stringResource(R.string.clear_filters)) }
    }
}

/** A chip showing [label] or the chosen value; its menu offers "All" and [values]. [chosen] empty: no filter. */
@Composable
private fun FilterMenu(label: String, chosen: String, values: List<String>, name: (String) -> String, onPick: (String) -> Unit) {
    if (values.isEmpty() && chosen.isEmpty()) return
    var open by remember { mutableStateOf(false) }
    Box {
        FilterChip(chosen.isNotEmpty(), { open = true }, { Text(if (chosen.isEmpty()) label else "$label: ${name(chosen)}", maxLines = 1) },
            trailingIcon = { Icon(Icons.Filled.ArrowDropDown, null) })
        DropdownMenu(open, { open = false }) {
            DropdownMenuItem({ Text(stringResource(R.string.filter_all)) }, { open = false; onPick("") },
                trailingIcon = { if (chosen.isEmpty()) Icon(Icons.Filled.Check, null) })
            values.forEach { v ->
                DropdownMenuItem({ Text(name(v)) }, { open = false; onPick(v) },
                    trailingIcon = { if (v.equals(chosen, ignoreCase = true)) Icon(Icons.Filled.Check, null) })
            }
        }
    }
}
