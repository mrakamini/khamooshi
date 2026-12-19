package ir.khamooshi.app.ui

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.LifecycleResumeEffect
import ir.khamooshi.app.ui.theme.LocalPalette
import ir.khamooshi.app.khamooshi
import ir.khamooshi.app.ui.theme.KhamooshiTheme

enum class Screen { HOME, SCHEDULE, APPS, REPORT, ONBOARDING, FIX, SETTINGS, ABOUT, GUIDE }

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()
    private var openRequest by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        openRequest = intent.getStringExtra(EXTRA_OPEN)
        setContent {
            // While the lock is on, the whole app turns dark so it does not wake the eyes up.
            val lock by vm.lock.collectAsState()
            val night = lock != null
            LaunchedEffect(night) {
                val bars = if (night) SystemBarStyle.dark(Color.TRANSPARENT)
                else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
                if (night) khamooshi.lockController.autoStartSound()
            }
            KhamooshiTheme(night = night) {
                App(vm, openRequest) { openRequest = null }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openRequest = intent.getStringExtra(EXTRA_OPEN)
    }

    companion object {
        const val OPEN_MORNING = "morning"
        private const val EXTRA_OPEN = "open"

        fun intent(context: Context, open: String?) = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .apply { if (open != null) putExtra(EXTRA_OPEN, open) }
    }
}

@Composable
private fun App(vm: MainViewModel, openRequest: String?, onOpenHandled: () -> Unit) {
    val settings by vm.settings.collectAsState()
    var screen by rememberSaveable { mutableStateOf(Screen.HOME) }
    var fixPage by rememberSaveable { mutableStateOf(OnboardingPage.ACCESSIBILITY) }
    var fromSettings by rememberSaveable { mutableStateOf(false) }

    LifecycleResumeEffect(Unit) {
        vm.onResume()
        onPauseOrDispose { }
    }
    LaunchedEffect(openRequest) {
        if (openRequest == MainActivity.OPEN_MORNING) {
            screen = Screen.REPORT
            onOpenHandled()
        }
    }

    val s = settings
    Box(Modifier.fillMaxSize().background(LocalPalette.current.background)) {
        if (s == null) return@Box
        if (!s.onboardingDone && screen != Screen.APPS) {
            OnboardingScreen(vm, OnboardingPage.WELCOME, single = false) {
                vm.finishOnboarding()
                screen = Screen.APPS
            }
            return@Box
        }
        // Pages opened from settings go back to settings.
        val parent = when (screen) {
            Screen.ABOUT, Screen.GUIDE -> Screen.SETTINGS
            Screen.FIX, Screen.SCHEDULE, Screen.APPS -> if (fromSettings) Screen.SETTINGS else Screen.HOME
            else -> Screen.HOME
        }
        fun back() {
            if (parent == Screen.HOME) fromSettings = false
            screen = parent
        }
        fun open(target: Screen, viaSettings: Boolean) {
            vm.clearNotice()
            fromSettings = viaSettings
            screen = target
        }
        BackHandler(enabled = screen != Screen.HOME) { back() }
        when (screen) {
            Screen.HOME, Screen.ONBOARDING -> HomeScreen(
                vm,
                onOpenSchedule = { open(Screen.SCHEDULE, false) },
                onOpenApps = { open(Screen.APPS, false) },
                onOpenReport = { open(Screen.REPORT, false) },
                onOpenSettings = { open(Screen.SETTINGS, false) },
                onFixPermission = { fixPage = it; open(Screen.FIX, false) },
            )
            Screen.SCHEDULE -> ScheduleScreen(vm) { back() }
            Screen.APPS -> AppsScreen(vm) { back() }
            Screen.REPORT -> ReportScreen(vm) { back() }
            Screen.FIX -> OnboardingScreen(vm, fixPage, single = true) { back() }
            Screen.SETTINGS -> SettingsScreen(
                vm,
                onBack = { back() },
                onOpenSchedule = { open(Screen.SCHEDULE, true) },
                onOpenApps = { open(Screen.APPS, true) },
                onFixPermission = { fixPage = it; open(Screen.FIX, true) },
                onOpenGuide = { open(Screen.GUIDE, true) },
                onOpenAbout = { open(Screen.ABOUT, true) },
            )
            Screen.ABOUT -> AboutScreen { back() }
            Screen.GUIDE -> OnboardingScreen(vm, OnboardingPage.WELCOME, single = false, replay = true) { back() }
        }
    }
}
