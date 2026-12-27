package com.matrix.messenger.ui.update

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.matrix.messenger.i18n.rememberAppStrings
import org.koin.compose.viewmodel.koinViewModel

/**
 * The updates of the app: the version that is running, the search of a newer
 * release on GitHub and its download.
 */
@Composable
fun UpdateSection(viewModel: UpdateViewModel = koinViewModel()) {
    val uiState by viewModel.uiState.collectAsState()
    val strings = rememberAppStrings()

    // The check runs once, when the section opens.
    LaunchedEffect(Unit) {
        viewModel.check()
    }

    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text(
                text = strings.appVersionLabel,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = uiState.currentVersion,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        when {
            uiState.isChecking -> {
                Text(
                    text = strings.checkingForUpdates,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            uiState.error != null -> {
                Text(
                    text = uiState.error!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(onClick = viewModel::check) { Text(strings.checkForUpdates) }
            }
            uiState.release != null -> {
                val release = uiState.release!!
                Text(
                    text = strings.updateAvailable,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = strings.updateVersion + ": " + release.version,
                    style = MaterialTheme.typography.bodyMedium
                )
                if (release.assets.isNotEmpty()) {
                    val size = release.assets.maxOf { it.size }
                    if (size > 0) {
                        Text(
                            text = strings.updateSize + ": " + formatSize(size),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (release.notes.isNotBlank()) {
                    Text(
                        text = release.notes.take(400),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 8,
                        overflow = TextOverflow.Ellipsis
                )
                }
                Spacer(modifier = Modifier.height(8.dp))
                when {
                    uiState.isDownloading -> {
                        LinearProgressIndicator(
                            progress = { uiState.progress },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = strings.downloadingUpdate,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    uiState.downloadedPath != null -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = viewModel::install) { Text(strings.installUpdate) }
                            OutlinedButton(onClick = viewModel::openReleasePage) {
                                Text(strings.openReleasePage)
                            }
                        }
                    }
                    viewModel.canInstallDirectly() -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = viewModel::download) { Text(strings.downloadUpdate) }
                            OutlinedButton(onClick = viewModel::openReleasePage) {
                                Text(strings.openReleasePage)
                            }
                        }
                    }
                    else -> {
                        Button(onClick = viewModel::openReleasePage) { Text(strings.openReleasePage) }
                    }
                }
            }
            uiState.isUpToDate -> {
                Text(
                    text = strings.upToDate,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(onClick = viewModel::check) { Text(strings.checkForUpdates) }
            }
            else -> {
                OutlinedButton(onClick = viewModel::check) { Text(strings.checkForUpdates) }
            }
        }
    }
}

/** The size of a file as it is shown to the user. */
private fun formatSize(bytes: Long): String {
    val megabytes = bytes / (1024L * 1024L)
    return if (megabytes > 0) "$megabytes MB" else "${(bytes / 1024L)} KB"
}
