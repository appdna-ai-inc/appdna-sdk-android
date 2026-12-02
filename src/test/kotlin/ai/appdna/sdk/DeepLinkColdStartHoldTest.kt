package ai.appdna.sdk

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * #2759: a deep link that reaches the SDK before the host has set its deep-link delegate.
 *
 * The cold-start case: the host calls `AppDNA.handlePushTap(intent)` in `onCreate`, the push's `deep_link` reaches
 * [DeepLinksModule.handleURL], and the host sets its delegate later (or a Flutter / RN listener attaches later).
 * RED before the fix: `listener?.onDeepLinkReceived` went to null, the link was lost, and `deep_link_handled` was
 * recorded anyway.
 */
@RunWith(RobolectricTestRunner::class)
class DeepLinkColdStartHoldTest {
    private class Spy : AppDNADeepLinkDelegate {
        val urls = mutableListOf<String>()
        var params: Map<String, String> = emptyMap()
        override fun onDeepLinkReceived(url: String, params: Map<String, String>) { urls += url; this.params = params }
    }

    @Test fun `a link that arrives before the delegate is delivered when the delegate is set`() {
        val module = DeepLinksModule()
        val events = mutableListOf<String>()
        module.track = { name, _ -> events += name }

        module.handleURL("myapp://settings?tab=account")
        assertEquals("held, not dropped", 1, module.pendingCount)
        assertTrue("not 'handled' while nobody received it", events.isEmpty())

        val spy = Spy()
        module.setDelegate(spy)
        assertEquals(listOf("myapp://settings?tab=account"), spy.urls)
        assertEquals("account", spy.params["tab"])
        assertEquals(listOf("deep_link_handled"), events)
        assertEquals(0, module.pendingCount)

        // Delivered once.
        val second = Spy()
        module.setDelegate(second)
        assertTrue(second.urls.isEmpty())
    }

    @Test fun `a stale held link is not delivered`() {
        val module = DeepLinksModule()
        module.track = { _, _ -> }
        var clock = 1_000_000L
        module.now = { clock }
        module.handleURL("myapp://old")
        clock += DeepLinksModule.PENDING_MAX_AGE_MS + 1
        module.handleURL("myapp://fresh")
        val spy = Spy()
        module.setDelegate(spy)
        assertEquals(listOf("myapp://fresh"), spy.urls)
    }

    @Test fun `with a delegate set nothing is held (control)`() {
        val module = DeepLinksModule()
        module.track = { _, _ -> }
        val spy = Spy()
        module.setDelegate(spy)
        module.handleURL("myapp://now")
        assertEquals(listOf("myapp://now"), spy.urls)
        assertEquals(0, module.pendingCount)
    }

    // ---- SPEC-561: the router (SDK-originated links) ----

    private class Rig(configured: Boolean) {
        val module = DeepLinksModule().also { it.track = { _, _ -> } }
        val opened = mutableListOf<String>()
        val scheduled = mutableListOf<() -> Unit>()
        var clock = 5_000_000L
        init {
            module.now = { clock }
            module.systemOpen = { opened += it }
            module.schedule = { _, work -> scheduled += work }
            if (configured) module.configuredAt = clock
        }
        fun fire() { val w = scheduled.toList(); scheduled.clear(); w.forEach { it() } }
    }

    @Test fun `a routed link reaches the delegate with its source and the OS is not asked`() {
        val r = Rig(configured = true)
        var props: Map<String, Any> = emptyMap()
        r.module.track = { _, p -> props = p }
        val spy = Spy()
        r.module.setDelegate(spy)
        r.module.route("myapp://settings?tab=account", "in_app_message")
        assertEquals(listOf("myapp://settings?tab=account"), spy.urls)
        assertEquals("in_app_message", spy.params["appdna_source"])
        assertEquals("account", spy.params["tab"])
        assertEquals("in_app_message", props["source"])
        assertTrue(r.opened.isEmpty())
    }

    /** Warm, no delegate: the OS at once. RED before SPEC-561 for push: the link went to a null listener. */
    @Test fun `with no delegate outside the cold-start window the OS opens it at once`() {
        val r = Rig(configured = false)
        r.module.route("myapp://settings", "push")
        assertEquals(listOf("myapp://settings"), r.opened)
        r.fire()
        assertEquals("once", listOf("myapp://settings"), r.opened)
    }

    @Test fun `a cold-start link goes to a delegate set during the grace`() {
        val r = Rig(configured = true)
        r.module.route("myapp://settings", "push")
        assertEquals(1, r.module.pendingCount)
        assertTrue(r.opened.isEmpty())
        val spy = Spy()
        r.module.setDelegate(spy)
        assertEquals(listOf("myapp://settings"), spy.urls)
        assertEquals("push", spy.params["appdna_source"])
        r.fire()
        assertTrue("delivered, so the grace has nothing left to open", r.opened.isEmpty())
    }

    @Test fun `a cold-start link falls back to the OS after the grace`() {
        val r = Rig(configured = true)
        r.module.route("myapp://settings", "push")
        assertTrue("held during the grace", r.opened.isEmpty())
        r.clock += DeepLinksModule.COLD_START_GRACE_MS
        r.fire()
        assertEquals(listOf("myapp://settings"), r.opened)
        assertEquals(0, r.module.pendingCount)
    }

    @Test fun `the host's own handleURL is never opened with the OS`() {
        val r = Rig(configured = true)
        r.module.handleURL("myapp://settings")
        r.fire()
        assertTrue(r.opened.isEmpty())
        assertEquals(1, r.module.pendingCount)
    }

    @Test fun `a script or intent link is refused even with a delegate`() {
        val r = Rig(configured = false)
        val spy = Spy()
        r.module.setDelegate(spy)
        r.module.route("javascript:alert(1)", "screen")
        r.module.route("intent://evil/#Intent;end", "screen")
        assertTrue(spy.urls.isEmpty())
        assertTrue(r.opened.isEmpty())
    }

    /** #2766 — RED before: the native module never asked the host's `shouldOpen`. */
    @Test fun `the host's shouldOpen veto suppresses a link and its event`() {
        val module = DeepLinksModule()
        val events = mutableListOf<String>()
        module.track = { name, _ -> events += name }
        var allow = false
        val urls = mutableListOf<String>()
        module.setDelegate(object : AppDNADeepLinkDelegate {
            override fun shouldOpen(url: String, params: Map<String, String>) = allow
            override fun onDeepLinkReceived(url: String, params: Map<String, String>) { urls += url }
        })
        module.handleURL("myapp://settings")
        module.route("myapp://offer", "push")
        assertTrue(urls.isEmpty())
        assertTrue(events.isEmpty())
        allow = true
        module.handleURL("myapp://settings")
        assertEquals(listOf("myapp://settings"), urls)
        assertEquals(listOf("deep_link_handled"), events)
    }
}
