package com.matrix.messenger.ui.widgets

import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.matrix.messenger.data.repository.MatrixRepository
import com.matrix.messenger.data.widget.RoomWidget
import com.matrix.messenger.data.widget.WidgetTheme
import com.matrix.messenger.data.widget.widgetUrl
import com.matrix.messenger.i18n.Localization
import com.matrix.messenger.i18n.rememberAppStrings
import kotlinx.coroutines.CancellationException
import org.koin.compose.koinInject

/**
 * Room widgets from `m.widgets`: pick one and open it. Android embeds it in a
 * WebView; Desktop hands the URL to the system browser (see [EmbeddedWidget]).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WidgetScreen(
    roomId: String,
    onNavigateBack: () -> Unit,
    repository: MatrixRepository = koinInject(),
) {
    val strings = rememberAppStrings()
    var widgets by remember(roomId) { mutableStateOf<List<RoomWidget>?>(null) }
    var failed by remember(roomId) { mutableStateOf(false) }
    var reloadKey by remember(roomId) { mutableStateOf(0) }
    var selectedWidget by remember(roomId) { mutableStateOf<RoomWidget?>(null) }

    LaunchedEffect(roomId, reloadKey) {
        widgets = null
        failed = false
        try {
            widgets = repository.getRoomWidgets(roomId)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            failed = true
            widgets = emptyList()
        }
    }

    val widget = selectedWidget
    if (widget != null) {
        val language by Localization.language.collectAsState()
        val dark = isSystemInDarkTheme()
        var widgetUrlState by remember(widget.id, roomId) { mutableStateOf<String?>(null) }
        LaunchedEffect(widget.id, roomId, language, dark) {
            val homeServer = runCatching { repository.activeHomeServer() }.getOrNull()
                ?.trimEnd('/')
                ?.takeIf { it.isNotBlank() }
                ?: "https://matrix.to"
            val userId = runCatching { repository.currentUserId() }.getOrNull().orEmpty()
            val deviceId = runCatching { repository.currentDeviceId() }.getOrNull()
            widgetUrlState = widgetUrl(
                widget = widget,
                parentUrl = homeServer,
                roomId = roomId,
                userId = userId,
                deviceId = deviceId,
                baseUrl = homeServer,
                theme = if (dark) WidgetTheme.DARK else WidgetTheme.LIGHT,
                language = language.code,
            )
        }
        val url = widgetUrlState
        if (url == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        } else {
            EmbeddedWidget(
                url = url,
                title = widget.name,
                onBack = { selectedWidget = null },
            )
        }
        return
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(strings.widgets) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.back)
                    }
                },
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            val loaded = widgets
            when {
                loaded == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                failed -> Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(strings.widgetsLoadFailed, style = MaterialTheme.typography.bodyLarge)
                    TextButton(onClick = { reloadKey += 1 }) { Text(strings.retry) }
                }
                loaded.isEmpty() -> Box(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = strings.noWidgets,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                else -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(loaded, key = { it.id }) { item ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { selectedWidget = item }
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Extension,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = item.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        text = item.type,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = strings.open,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Renders one room widget at [url]. Android embeds it in a WebView; Desktop opens
 * the system browser (Compose Desktop has no bundled embedded browser).
 */
@Composable
expect fun EmbeddedWidget(
    url: String,
    title: String,
    onBack: () -> Unit,
)
