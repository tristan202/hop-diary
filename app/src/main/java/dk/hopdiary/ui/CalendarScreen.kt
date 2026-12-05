package dk.hopdiary.ui

import dk.hopdiary.R
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dk.hopdiary.data.Beer
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private val MONTH get() = DateTimeFormatter.ofPattern("LLLL yyyy", Locale.getDefault())
private val DAY get() = DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.FULL)
private val WEEKDAYS get() = java.time.DayOfWeek.entries.map { it.getDisplayName(java.time.format.TextStyle.SHORT, Locale.getDefault()) }
private fun String.cap() = replaceFirstChar { it.uppercase() }

/** "Your Activity" from the old app: every month with the days you tasted beer, or just the active days. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarScreen(all: List<Beer>, imageFile: (String) -> File, onOpen: (Beer) -> Unit, onBack: () -> Unit, scope: (@Composable () -> Unit)? = null) {
    BackHandler(onBack = onBack)
    val days = remember(all) {
        all.mapNotNull { b -> runCatching { LocalDate.parse(b.date) }.getOrNull()?.let { it to b } }.groupBy({ it.first }, { it.second })
    }
    var onlyActive by rememberSaveable { mutableStateOf(false) }
    var selected by rememberSaveable { mutableStateOf<LocalDate?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(stringResource(R.string.calendar))
                        Text(pluralStringResource(R.plurals.active_days, days.size, days.size),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                navigationIcon = { IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
                actions = {
                    scope?.invoke()
                    IconButton({ onlyActive = !onlyActive }) {
                        if (onlyActive) Icon(Icons.Filled.CalendarMonth, stringResource(R.string.show_all_days))
                        else Icon(Icons.AutoMirrored.Filled.ViewList, stringResource(R.string.show_active_days))
                    }
                },
            )
        },
    ) { pad ->
        if (days.isEmpty()) {
            Box(Modifier.padding(pad).fillMaxSize().padding(32.dp), Alignment.Center) {
                Text(stringResource(R.string.calendar_empty),
                    textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            return@Scaffold
        }
        val activeDays = remember(days) { days.keys.sortedDescending() }
        val months = remember(days) {
            val first = YearMonth.from(days.keys.min())
            val last = maxOf(YearMonth.now(), YearMonth.from(days.keys.max()))
            generateSequence(last) { it.minusMonths(1) }.takeWhile { it >= first }.toList()
        }
        val itemYears = if (onlyActive) activeDays.map { it.year } else months.map { it.year } // year of each list row
        val activeInYear = remember(days) { days.keys.groupingBy { it.year }.eachCount() }
        val list = remember(onlyActive) { LazyListState() }
        val scope = rememberCoroutineScope()
        val shownYear by remember(itemYears) { derivedStateOf { itemYears.getOrNull(list.firstVisibleItemIndex) } }

        Column(Modifier.padding(pad)) {
            // jump to a year: the years with beer, newest first (rows are newest first too)
            if (activeInYear.size > 1) LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(activeInYear.keys.sortedDescending()) { y ->
                    val goTo = stringResource(R.string.go_to_year, y, pluralStringResource(R.plurals.active_days, activeInYear.getValue(y), activeInYear.getValue(y)))
                    FilterChip(
                        selected = y == shownYear,
                        onClick = { scope.launch { list.scrollToItem(itemYears.indexOfFirst { it == y }.coerceAtLeast(0)) } },
                        label = { Text("$y · ${activeInYear.getValue(y)}") },
                        modifier = Modifier.semantics { contentDescription = goTo },
                    )
                }
            }
            LazyColumn(state = list, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (onlyActive) {
                    items(activeDays, key = { it.toString() }) { d -> ActiveDay(d, days.getValue(d)) { selected = d } }
                } else {
                    items(months, key = { it.toString() }) { m -> Month(m, days) { selected = it } }
                }
            }
        }
    }

    selected?.let { d ->
        ModalBottomSheet(onDismissRequest = { selected = null }) {
            Text(d.format(DAY).cap(), Modifier.padding(horizontal = 24.dp), style = MaterialTheme.typography.titleMedium)
            LazyColumn(Modifier.navigationBarsPadding()) {
                items(days[d].orEmpty(), key = { it.id }) { b ->
                    ListItem(
                        leadingContent = { BeerPhoto(b.images.firstOrNull()?.let(imageFile), 40.dp) },
                        headlineContent = { Text(b.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        supportingContent = {
                            Text(listOf(b.brewery, b.place).filter { it.isNotBlank() }.joinToString(" · "), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        },
                        trailingContent = { if (b.rating > 0) Stars(b.rating) },
                        modifier = Modifier.clickable { onOpen(b) },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    )
                }
            }
        }
    }
}

@Composable
private fun Month(month: YearMonth, days: Map<LocalDate, List<Beer>>, onDay: (LocalDate) -> Unit) {
    val active = days.keys.count { YearMonth.from(it) == month }
    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            Row(Modifier.padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(month.format(MONTH).cap(), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                if (active > 0) Text(pluralStringResource(R.plurals.active_days, active, active),
                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row {
                WEEKDAYS.forEach {
                    Text(it, Modifier.weight(1f), textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            val blanks = month.atDay(1).dayOfWeek.value - 1 // Monday first
            (0 until blanks + month.lengthOfMonth()).chunked(7).forEach { week ->
                Row {
                    for (i in 0 until 7) {
                        val n = week.getOrNull(i)?.minus(blanks)?.plus(1)
                        Box(Modifier.weight(1f).aspectRatio(1f).padding(2.dp), Alignment.Center) {
                            if (n != null && n >= 1) DayCell(month.atDay(n), days[month.atDay(n)].orEmpty().size, onDay)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DayCell(date: LocalDate, beers: Int, onDay: (LocalDate) -> Unit) {
    val today = date == LocalDate.now()
    if (beers == 0) {
        Text("${date.dayOfMonth}", style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (today) FontWeight.Bold else null,
            color = if (today) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    val desc = "${date.dayOfMonth}. ${date.format(DateTimeFormatter.ofPattern("MMMM", Locale.getDefault()))}: " +
        pluralStringResource(R.plurals.beers_count, beers, beers)
    Column(
        Modifier.fillMaxSize().clip(CircleShape).background(MaterialTheme.colorScheme.primary).clickable { onDay(date) }
            .semantics(mergeDescendants = true) { contentDescription = desc },
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("${date.dayOfMonth}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimary)
        if (beers > 1) Text("$beers", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimary)
    }
}

@Composable
private fun ActiveDay(date: LocalDate, beers: List<Beer>, onClick: () -> Unit) {
    val countries = beers.map { it.country.trim().lowercase() }.filter { it.isNotEmpty() }.toSet().size
    val avg = beers.filter { it.rating > 0 }.map { it.rating }.takeIf { it.isNotEmpty() }?.average()
    ElevatedCard(onClick, Modifier.fillMaxWidth()) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(
                Modifier.size(64.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.primary),
                verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(date.format(DateTimeFormatter.ofPattern("EEE", Locale.getDefault())), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimary)
                Text("${date.dayOfMonth}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimary)
            }
            Spacer(Modifier.size(16.dp))
            Column(Modifier.weight(1f)) {
                Text(date.format(MONTH).cap(), style = MaterialTheme.typography.titleMedium)
                Text(
                    listOfNotNull(
                        pluralStringResource(R.plurals.beers_count, beers.size, beers.size),
                        pluralStringResource(R.plurals.countries_count, countries, countries).takeIf { countries > 0 },
                        avg?.let { stringResource(R.string.avg_rating, "%.1f".format(it)) },
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(beers.joinToString(", ") { it.name }, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
