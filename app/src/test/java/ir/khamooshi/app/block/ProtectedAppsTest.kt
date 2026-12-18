package ir.khamooshi.app.block

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProtectedAppsTest {
    private val system = SystemApps(
        ownPackage = "ir.khamooshi.app",
        dialers = setOf("com.custom.dialer", "com.second.dialer"),
        sms = setOf("com.custom.sms"),
        launchers = setOf("com.custom.launcher", "com.miui.home"),
        keyboards = setOf("com.custom.keyboard"),
        clocks = setOf("com.custom.clock"),
        settings = setOf("com.custom.settings"),
        installers = setOf("com.custom.installer"),
    )
    private val protected = ProtectedApps.build(system)

    @Test fun `every runtime-resolved system app is protected, not only one package`() {
        listOf(
            "ir.khamooshi.app", "com.custom.dialer", "com.second.dialer", "com.custom.sms",
            "com.custom.launcher", "com.miui.home", "com.custom.keyboard", "com.custom.clock",
            "com.custom.settings", "com.custom.installer",
        ).forEach { assertTrue(it, it in protected) }
    }

    @Test fun `in-call screen, system UI and emergency are protected even when not resolved`() {
        val bare = ProtectedApps.build(SystemApps(ownPackage = "ir.khamooshi.app"))
        listOf(
            "com.android.systemui", "com.android.server.telecom", "com.android.incallui",
            "com.samsung.android.incallui", "com.android.phone", "com.android.emergency",
            "com.android.settings", "com.android.deskclock", "com.sec.android.app.clockpackage",
            "android", "com.google.android.packageinstaller",
        ).forEach { assertTrue(it, it in bare) }
    }

    @Test fun `ordinary apps are not protected`() {
        assertFalse("com.instagram.android" in protected)
        assertFalse("org.telegram.messenger" in protected)
    }

    @Test fun `protected app is never blocked even if selected`() {
        assertFalse(BlockRules.shouldBlock("com.custom.dialer", true, setOf("com.custom.dialer"), protected))
        assertFalse(BlockRules.shouldBlock("ir.khamooshi.app", true, setOf("ir.khamooshi.app"), protected))
    }

    @Test fun `selected app is blocked only during the lock`() {
        val selected = setOf("com.instagram.android")
        assertTrue(BlockRules.shouldBlock("com.instagram.android", true, selected, protected))
        assertFalse(BlockRules.shouldBlock("com.instagram.android", false, selected, protected))
        assertFalse(BlockRules.shouldBlock("com.other.app", true, selected, protected))
        assertFalse(BlockRules.shouldBlock(null, true, selected, protected))
    }
}
