package ir.khamooshi.app.detect

/** The last app seen in front, so an app can be covered again when its emergency unlock ends. */
object ForegroundTracker {
    @Volatile var lastPackage: String? = null
        private set

    private val IGNORED = setOf("com.android.systemui", "android")

    fun update(packageName: String, ownPackage: String) {
        if (packageName in IGNORED || packageName == ownPackage) return
        lastPackage = packageName
    }
}
