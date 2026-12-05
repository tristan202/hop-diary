package dk.hopdiary.ui

import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.core.content.ContextCompat
import dk.hopdiary.R
import dk.hopdiary.data.Beer
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import androidx.compose.ui.graphics.luminance
import org.osmdroid.views.overlay.CopyrightOverlay
import org.osmdroid.views.overlay.Marker
import java.io.File
import kotlin.math.roundToLong

/** Beers tasted within ~10 m of each other share a pin. */
private data class Spot(val lat: Double, val lng: Double, val beers: List<Beer>) {
    val name get() = beers.map { it.place.trim() }.filter { it.isNotEmpty() }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
}

private fun spots(beers: List<Beer>) = beers.filter { it.lat != null && it.lng != null }
    .groupBy { (it.lat!! * 10_000).roundToLong() to (it.lng!! * 10_000).roundToLong() }
    .values.map { g -> Spot(g[0].lat!!, g[0].lng!!, g.sortedByDescending { it.date }) }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MapScreen(all: List<Beer>, locating: String?, imageFile: (String) -> File, onOpen: (Beer) -> Unit, onBack: () -> Unit, scope: (@Composable () -> Unit)? = null) {
    BackHandler(onBack = onBack)
    val ctx = LocalContext.current
    val spots = remember(all) { spots(all) }
    val unplaced = all.count { it.lat == null }
    var selected by rememberSaveable { mutableStateOf<Pair<Double, Double>?>(null) }
    val spot = spots.firstOrNull { it.lat to it.lng == selected }

    val map = remember {
        // OSM's tile policy asks every app to identify itself
        Configuration.getInstance().load(ctx, ctx.getSharedPreferences("osmdroid", 0))
        Configuration.getInstance().userAgentValue = ctx.packageName
        MapView(ctx).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            minZoomLevel = 2.0
            controller.setZoom(3.0)
            controller.setCenter(GeoPoint(55.7, 12.5))
        }
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val obs = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_RESUME) map.onResume() else if (e == Lifecycle.Event.ON_PAUSE) map.onPause()
        }
        lifecycle.addObserver(obs)
        onDispose { lifecycle.removeObserver(obs); map.onDetach() }
    }
    val pin = remember { ContextCompat.getDrawable(ctx, R.drawable.ic_map_pin) }
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val unknownPlace = stringResource(R.string.unknown_place)
    var fittedTo by remember { mutableStateOf(-1) } // re-fit while lookups add pins, not on every recomposition

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(stringResource(R.string.map))
                        Text(
                            pluralStringResource(R.plurals.places_count, spots.size, spots.size) +
                                (if (unplaced > 0) " · " + stringResource(R.string.without_location, pluralStringResource(R.plurals.beers_count, unplaced, unplaced)) else ""),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = { IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
                actions = { scope?.invoke() },
            )
        },
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            AndroidView({ map }, Modifier.fillMaxSize()) { m ->
                m.overlayManager.tilesOverlay.setColorFilter(if (dark) DARK_TILES else null)
                m.overlays.clear()
                m.overlays.add(CopyrightOverlay(m.context).apply { if (dark) setTextColor(android.graphics.Color.WHITE) }) // "© OpenStreetMap contributors" is required
                for (s in spots) m.overlays.add(Marker(m).apply {
                    position = GeoPoint(s.lat, s.lng)
                    icon = pin
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                    title = s.name ?: unknownPlace
                    setOnMarkerClickListener { _, _ -> selected = s.lat to s.lng; true }
                })
                if (spots.isNotEmpty() && fittedTo != spots.size) {
                    fittedTo = spots.size
                    val points = spots.map { GeoPoint(it.lat, it.lng) }
                    m.post {
                        if (points.size == 1) { m.controller.setZoom(15.0); m.controller.setCenter(points[0]) }
                        else m.zoomToBoundingBox(BoundingBox.fromGeoPointsSafe(points).increaseByScale(1.3f), false)
                    }
                }
                m.invalidate()
            }

            if (locating != null) ElevatedCard(Modifier.align(Alignment.TopCenter).padding(12.dp)) {
                Column(Modifier.padding(12.dp)) {
                    Text(locating, style = MaterialTheme.typography.bodyMedium)
                    LinearProgressIndicator(Modifier.padding(top = 8.dp).fillMaxWidth())
                }
            } else if (spots.isEmpty()) ElevatedCard(Modifier.align(Alignment.TopCenter).padding(12.dp)) {
                Text(
                    stringResource(R.string.map_empty),
                    Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium,
                )
            }

            if (spot != null) ElevatedCard(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(12.dp).navigationBarsPadding()) {
                ListItem(
                    headlineContent = { Text(spot.name ?: unknownPlace, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    supportingContent = { Text(pluralStringResource(R.plurals.beers_count, spot.beers.size, spot.beers.size)) },
                    trailingContent = { IconButton({ selected = null }) { Icon(Icons.Filled.Close, stringResource(R.string.close)) } },
                )
                LazyColumn(Modifier.heightIn(max = 280.dp)) {
                    items(spot.beers, key = { it.id }) { b ->
                        ListItem(
                            leadingContent = { BeerPhoto(b.images.firstOrNull()?.let(imageFile), 40.dp) },
                            headlineContent = { Text(b.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            supportingContent = {
                                Text(listOf(b.brewery, b.date).filter { it.isNotBlank() }.joinToString(" · "), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            },
                            trailingContent = { if (b.rating > 0) Stars(b.rating) },
                            modifier = Modifier.clickable { onOpen(b) },
                        )
                    }
                }
            }
        }
    }
}

// OSM has no dark tiles: invert them, then turn the hue 180° so water stays blue and land goes near-black
private val DARK_TILES = android.graphics.ColorMatrixColorFilter(
    android.graphics.ColorMatrix(floatArrayOf(-1f, 0f, 0f, 0f, 255f, 0f, -1f, 0f, 0f, 255f, 0f, 0f, -1f, 0f, 255f, 0f, 0f, 0f, 1f, 0f)).apply {
        postConcat(android.graphics.ColorMatrix(floatArrayOf(
            -0.574f, 1.43f, 0.144f, 0f, 0f,
            0.426f, 0.43f, 0.144f, 0f, 0f,
            0.426f, 1.43f, -0.856f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f,
        )))
    }
)
