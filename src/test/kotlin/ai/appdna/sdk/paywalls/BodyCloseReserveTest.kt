package ai.appdna.sdk.paywalls

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The body's room under the close control counts the status bar ONCE. Full screen the body column already starts below
 * the status bar, so the reserve must not add it again: on a device (status bar 49 dp) a spacer-first paywall drew every
 * section one status bar lower than the console (the walk measured its title 226.7 dp down, against 109 below the bar
 * on the console). THE CONTROL: a body that starts at the top of the window still reserves the status bar.
 */
class BodyCloseReserveTest {
    private val close20 = PaywallDismiss(style = "x_button", size = 20f)

    @Test fun fullScreenTheStatusBarIsNotCountedAgain() =
        // control bottom 16 + 20 + max(48, 40) / 2 = 60, + 8 - the 20 page padding = 48: the console's 44 plus Android's touch box
        assertEquals(48.0, PaywallHeaderInset.bodyCloseReserve(49.0, bodyBelowStatusBar = true, dismiss = close20, layoutPadding = 20.0), 0.01)

    @Test fun controlABodyFromTheWindowTopStillReservesTheStatusBar() =
        assertEquals(97.0, PaywallHeaderInset.bodyCloseReserve(49.0, bodyBelowStatusBar = false, dismiss = close20, layoutPadding = 20.0), 0.01)
}
