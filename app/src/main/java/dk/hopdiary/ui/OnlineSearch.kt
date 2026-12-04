package dk.hopdiary.ui

import dk.hopdiary.R
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dk.hopdiary.data.CatalogBeer

// Search pages of the big beer sites, opened in the browser. Only Catalog.beer has an API anyone can use
// (free personal key); Untappd needs approved app keys and BeerAdvocate has none.
private val SITES = listOf(
    Triple("Untappd", "untappd.com", "https://untappd.com/search?q="),
    Triple("BeerAdvocate", "beeradvocate.com", "https://www.beeradvocate.com/search/?qt=beer&q="),
    Triple("Catalog.beer", "catalog.beer", "https://catalog.beer/search?type=beer&q="),
    Triple("Google", "google.com", "https://www.google.com/search?q=beer+"),
)

fun searchUrl(base: String, query: String): String = base + Uri.encode(query.trim())

private fun open(ctx: Context, url: String) = try {
    ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
} catch (_: ActivityNotFoundException) {
    Toast.makeText(ctx, ctx.getString(R.string.no_browser), Toast.LENGTH_SHORT).show()
}

/** [onPick] set (edit screen): Catalog.beer results at the top fill in the form. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OnlineSearchSheet(query: String, onPick: ((CatalogBeer.Hit) -> Unit)? = null, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.navigationBarsPadding().padding(bottom = 16.dp).verticalScroll(rememberScrollState())) {
            Text(
                stringResource(R.string.search_for, query),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
            if (onPick != null) {
                CatalogResults(query) { onPick(it); onDismiss() }
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                Text(stringResource(R.string.open_in_browser), style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp))
            }
            for ((name, host, base) in SITES) ListItem(
                headlineContent = { Text(name) },
                supportingContent = { Text(host) },
                leadingContent = { Icon(Icons.Filled.Public, null) },
                trailingContent = { Icon(Icons.AutoMirrored.Filled.OpenInNew, stringResource(R.string.opens_in_browser)) },
                modifier = Modifier.clickable { open(ctx, searchUrl(base, query)); onDismiss() },
            )
        }
    }
}

@Composable
private fun CatalogResults(query: String, onPick: (CatalogBeer.Hit) -> Unit) {
    val ctx = LocalContext.current
    var key by remember { mutableStateOf(CatalogBeer.key(ctx)) }
    var editKey by remember { mutableStateOf(key.isBlank()) }
    var result by remember { mutableStateOf<Result<List<CatalogBeer.Hit>>?>(null) }

    if (editKey) {
        var input by remember { mutableStateOf(key) }
        Column(Modifier.padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.catalog_fetch), style = MaterialTheme.typography.titleSmall)
            Text(
                stringResource(R.string.catalog_needs_key),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                input, { input = it }, label = { Text(stringResource(R.string.api_key)) }, singleLine = true,
                leadingIcon = { Icon(Icons.Filled.Key, null) }, modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button({ CatalogBeer.setKey(ctx, input); key = input.trim(); editKey = false; result = null },
                    enabled = input.isNotBlank()) { Text(stringResource(R.string.save_key)) }
                TextButton({ open(ctx, CatalogBeer.ACCOUNT_URL) }) { Text(stringResource(R.string.get_key)) }
            }
        }
        return
    }

    LaunchedEffect(key, query) { result = null; result = runCatching { CatalogBeer.search(key, query) } }
    val r = result
    Box(Modifier.fillMaxWidth().heightIn(min = 56.dp), contentAlignment = Alignment.CenterStart) {
        when {
            r == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
            r.isFailure -> ListItem(
                headlineContent = { Text(r.exceptionOrNull().let { e -> if (e is CatalogBeer.BadKey) stringResource(R.string.bad_key) else e?.message ?: stringResource(R.string.error) }) },
                supportingContent = { Text("Catalog.beer") },
                trailingContent = { TextButton({ editKey = true }) { Text(stringResource(R.string.change_key)) } },
            )
            r.getOrThrow().isEmpty() -> ListItem(headlineContent = { Text(stringResource(R.string.catalog_none)) })
            else -> Column {
                for (hit in r.getOrThrow()) ListItem(
                    headlineContent = { Text(hit.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    supportingContent = {
                        Text(listOfNotNull(hit.brewer.ifBlank { null }, hit.style.ifBlank { null }, hit.abv?.let { "${fmt(it)} %" })
                            .joinToString(" · "), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    },
                    trailingContent = { Icon(Icons.Filled.Download, stringResource(R.string.fill_in)) },
                    modifier = Modifier.clickable { onPick(hit) },
                )
            }
        }
    }
}
