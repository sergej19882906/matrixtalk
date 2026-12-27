package com.matrix.messenger.media

import coil3.ImageLoader
import coil3.PlatformContext
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class CoilImageLoadingTest {
    @Test
    fun matrixMediaPngDecodesOnDesktop() = runTest {
        val png = ByteArrayOutputStream().also { output ->
            ImageIO.write(BufferedImage(2, 3, BufferedImage.TYPE_INT_ARGB), "png", output)
        }.toByteArray()
        MediaBytesProvider.mxcResolver = { png }
        val loader = ImageLoader.Builder(PlatformContext.INSTANCE)
            .components { add(MatrixMediaFetcher.Factory()) }
            .build()
        try {
            val result = loader.execute(
                ImageRequest.Builder(PlatformContext.INSTANCE)
                    .data(MatrixMedia("mxc://example.org/image", encryptedFile = null))
                    .build(),
            )

            val success = assertIs<SuccessResult>(result)
            assertEquals(2, success.image.width)
            assertEquals(3, success.image.height)
        } finally {
            loader.shutdown()
            MediaBytesProvider.mxcResolver = null
        }
    }
}
