package com.matrix.messenger.ui.chat

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.matrix.messenger.data.model.UrlPreview
import com.matrix.messenger.data.repository.MatrixRepository
import com.matrix.messenger.media.MatrixMedia
import org.koin.compose.koinInject

/**
 * OpenGraph card of the first link of a message. The fetch goes through the
 * repository, which respects the privacy setting and caches per url, so scrolling
 * does not request the same link again.
 */
@Composable
internal fun UrlPreviewCard(
    url: String,
    isMine: Boolean,
    modifier: Modifier = Modifier,
) {
    val repository: MatrixRepository = koinInject()
    var preview by remember(url) { mutableStateOf<UrlPreview?>(null) }
    LaunchedEffect(url) {
        preview = runCatching { repository.getUrlPreview(url) }.getOrNull()
    }
    val shown = preview ?: return

    val contentColor = if (isMine) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
    val secondaryColor = contentColor.copy(alpha = 0.7f)
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = if (isMine) {
            MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.10f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
        },
    ) {
        Column {
            shown.imageUrl?.let { image ->
                AsyncImage(
                    model = if (image.startsWith("mxc://")) MatrixMedia(image, null) else image,
                    contentDescription = null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 160.dp)
                        .clip(RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp)),
                    contentScale = ContentScale.Crop,
                )
            }
            Column(Modifier.padding(8.dp)) {
                shown.title?.let {
                    Text(
                        text = it,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = contentColor,
                    )
                }
                shown.description?.let {
                    Text(
                        text = it,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall,
                        color = contentColor,
                    )
                }
                Text(
                    text = shown.site,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.labelSmall,
                    color = secondaryColor,
                )
            }
        }
    }
}
