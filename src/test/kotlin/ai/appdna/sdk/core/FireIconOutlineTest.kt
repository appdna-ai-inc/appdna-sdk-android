package ai.appdna.sdk.core

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.LocalFireDepartment
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The paywall vocabulary's `fire` is an OUTLINE flame on every surface (the console draws lucide `Flame`, iOS the
 * `flame` symbol): Android resolves it to the outlined fire icon whether or not the slot asks for outlines, instead of
 * falling back to the colour emoji. Pinned by the shared fixture `icon_name_resolution` (`lucide:fire|drawn`).
 */
class FireIconOutlineTest {
    @Test fun `lucide fire resolves to the outlined flame, filled slot or outline slot`() {
        val ref = IconReference(library = "lucide", name = "fire")
        assertEquals(Icons.Outlined.LocalFireDepartment, iconVector(ref))
        assertEquals(Icons.Outlined.LocalFireDepartment, iconVector(ref, outline = true))
    }
}
