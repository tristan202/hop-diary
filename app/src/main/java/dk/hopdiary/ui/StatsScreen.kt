package dk.hopdiary.ui

import androidx.compose.ui.platform.LocalContext
import dk.hopdiary.R
import dk.hopdiary.data.FlavorStats
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dk.hopdiary.data.Bar
import dk.hopdiary.data.CollectionStats

// One hue (the theme's primary) for every chart: each chart shows a single measure, so color carries no identity.

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsScreen(s: CollectionStats, f: FlavorStats?, onBack: () -> Unit, scope: (@Composable () -> Unit)? = null) {
    BackHandler(onBack = onBack)
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.stats)) },
                navigationIcon = { IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
                actions = { scope?.invoke() },
            )
        },
    ) { pad ->
        if (s.beers == 0) {
            Box(Modifier.padding(pad).fillMaxSize().padding(32.dp), Alignment.Center) {
                Text(stringResource(R.string.stats_empty),
                    textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            return@Scaffold
        }
        LazyColumn(
            Modifier.padding(pad),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Tile("${s.beers}", pluralStringResource(R.plurals.beers_word, s.beers), Modifier.weight(1f))
                        Tile("${s.tastings}", pluralStringResource(R.plurals.tastings_word, s.tastings), Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Tile("${s.countries}", pluralStringResource(R.plurals.countries_word, s.countries), Modifier.weight(1f))
                        Tile("${s.breweries}", pluralStringResource(R.plurals.breweries_word, s.breweries), Modifier.weight(1f))
                        Tile(s.avgRating?.let { "%.1f".format(it) } ?: "–", stringResource(R.string.avg_stars), Modifier.weight(1f))
                    }
                }
            }
            if (s.perYear.isNotEmpty()) item { ChartCard(R.string.chart_per_year, R.string.chart_per_year_sub) { Columns(s.perYear) } }
            if (s.ratings.any { it.value > 0 }) item { ChartCard(R.string.rating, R.string.chart_ratings_sub) { Columns(s.ratings) } }
            if (s.abv.any { it.value > 0 }) item { ChartCard(R.string.field_abv, R.string.chart_count_sub) { Columns(s.abv) } }
            if (s.topCountries.isNotEmpty()) item { ChartCard(R.string.chart_countries, R.string.chart_top_sub) { HBars(s.topCountries) } }
            if (s.topBreweries.isNotEmpty()) item { ChartCard(R.string.chart_breweries, R.string.chart_top_sub) { HBars(s.topBreweries) } }
            if (s.topStyles.isNotEmpty()) item { ChartCard(R.string.chart_styles, R.string.chart_top_sub) { HBars(s.topStyles) } }
            // the label carries the average rating of the tastings with that word
            if (f != null && f.tags.isNotEmpty()) item {
                ChartCard(R.string.flavors, R.string.chart_top_sub) {
                    HBars(f.tags.map { t -> Bar(stringResource(flavorLabel(t.key)!!) + (t.avg?.let { " · %.1f★".format(it) } ?: ""), t.count) })
                }
            }
            if (f != null && f.answers > 0) item {
                ElevatedCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.buy_again), style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(R.string.buy_again_share, "${Math.round(100.0 * f.yes / f.answers)} %", f.answers))
                    }
                }
            }
        }
    }
}

@Composable
private fun Tile(value: String, label: String, modifier: Modifier) = Card(
    modifier, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(value, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSecondaryContainer)
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSecondaryContainer)
    }
}

@Composable
private fun ChartCard(title: Int, subtitle: Int, content: @Composable () -> Unit) = ElevatedCard(Modifier.fillMaxWidth()) {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column {
            Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(subtitle), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        content()
    }
}

/** Vertical bars on a shared baseline, value above each bar (zeros left unlabelled), category below. */
@Composable
private fun Columns(bars: List<Bar>) {
    val res = LocalContext.current.resources
    val max = bars.maxOf { it.value }.coerceAtLeast(1)
    val everyOther = bars.size > 10 // keep axis labels from colliding
    Column(Modifier.clearAndSetSemantics { contentDescription = bars.joinToString(", ") { "${it.label}: " + res.getQuantityString(R.plurals.beers_count, it.value, it.value) } }) {
        Row(Modifier.fillMaxWidth().height(140.dp), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.Bottom) {
            for (b in bars) Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.Bottom, horizontalAlignment = Alignment.CenterHorizontally) {
                if (b.value > 0) Text("${b.value}", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                Box(
                    Modifier.fillMaxWidth().fillMaxHeight(b.value * 0.82f / max)
                        .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)).background(MaterialTheme.colorScheme.primary),
                )
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.outlineVariant))
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            bars.forEachIndexed { i, b ->
                Text(
                    if (!everyOther || i % 2 == 0) b.label else "", Modifier.weight(1f),
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center, maxLines = 1, softWrap = false, overflow = TextOverflow.Visible,
                )
            }
        }
    }
}

/** Ranked horizontal bars: name, bar, count. */
@Composable
private fun HBars(bars: List<Bar>) {
    val res = LocalContext.current.resources
    val max = bars.maxOf { it.value }.coerceAtLeast(1)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (b in bars) Row(
            Modifier.clearAndSetSemantics { contentDescription = "${b.label}: " + res.getQuantityString(R.plurals.beers_count, b.value, b.value) },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(b.label, Modifier.width(120.dp), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Box(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                Box(
                    Modifier.fillMaxWidth(b.value.toFloat() / max).height(16.dp)
                        .clip(RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp)).background(MaterialTheme.colorScheme.primary),
                )
            }
            Text("${b.value}", Modifier.width(32.dp), style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.End)
        }
    }
}
