package dk.hopdiary.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.StarHalf
import androidx.compose.material.icons.filled.LocalDrink
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import java.io.File

fun starIcon(rating: Double, star: Int) = when {
    rating >= star -> Icons.Filled.Star
    rating >= star - 0.5 -> Icons.AutoMirrored.Filled.StarHalf
    else -> Icons.Filled.StarBorder
}

@Composable
fun Stars(rating: Double, size: Dp = 16.dp) = Row {
    for (i in 1..5) Icon(starIcon(rating, i), null, Modifier.size(size), tint = MaterialTheme.colorScheme.primary)
}

/** Bumped after a server sync has fetched photos, so photos that were missing are looked for again. */
val photoVersion = androidx.compose.runtime.mutableIntStateOf(0)

@Composable
private fun present(file: File?): File? {
    val v = photoVersion.intValue
    return androidx.compose.runtime.remember(file, v) { file?.takeIf { it.exists() } }
}

@Composable
fun BeerPhoto(file: File?, size: Dp, modifier: Modifier = Modifier) {
    val m = modifier.size(size).clip(RoundedCornerShape(12.dp))
    val shown = present(file)
    if (shown == null) Box(m.background(MaterialTheme.colorScheme.secondaryContainer), contentAlignment = Alignment.Center) {
        Icon(Icons.Filled.LocalDrink, null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
    } else AsyncImage(model = shown, contentDescription = null, modifier = m, contentScale = ContentScale.Crop)
}

fun fmt(d: Double?) = when {
    d == null -> ""
    d % 1.0 == 0.0 -> d.toLong().toString()
    else -> d.toString()
}
