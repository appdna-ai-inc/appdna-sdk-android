package ai.appdna.sdk.onboarding

import org.junit.Assert.assertEquals
import org.junit.Test

/** #3147: the row's per-child width decision (the shared fixture `row_child_width` runs the same cases on iOS). */
class RowChildWidthTest {
    @Test fun `a px icon in a padded row is fixed at its width, no inset`() = assertEquals("fixed:48", RowChildWidth.resolve("icon", "48px", false, 16.0))
    @Test fun `a px icon in an unpadded row gets the 12 dp inset`() = assertEquals("fixed:48@inset:12", RowChildWidth.resolve("icon", "48px", false, null))
    @Test fun `start inset - padded row 0, unpadded 12`() { assertEquals(0f, RowChildWidth.startInset(16.0)); assertEquals(12f, RowChildWidth.startInset(0.0)) }
    @Test fun `a px image keeps wrapping its legible size`() = assertEquals("wrap", RowChildWidth.resolve("image", "15px", false))
    @Test fun `a percent text is a fraction`() = assertEquals("fraction:0.78", RowChildWidth.resolve("text", "78%", false))
    @Test fun `a text with no width yields`() = assertEquals("yield", RowChildWidth.resolve("rich_text", null, false))
    @Test fun `row_child_fill shares by weight`() = assertEquals("fill", RowChildWidth.resolve("button", null, true))
}
