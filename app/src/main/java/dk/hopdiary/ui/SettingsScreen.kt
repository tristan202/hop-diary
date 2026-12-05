package dk.hopdiary.ui

import dk.hopdiary.R
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import dk.hopdiary.data.BackupInfo
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Key
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dk.hopdiary.data.CatalogBeer
import dk.hopdiary.data.Vision

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    theme: ThemeMode,
    onTheme: (ThemeMode) -> Unit,
    backup: BackupInfo,
    onPickBackup: (Uri) -> Unit,
    onBackupNow: () -> Unit,
    onBackupOff: () -> Unit,
    onBack: () -> Unit,
    server: @Composable () -> Unit = {},
    /** Signed in: the file backup covers only the collection On the phone, and says so. */
    localOnly: Boolean = false,
) {
    val pickBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { it?.let(onPickBackup) }
    val pickExisting = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(onPickBackup) }
    val ctx = LocalContext.current
    var saved by remember { mutableStateOf(CatalogBeer.key(ctx)) }
    var key by remember { mutableStateOf(saved) }
    fun save(v: String) {
        CatalogBeer.setKey(ctx, v); saved = v.trim(); key = saved
        Toast.makeText(ctx, ctx.getString(if (saved.isEmpty()) R.string.key_deleted else R.string.key_saved), Toast.LENGTH_SHORT).show()
    }
    BackHandler(onBack = onBack)
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings)) },
                navigationIcon = { IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
            )
        },
    ) { pad ->
        Column(
            Modifier.padding(pad).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.appearance), style = MaterialTheme.typography.titleMedium)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                ThemeMode.entries.forEachIndexed { i, t ->
                    SegmentedButton(theme == t, { onTheme(t) }, SegmentedButtonDefaults.itemShape(i, ThemeMode.entries.size)) { Text(stringResource(t.label)) }
                }
            }

            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            server()

            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            Text("Catalog.beer", style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.catalog_settings_text),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                key, { key = it }, label = { Text(stringResource(R.string.api_key)) }, singleLine = true,
                leadingIcon = { Icon(Icons.Filled.Key, null) }, modifier = Modifier.fillMaxWidth(),
                supportingText = { Text(stringResource(if (saved.isEmpty()) R.string.no_key_saved else R.string.key_is_saved)) },
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button({ save(key) }, enabled = key.isNotBlank() && key.trim() != saved) { Text(stringResource(R.string.save)) }
                if (saved.isNotEmpty()) OutlinedButton({ save("") }) { Text(stringResource(R.string.delete_key)) }
                TextButton({
                    runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(CatalogBeer.ACCOUNT_URL))) }
                }) { Text(stringResource(R.string.get_key)) }
            }

            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            VisionSettings()

            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            Text(stringResource(R.string.backup_sync), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.backup_text),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (localOnly) Text(stringResource(R.string.backup_local_only), style = MaterialTheme.typography.bodyMedium)
            ListItem(
                leadingContent = { Icon(if (backup.where == null) Icons.Filled.CloudOff else Icons.Filled.CloudDone, null) },
                headlineContent = { Text(backup.where ?: stringResource(R.string.off)) },
                supportingContent = { if (backup.status.isNotBlank()) Text(backup.status) },
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button({ pickBackup.launch("hopdiary-backup.zip") }) { Text(stringResource(if (backup.where == null) R.string.create_file else R.string.new_file)) }
                OutlinedButton({ pickExisting.launch(arrayOf("application/zip", "application/octet-stream")) }) { Text(stringResource(R.string.use_existing_file)) }
            }
            if (backup.where != null) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onBackupNow) { Text(stringResource(R.string.sync_now)) }
                TextButton(onBackupOff) { Text(stringResource(R.string.turn_off)) }
            }
        }
    }
}

@Composable
private fun VisionSettings() {
    val ctx = LocalContext.current
    var provider by remember { mutableStateOf(Vision.provider(ctx)) }
    var saved by remember(provider) { mutableStateOf(Vision.key(ctx, provider)) }
    var key by remember(provider) { mutableStateOf(saved) }
    fun save(v: String) {
        Vision.setKey(ctx, provider, v); saved = v.trim(); key = saved
        Toast.makeText(ctx, ctx.getString(if (saved.isEmpty()) R.string.key_deleted else R.string.key_saved), Toast.LENGTH_SHORT).show()
    }
    Text(stringResource(R.string.vision_title), style = MaterialTheme.typography.titleMedium)
    Text(stringResource(R.string.vision_text), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        Vision.Provider.entries.forEachIndexed { i, p ->
            SegmentedButton(provider == p, { provider = p; Vision.setProvider(ctx, p) }, SegmentedButtonDefaults.itemShape(i, Vision.Provider.entries.size)) {
                Text(p.label)
            }
        }
    }
    OutlinedTextField(
        key, { key = it }, label = { Text("${provider.label} – ${stringResource(R.string.api_key)}") }, singleLine = true,
        leadingIcon = { Icon(Icons.Filled.Key, null) }, modifier = Modifier.fillMaxWidth(),
        supportingText = { Text(stringResource(if (saved.isEmpty()) R.string.no_key_saved else R.string.key_is_saved)) },
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button({ save(key) }, enabled = key.isNotBlank() && key.trim() != saved) { Text(stringResource(R.string.save)) }
        if (saved.isNotEmpty()) OutlinedButton({ save("") }) { Text(stringResource(R.string.delete_key)) }
        TextButton({ runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(provider.keyUrl))) } }) { Text(stringResource(R.string.get_key)) }
    }
}
