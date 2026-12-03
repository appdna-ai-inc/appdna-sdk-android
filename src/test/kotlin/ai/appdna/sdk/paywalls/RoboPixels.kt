package ai.appdna.sdk.paywalls

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.test.SemanticsNodeInteraction
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import java.io.File

/**
 * #2846 — a node's pixels, captured through Roborazzi and read back from the PNG it writes.
 *
 * `captureToImage()` waits for a window redraw (`forceRedraw`) that never arrives in this Robolectric NATIVE-graphics
 * setup once a `PaywallScreen` is on screen, so it fails with `ComposeTimeoutException` after 2000 ms. Roborazzi draws
 * the view itself and does not wait on the window, which is why the render tests that already used it
 * (`PaywallPurchaseElementsRenderTest.capturedBitmap`) passed in the same setup. These are the same pixels by a
 * different route; the tests that use this keep their own CONTROL cases, so a blind capture still fails them.
 */
internal fun SemanticsNodeInteraction.roboBitmap(dir: String): Bitmap {
    val path = "build/tmp/$dir/_pixels-${System.nanoTime()}.png"
    File(path).parentFile?.mkdirs()
    captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
    return BitmapFactory.decodeFile(path) ?: error("no capture at $path")
}

/** Pixels of [bmp] whose channels satisfy [match] (0-255 each). */
internal fun Bitmap.countPixels(match: (r: Int, g: Int, b: Int) -> Boolean): Int {
    var n = 0
    for (y in 0 until height) for (x in 0 until width) {
        val px = getPixel(x, y)
        if (match((px shr 16) and 0xFF, (px shr 8) and 0xFF, px and 0xFF)) n++
    }
    return n
}
