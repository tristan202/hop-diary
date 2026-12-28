package dk.hopdiary.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dk.hopdiary.R
import dk.hopdiary.data.server.Request

class Requests(val list: List<Request>, val beers: suspend (Long) -> List<String>, val onAnswer: (Request, Boolean) -> Unit, val onRemove: (Request) -> Unit)

/** Beers waiting for my yes or no, and what became of those I sent: one card each, above the list. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RequestCards(requests: Requests) {
    var shown by remember { mutableStateOf<Request?>(null) }
    shown?.let { r -> RequestBeers(r, requests.beers) { shown = null } }
    Column(
        Modifier.fillMaxWidth().heightIn(max = 260.dp).verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        requests.list.forEach { r ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Text(requestText(r), style = MaterialTheme.typography.bodyMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (r.incoming) {
                            Button({ requests.onAnswer(r, true) }) { Text(stringResource(R.string.approve)) }
                            FilledTonalButton({ requests.onAnswer(r, false) }) { Text(stringResource(R.string.reject)) }
                            TextButton({ shown = r }) { Text(stringResource(R.string.request_show)) }
                        } else TextButton({ requests.onRemove(r) }) { Text(stringResource(if (r.status == "pending") R.string.request_undo else R.string.close)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun requestText(r: Request): String = when {
    r.incoming -> stringResource(if (r.move) R.string.request_move else R.string.request_copy, r.user, r.collection, r.n.toString())
    r.status == "approved" -> stringResource(R.string.request_approved, r.owner, r.collection, r.done.toString()) +
        if (r.kept > 0) "\n" + stringResource(R.string.transfer_kept, r.kept.toString()) else ""
    else -> stringResource(if (r.status == "rejected") R.string.request_rejected else R.string.request_waiting, r.owner, r.collection, r.n.toString())
}

@Composable
private fun RequestBeers(r: Request, load: suspend (Long) -> List<String>, onClose: () -> Unit) {
    var beers by remember { mutableStateOf<List<String>?>(null) }
    LaunchedEffect(r.id) { beers = load(r.id) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(requestText(r), style = MaterialTheme.typography.titleMedium) },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(beers ?: listOf(null)) { Text(it ?: stringResource(R.string.loading)) }
            }
        },
        confirmButton = { TextButton(onClose) { Text(stringResource(R.string.close)) } },
    )
}
