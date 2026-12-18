package ir.khamooshi.app.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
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
import ir.khamooshi.app.ui.theme.DayPalette
import ir.khamooshi.app.ui.theme.KhamooshiTheme

enum class Screen { HOME, SCHEDULE, APPS, REPORT, ONBOARDING, FIX }

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()
    private var openRequest by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        openRequest = intent.getStringExtra(EXTRA_OPEN)
        setContent {
            KhamooshiTheme(night = false) {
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
    Box(Modifier.fillMaxSize().background(DayPalette.background)) {
        if (s == null) return@Box
        if (!s.onboardingDone && screen != Screen.APPS) {
            OnboardingScreen(vm, OnboardingPage.WELCOME, single = false) {
                vm.finishOnboarding()
                screen = Screen.APPS
            }
            return@Box
        }
        BackHandler(enabled = screen != Screen.HOME) { screen = Screen.HOME }
        when (screen) {
            Screen.HOME, Screen.ONBOARDING -> HomeScreen(
                vm,
                onOpenSchedule = { vm.clearNotice(); screen = Screen.SCHEDULE },
                onOpenApps = { vm.clearNotice(); screen = Screen.APPS },
                onOpenReport = { screen = Screen.REPORT },
                onFixPermission = { fixPage = it; screen = Screen.FIX },
            )
            Screen.SCHEDULE -> ScheduleScreen(vm) { screen = Screen.HOME }
            Screen.APPS -> AppsScreen(vm) { screen = Screen.HOME }
            Screen.REPORT -> ReportScreen(vm) { screen = Screen.HOME }
            Screen.FIX -> OnboardingScreen(vm, fixPage, single = true) { screen = Screen.HOME }
        }
    }
}
