package dk.hopdiary.ui

import androidx.compose.ui.platform.LocalContext
import dk.hopdiary.R
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import dk.hopdiary.data.Achievement

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AchievementsScreen(list: List<Achievement>, onBack: () -> Unit, scope: (@Composable () -> Unit)? = null) {
    BackHandler(onBack = onBack)
    val done = list.filter { it.done }
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(stringResource(R.string.achievements))
                        Text(
                            stringResource(R.string.ach_summary, done.size, list.size, done.sumOf { it.points }, list.sumOf { it.points }),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = { IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
                actions = { scope?.invoke() },
            )
        },
    ) { pad ->
        // unlocked first, then the ones closest to being reached
        val sorted = list.sortedWith(compareByDescending<Achievement> { it.done }.thenByDescending { it.progress.toFloat() / it.goal })
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(sorted, key = { it.id }) { AchievementCard(it) }
        }
    }
}

@Composable
private fun AchievementCard(a: Achievement) {
    val t = a.texts(LocalContext.current.resources)
    val colors = if (a.done) CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.primaryContainer, contentColor = MaterialTheme.colorScheme.onPrimaryContainer)
    else CardDefaults.elevatedCardColors()
    ElevatedCard(Modifier.fillMaxWidth(), colors = colors) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.Top) {
            Icon(
                if (a.done) Icons.Filled.EmojiEvents else Icons.Filled.Lock,
                stringResource(if (a.done) R.string.unlocked else R.string.locked),
                Modifier.size(32.dp),
                tint = if (a.done) LocalContentColor.current else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Column(Modifier.padding(start = 16.dp).weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(t.caption, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    Text(pluralStringResource(R.plurals.points, a.points, a.points), style = MaterialTheme.typography.labelLarge, color = if (a.done) LocalContentColor.current else MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(t.details, style = MaterialTheme.typography.bodyMedium)
                if (a.done) {
                    Text(t.hint, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodySmall, fontStyle = FontStyle.Italic)
                } else if (a.goal > 1) {
                    Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        LinearProgressIndicator({ a.progress.toFloat() / a.goal }, Modifier.weight(1f))
                        Text("${a.progress}/${a.goal}", Modifier.padding(start = 8.dp), style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}
