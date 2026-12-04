package dk.hopdiary.ui

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.core.content.FileProvider
import dk.hopdiary.R
import dk.hopdiary.data.Beer
import java.io.File

// The old app's share options: which fields and which photos go along. The choice is remembered.
private val FIELDS = listOf(
    "brewery" to R.string.field_brewery, "style" to R.string.field_style, "country" to R.string.field_country,
    "rating" to R.string.rating, "place" to R.string.field_place, "abv" to R.string.field_abv, "notes" to R.string.field_notes,
)

private fun Beer.value(field: String) = when (field) {
    "brewery" -> brewery
    "style" -> style
    "country" -> country
    "rating" -> if (rating > 0) "★".repeat(rating.toInt()) + (if (rating % 1 != 0.0) "½" else "") + " (${fmt(rating)}/5)" else ""
    "place" -> place
    "abv" -> abv?.let { "${fmt(it)} %" }.orEmpty()
    else -> notes
}.trim()

/** The text that is shared: the name, then one "Label: value" line per chosen field. */
fun shareText(beer: Beer, fields: List<Pair<String, String>>) = buildString {
    append(beer.name)
    for ((label, value) in fields) if (value.isNotBlank()) append("\n").append(label).append(": ").append(value)
}

@Composable
fun ShareDialog(beer: Beer, imageFile: (String) -> File, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("settings", Context.MODE_PRIVATE) }
    val fields = FIELDS.filter { beer.value(it.first).isNotEmpty() }
    val chosen = remember {
        val saved = prefs.getStringSet("share_fields", null) ?: FIELDS.map { it.first }.toSet()
        mutableStateMapOf<String, Boolean>().apply { FIELDS.forEach { (f, _) -> put(f, f in saved) } }
    }
    val photos = beer.images.filter { imageFile(it).exists() }
    val photoChosen = remember { mutableStateMapOf<Int, Boolean>().apply { photos.indices.forEach { put(it, it == 0) } } }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.Share, null) },
        title = { Text(stringResource(R.string.share_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.share_include), style = MaterialTheme.typography.labelLarge)
                for ((f, label) in fields) CheckRow(stringResource(label), chosen[f] == true) { chosen[f] = it }
                photos.indices.forEach { i ->
                    CheckRow(stringResource(R.string.share_photo, i + 1), photoChosen[i] == true) { photoChosen[i] = it }
                }
            }
        },
        confirmButton = {
            TextButton({
                prefs.edit().putStringSet("share_fields", chosen.filterValues { it }.keys.toSet()).apply()
                val text = shareText(beer, fields.filter { chosen[it.first] == true }.map { (f, label) -> ctx.getString(label) to beer.value(f) })
                val uris = photos.filterIndexed { i, _ -> photoChosen[i] == true }
                    .map { FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", imageFile(it)) }
                ctx.startActivity(Intent.createChooser(shareIntent(text, uris), ctx.getString(R.string.share_title)))
                onDismiss()
            }) { Text(stringResource(R.string.share)) }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

private fun shareIntent(text: String, uris: List<Uri>) = when (uris.size) {
    0 -> Intent(Intent.ACTION_SEND).setType("text/plain")
    1 -> Intent(Intent.ACTION_SEND).setType("image/jpeg").putExtra(Intent.EXTRA_STREAM, uris[0])
    else -> Intent(Intent.ACTION_SEND_MULTIPLE).setType("image/jpeg").putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
}.apply {
    putExtra(Intent.EXTRA_TEXT, text)
    if (uris.isNotEmpty()) {
        // the chooser and the receiving app may only read the photos through these grants
        clipData = ClipData.newRawUri(null, uris[0]).also { c -> uris.drop(1).forEach { c.addItem(ClipData.Item(it)) } }
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
}

@Composable
private fun CheckRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) = Row(
    Modifier.fillMaxWidth().toggleable(checked, role = Role.Checkbox, onValueChange = onChange),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.Start,
) {
    Checkbox(checked, onCheckedChange = null)
    Text(label, style = MaterialTheme.typography.bodyLarge)
}
