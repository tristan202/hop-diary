package dk.hopdiary.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import dk.hopdiary.R
import dk.hopdiary.data.server.ServerCollection
import dk.hopdiary.data.server.User

const val DEFAULT_SERVER = "https://sideneksistererikke.dk/hopdiary/"

/** The "Server" part of Settings: sign in, or who is signed in with sync and logout; plus the dialogs those lead to. */
@Composable
fun ServerSection(
    user: User?,
    base: String?,
    status: String,
    busy: Boolean,
    error: String?,
    unsent: Int?,
    uploadOffer: Boolean,
    collections: List<ServerCollection>,
    hasLocal: Boolean,
    onLogin: (String, String, String) -> Unit,
    onSync: () -> Unit,
    onLogout: (force: Boolean) -> Unit,
    onDismissUnsent: () -> Unit,
    onUpload: (Long) -> Unit,
    onOfferUpload: (Boolean) -> Unit,
) {
    Text(stringResource(R.string.server), style = MaterialTheme.typography.titleMedium)
    Text(stringResource(R.string.server_text), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (user == null) {
        var address by rememberSaveable { mutableStateOf(base ?: DEFAULT_SERVER) }
        var name by rememberSaveable { mutableStateOf("") }
        var password by remember { mutableStateOf("") }
        OutlinedTextField(address, { address = it }, label = { Text(stringResource(R.string.server_address)) }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri), modifier = Modifier.fillMaxWidth())
        OutlinedTextField(name, { name = it }, label = { Text(stringResource(R.string.username)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(password, { password = it }, label = { Text(stringResource(R.string.password)) }, singleLine = true,
            visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth())
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Button({ onLogin(address, name, password) }, enabled = !busy && address.isNotBlank() && name.isNotBlank() && password.isNotEmpty()) {
            Text(stringResource(R.string.log_in))
        }
    } else {
        val host = base?.let { runCatching { java.net.URI(it).host }.getOrNull() } ?: base.orEmpty()
        Text(stringResource(R.string.logged_in_as, user.displayName, host))
        if (status.isNotBlank()) Text(status, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onSync, enabled = !busy) { Text(stringResource(R.string.sync_now)) }
            OutlinedButton({ onLogout(false) }, enabled = !busy) { Text(stringResource(R.string.log_out)) }
        }
        if (hasLocal && collections.isNotEmpty()) TextButton({ onOfferUpload(true) }, enabled = !busy) { Text(stringResource(R.string.upload_phone)) }
    }

    unsent?.let { n ->
        AlertDialog(
            onDismissRequest = onDismissUnsent,
            title = { Text(stringResource(R.string.unsent_title)) },
            text = { Text(stringResource(R.string.unsent_text, n)) },
            confirmButton = { TextButton({ onLogout(true) }) { Text(stringResource(R.string.log_out_delete), color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onDismissUnsent) { Text(stringResource(R.string.cancel)) } },
        )
    }

    if (uploadOffer && collections.isNotEmpty()) {
        var chosen by remember { mutableStateOf(collections.first().id) }
        AlertDialog(
            onDismissRequest = { onOfferUpload(false) },
            title = { Text(stringResource(R.string.upload_title)) },
            text = {
                Column {
                    Text(stringResource(R.string.upload_text, collections.firstOrNull { it.id == chosen }?.name.orEmpty()))
                    if (collections.size > 1) collections.forEach { c ->
                        Row(Modifier.fillMaxWidth().selectable(chosen == c.id) { chosen = c.id }, verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(chosen == c.id, { chosen = c.id }); Text(c.name)
                        }
                    }
                }
            },
            confirmButton = { TextButton({ onUpload(chosen) }) { Text(stringResource(R.string.upload)) } },
            dismissButton = { TextButton({ onOfferUpload(false) }) { Text(stringResource(R.string.not_now)) } },
        )
    }
}
