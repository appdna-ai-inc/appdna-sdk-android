package ai.appdna.sdk.integrations

import android.app.Notification
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * The image of a push the SDK draws (foreground, or data-only): fetched, drawn as the expanded big picture AND
 * as the collapsed thumbnail.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RichPushImageTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()

    private fun imageFile(): File {
        val bmp = Bitmap.createBitmap(64, 32, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.MAGENTA) }
        val f = File.createTempFile("push", ".png")
        f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return f
    }

    private fun build(extra: Map<String, String>): Notification = AppDNANotificationPoster.build(
        ctx,
        mapOf("appdna" to "1", "push_id" to "p", "delivery_id" to "d-img", "title" to "T", "body" to "B") + extra,
        null,
        null,
    )

    @Test
    fun `an image push is drawn as a big picture with the image as its thumbnail`() {
        val n = build(mapOf("image_url" to imageFile().toURI().toString(), "media_type" to "image"))
        assertEquals("android.app.Notification\$BigPictureStyle", n.extras.getString(Notification.EXTRA_TEMPLATE))
        assertNotNull("the expanded picture", n.extras.get(Notification.EXTRA_PICTURE))
        assertNotNull("the collapsed thumbnail", n.getLargeIcon())
    }

    @Test
    fun `an image that cannot be fetched still posts the text`() {
        val n = build(mapOf("image_url" to File("/nonexistent/push.png").toURI().toString()))
        assertEquals("T", n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString())
        assertNull(n.extras.get(Notification.EXTRA_PICTURE))
    }
}
