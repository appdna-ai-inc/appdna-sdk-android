package ai.appdna.sdk.paywalls

import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.lang.reflect.Executable
import java.lang.reflect.Modifier

/**
 * #2770 — [PaywallSectionData] once outgrew the JVM's method-signature limit: 255 parameter slots, where `this` takes
 * one, a primitive `long` / `double` takes two, and a data class's synthetic default constructor and `copy$default`
 * add one `int` mask per 32 fields plus a trailing marker. The class then failed to LOAD (`ClassFormatError: Too many
 * arguments in method signature`), so every paywall decode threw before anything rendered.
 *
 * This counts the slots of every constructor and method the compiler actually emitted, and fails while there is
 * still headroom. When it fails, group the new fields into a nested look class (see [PaywallCtaLook] and its
 * siblings) decoded from the same flat config keys; do not raise [ceiling] towards the hard limit.
 */
class PaywallSectionDataSignatureTest {

    private val hardLimit = 255

    /** Headroom below [hardLimit]: about 20 more nullable fields fit before this fails. */
    private val ceiling = 230

    private fun slots(e: Executable): Int {
        val receiver = if (Modifier.isStatic(e.modifiers)) 0 else 1
        return receiver + e.parameterTypes.map { if (it == java.lang.Long.TYPE || it == java.lang.Double.TYPE) 2 else 1 }.sum()
    }

    private fun widest(cls: Class<*>): Pair<String, Int> =
        (cls.declaredConstructors.toList() + cls.declaredMethods.toList())
            .map { "${cls.simpleName}.${if (it is java.lang.reflect.Constructor<*>) "<init>" else it.name}" to slots(it) }
            .maxBy { it.second }

    private fun load(name: String): Class<*> = try {
        Class.forName(name)
    } catch (e: ClassFormatError) {
        fail("$name does not load: ${e.message}"); throw e
    }

    @Test
    fun `PaywallSectionData stays well under the JVM parameter-slot limit`() {
        val (where, n) = widest(load("ai.appdna.sdk.paywalls.PaywallSectionData"))
        assertTrue(
            "$where uses $n JVM parameter slots; the ceiling is $ceiling (hard limit $hardLimit). " +
                "Group fields into a nested look class instead of adding more to PaywallSectionData.",
            n <= ceiling,
        )
    }

    @Test
    fun `the field groups load and are small`() {
        listOf(
            "PaywallCtaLook", "PaywallPurchaseChrome", "PaywallPlanIndicatorLook", "PaywallSegmentedToggleLook",
            "PaywallHeaderBadgeLook", "PaywallImageLook", "PaywallTimelineLook",
        ).forEach { simple ->
            val (where, n) = widest(load("ai.appdna.sdk.paywalls.$simple"))
            assertTrue("$where uses $n slots", n <= ceiling)
        }
    }

    @Test
    fun `the counter sees a wide signature (negative control)`() {
        // A known shape: the synthetic default constructor carries every field, the masks and the marker, so it must
        // count more slots than PaywallSectionData has fields. If this fails the counter is blind, not the class small.
        val cls = load("ai.appdna.sdk.paywalls.PaywallSectionData")
        val fields = cls.declaredFields.count { !Modifier.isStatic(it.modifiers) }
        val (_, n) = widest(cls)
        assertTrue("widest signature $n should exceed field count $fields", n > fields)
    }
}
