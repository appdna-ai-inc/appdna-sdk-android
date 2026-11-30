package ai.appdna.sdk

import ai.appdna.sdk.core.BlurBackdrop
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * #2463 — a Blur backdrop keeps the authored opacity when the window really blurs (Android 12+, cross-window blur on),
 * as iOS does over its material; where the platform cannot blur it falls back to the stronger dim it always drew.
 * The control: a plain dim is the authored opacity either way.
 */
class BlurBackdropTest {
    @Test fun `a blurred window keeps the authored opacity`() = assertEquals(0.4f, BlurBackdrop.alpha(true, 0.4, windowBlurred = true), 1e-6f)
    @Test fun `no platform blur falls back to the stronger dim`() = assertEquals(0.65f, BlurBackdrop.alpha(true, 0.4, windowBlurred = false), 1e-6f)
    @Test fun `the fallback never exceeds opaque`() = assertEquals(1f, BlurBackdrop.alpha(true, 0.9, windowBlurred = false), 1e-6f)
    @Test fun `control - a plain dim is unchanged`() = assertEquals(0.4f, BlurBackdrop.alpha(false, 0.4, windowBlurred = false), 1e-6f)
    @Test fun `the radius scales with density`() = assertEquals(60, BlurBackdrop.radiusPx(3f))
}
