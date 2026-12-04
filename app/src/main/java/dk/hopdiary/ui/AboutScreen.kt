package dk.hopdiary.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dk.hopdiary.BuildConfig
import dk.hopdiary.R
import dk.hopdiary.data.Updater

// names, not translated
private val MEMBERS = listOf("Lord Benjamin", "Lord Puddi", "Lord Michael", "Lord Bo", "Lord Allan", "Mobi")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutScreen(onCheckUpdate: () -> Unit, snackbar: SnackbarHostState, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val ctx = LocalContext.current
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.about)) },
                navigationIcon = { IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { pad ->
        Column(
            Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(24.dp).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(Modifier.size(112.dp).clip(CircleShape).background(Color(0xFF8B5000)), Alignment.Center) {
                Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.size(168.dp))
            }
            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineMedium)
            Text(stringResource(R.string.version, BuildConfig.VERSION_NAME), color = MaterialTheme.colorScheme.onSurfaceVariant)
            ElevatedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.about_dedication), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                    Text(stringResource(R.string.about_members), style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
                    MEMBERS.forEach { Text(it, fontWeight = FontWeight.Medium) }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onCheckUpdate) { Icon(Icons.Filled.SystemUpdate, null, Modifier.padding(end = 8.dp)); Text(stringResource(R.string.check_updates)) }
                OutlinedButton({ ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(Updater.PAGE))) }) {
                    Icon(Icons.Filled.Code, null, Modifier.padding(end = 8.dp)); Text("GitHub")
                }
            }
        }
    }
}

@Composable
fun UpdateDialog(release: Updater.Release, onUpdate: () -> Unit, onLater: () -> Unit) = AlertDialog(
    onDismissRequest = onLater,
    icon = { Icon(Icons.Filled.SystemUpdate, null) },
    title = { Text(stringResource(R.string.update_available_title)) },
    text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.update_available_text, release.version))
            if (release.notes.isNotBlank()) Text(release.notes, style = MaterialTheme.typography.bodySmall)
        }
    },
    confirmButton = { TextButton(onUpdate) { Text(stringResource(R.string.update_now)) } },
    dismissButton = { TextButton(onLater) { Text(stringResource(R.string.update_later)) } },
)

@Composable
fun DownloadingDialog() = AlertDialog(
    onDismissRequest = {},
    title = { Text(stringResource(R.string.update_downloading)) },
    text = { Box(Modifier.fillMaxWidth(), Alignment.Center) { CircularProgressIndicator() } },
    confirmButton = {},
)
