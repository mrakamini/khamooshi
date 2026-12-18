package ir.khamooshi.app.block

/** Packages the system reports at runtime. Every set may hold several apps (for example two dialers). */
data class SystemApps(
    val ownPackage: String,
    val dialers: Set<String> = emptySet(),
    val sms: Set<String> = emptySet(),
    val launchers: Set<String> = emptySet(),
    val keyboards: Set<String> = emptySet(),
    val clocks: Set<String> = emptySet(),
    val settings: Set<String> = emptySet(),
    val installers: Set<String> = emptySet(),
)

/**
 * Apps that are never blocked (hard rule 1). The runtime lists come first; [KNOWN] is only a safety
 * net for system parts that cannot be resolved by intent, such as the in-call screen.
 */
object ProtectedApps {

    val KNOWN: Set<String> = setOf(
        // Core system, system UI, chooser
        "android", "com.android.systemui", "com.android.intentresolver",
        // Calls, in-call screen, emergency
        "com.android.phone", "com.android.server.telecom", "com.android.incallui",
        "com.android.dialer", "com.google.android.dialer", "com.samsung.android.dialer",
        "com.samsung.android.incallui", "com.android.emergency", "com.google.android.apps.safetyhub",
        "com.android.stk",
        // Contacts (calls are often started from here)
        "com.android.contacts", "com.google.android.contacts", "com.samsung.android.app.contacts",
        // SMS
        "com.android.mms", "com.google.android.apps.messaging", "com.samsung.android.messaging",
        // Clock and alarm
        "com.android.deskclock", "com.google.android.deskclock", "com.sec.android.app.clockpackage",
        // Settings, permissions, uninstalling
        "com.android.settings", "com.android.permissioncontroller", "com.google.android.permissioncontroller",
        "com.android.packageinstaller", "com.google.android.packageinstaller", "com.miui.securitycenter",
    )

    fun build(system: SystemApps): Set<String> =
        KNOWN + system.ownPackage + system.dialers + system.sms + system.launchers +
            system.keyboards + system.clocks + system.settings + system.installers
}

/** The single blocking rule. Any doubt means "do not block". */
object BlockRules {
    fun shouldBlock(
        packageName: String?,
        lockActive: Boolean,
        selectedApps: Set<String>,
        protectedApps: Set<String>,
    ): Boolean {
        if (!lockActive || packageName.isNullOrBlank()) return false
        if (packageName in protectedApps) return false
        return packageName in selectedApps
    }
}
