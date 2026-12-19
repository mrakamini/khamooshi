package ir.khamooshi.app.unlock

import android.app.Application
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewModelScope
import ir.khamooshi.app.khamooshi
import ir.khamooshi.app.report.NightStats
import ir.khamooshi.app.report.NightSummary
import ir.khamooshi.app.ui.Fa
import ir.khamooshi.app.ui.NeuButton
import ir.khamooshi.app.ui.NeuTextField
import ir.khamooshi.app.ui.PrimaryButton
import ir.khamooshi.app.ui.ScreenTitle
import ir.khamooshi.app.ui.Secondary
import ir.khamooshi.app.ui.StepHeader
import ir.khamooshi.app.ui.theme.KhamooshiTheme
import ir.khamooshi.app.ui.theme.LocalPalette
import ir.khamooshi.app.ui.theme.PrimaryEnd
import ir.khamooshi.app.ui.theme.PrimaryStart
import ir.khamooshi.app.ui.theme.pressed
import ir.khamooshi.app.ui.theme.raised
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime

data class EmergencyState(
    val step: Int = 1,
    val appName: String = "",
    val reason: String = "",
    val reasonError: String? = null,
    val waitTotalMs: Long = 5 * 60_000L,
    val remainingMs: Long = 5 * 60_000L,
    val sentence: String = "",
    val typed: String = "",
    val streak: Int = 0,
    val nextWaitMinutes: Int = 10,
    val loading: Boolean = true,
)

class EmergencyViewModel(app: Application) : AndroidViewModel(app) {
    private val controller = app.khamooshi.lockController
    private val history = app.khamooshi.history
    private val _state = MutableStateFlow(EmergencyState())
    val state = _state.asStateFlow()

    var packageName: String = ""
        private set
    private var visible = false
    private var lastTick = 0L

    fun start(pkg: String) {
        if (packageName == pkg) return
        packageName = pkg
        viewModelScope.launch {
            val count = controller.unlocksTonight()
            val base = controller.awaitLoaded().effective.waitMinutes
            val wait = UnlockRules.waitMinutes(count, base) * 60_000L
            val nights = history.nightsSince(LocalDate.now().minusDays(60).toEpochDay()).first().map {
                NightSummary(LocalDate.ofEpochDay(it.night), it.startWall, it.plannedEndWall, it.endWall, it.stops, it.unlocks)
            }
            _state.update {
                it.copy(
                    appName = controller.appLabel(pkg),
                    waitTotalMs = wait,
                    remainingMs = wait,
                    streak = NightStats.streak(nights),
                    nextWaitMinutes = UnlockRules.waitMinutes(count + 1, base),
                    loading = false,
                )
            }
        }
        viewModelScope.launch {
            while (true) {
                tick()
                delay(250)
            }
        }
    }

    fun onReasonChange(text: String) = _state.update { it.copy(reason = text, reasonError = null) }

    fun submitReason() {
        viewModelScope.launch {
            val s = _state.value
            when (val check = UnlockRules.checkReason(s.reason, controller.previousReasons())) {
                UnlockRules.ReasonCheck.Ok -> _state.update { it.copy(step = 2, remainingMs = it.waitTotalMs) }
                is UnlockRules.ReasonCheck.TooShort -> _state.update {
                    it.copy(reasonError = "هنوز کوتاهه. حداقل ${Fa.digits(UnlockRules.MIN_REASON_LENGTH)} حرف لازمه.")
                }
                UnlockRules.ReasonCheck.Repetitive -> _state.update {
                    it.copy(reasonError = "این‌جوری قبول نیست. با جمله‌ی واقعی بنویس چی شده.")
                }
                UnlockRules.ReasonCheck.SameAsBefore -> _state.update {
                    it.copy(reasonError = "این رو قبلاً هم نوشتی. دلیل امشب رو بنویس.")
                }
            }
        }
    }

    fun back(): Boolean {
        val step = _state.value.step
        if (step == 1) return false
        _state.update { it.copy(step = step - 1, remainingMs = it.waitTotalMs, typed = "") }
        return true
    }

    fun onVisible() {
        visible = true
        lastTick = SystemClock.elapsedRealtime()
    }

    /** Leaving the page or turning the screen off restarts the wait. A call only pauses it. */
    fun onHidden() {
        visible = false
        if (!callActive()) _state.update { if (it.step == 2) it.copy(remainingMs = it.waitTotalMs) else it }
    }

    private fun tick() {
        val now = SystemClock.elapsedRealtime()
        val delta = now - lastTick
        lastTick = now
        val s = _state.value
        if (s.step != 2 || !visible || callActive() || s.loading) return
        val left = (s.remainingMs - delta).coerceAtLeast(0)
        if (left == 0L) {
            val t = LocalTime.now()
            _state.update {
                it.copy(
                    step = 3,
                    remainingMs = 0,
                    sentence = UnlockRules.sentence(Fa.clock(t.hour, t.minute), Fa.partOfDay(t.hour), it.appName),
                    typed = "",
                )
            }
        } else {
            _state.update { it.copy(remainingMs = left) }
        }
    }

    fun onTyped(text: String) = _state.update { it.copy(typed = text) }

    suspend fun unlock(): Boolean {
        val s = _state.value
        if (!UnlockRules.typedMatches(s.typed, s.sentence)) return false
        controller.grantUnlock(packageName, s.appName, s.reason)
        return true
    }

    private fun callActive(): Boolean = runCatching {
        val mode = getApplication<Application>().getSystemService(AudioManager::class.java).mode
        mode == AudioManager.MODE_RINGTONE || mode == AudioManager.MODE_IN_CALL ||
            mode == AudioManager.MODE_IN_COMMUNICATION
    }.getOrDefault(false)
}

/** Three deliberate steps before one app opens for 10 minutes. Every step offers "بی‌خیال". */
class EmergencyActivity : ComponentActivity() {
    private val vm: EmergencyViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val pkg = intent.getStringExtra(EXTRA_PACKAGE)
        if (pkg.isNullOrBlank()) {
            finish()
            return
        }
        vm.start(pkg)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (!vm.back()) finish()
            }
        })
        setContent {
            KhamooshiTheme(night = true) {
                EmergencyScreen(
                    vm = vm,
                    onBack = { if (!vm.back()) finish() },
                    onGiveUp = { goHome() },
                    onUnlock = {
                        lifecycleScopeLaunch {
                            if (vm.unlock()) openAppAndClose(pkg)
                        }
                    },
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        vm.onVisible()
    }

    override fun onStop() {
        vm.onHidden()
        super.onStop()
    }

    private fun lifecycleScopeLaunch(block: suspend () -> Unit) {
        lifecycleScope.launch { block() }
    }

    private fun openAppAndClose(pkg: String) {
        packageManager.getLaunchIntentForPackage(pkg)?.let {
            runCatching { startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
        finishAffinity()
    }

    private fun goHome() {
        runCatching {
            startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        finishAffinity()
    }

    companion object {
        private const val EXTRA_PACKAGE = "package"

        fun intent(context: Context, pkg: String) =
            Intent(context, EmergencyActivity::class.java).putExtra(EXTRA_PACKAGE, pkg)
    }
}

@Composable
private fun EmergencyScreen(vm: EmergencyViewModel, onBack: () -> Unit, onGiveUp: () -> Unit, onUnlock: () -> Unit) {
    val s by vm.state.collectAsState()
    val p = LocalPalette.current
    Column(
        Modifier
            .fillMaxSize()
            .background(p.background)
            .safeDrawingPadding()
            .padding(horizontal = 22.dp),
    ) {
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(top = 24.dp, bottom = 16.dp),
        ) {
            StepHeader(s.step, 3, onBack)
            Spacer(Modifier.height(32.dp))
            when (s.step) {
                1 -> ReasonStep(s, vm)
                2 -> WaitStep(s)
                else -> TypeStep(s, vm)
            }
        }
        val nextLabel = when (s.step) {
            1 -> "مرحله بعد: ${Fa.digits((s.waitTotalMs / 60_000).toInt())} دقیقه صبر"
            2 -> "مرحله بعد: نوشتن جمله"
            else -> "${Fa.digits(UnlockRules.UNLOCK_MINUTES.toInt())} دقیقه باز کن"
        }
        val nextEnabled = when (s.step) {
            1 -> !s.loading && UnlockRules.visibleLength(s.reason) >= UnlockRules.MIN_REASON_LENGTH
            2 -> false
            else -> UnlockRules.typedMatches(s.typed, s.sentence)
        }
        NeuButton(
            nextLabel,
            modifier = Modifier.fillMaxWidth(),
            enabled = nextEnabled,
            onClick = { if (s.step == 1) vm.submitReason() else if (s.step == 3) onUnlock() },
        )
        Spacer(Modifier.height(16.dp))
        PrimaryButton("بی‌خیال، می‌خوابم", onClick = onGiveUp)
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun ReasonStep(s: EmergencyState, vm: EmergencyViewModel) {
    ScreenTitle("چه کاری تا صبح صبر نمی‌کنه؟")
    Spacer(Modifier.height(10.dp))
    Secondary("کامل بنویس. فردا صبح همین متن رو بهت نشون می‌دیم.")
    Spacer(Modifier.height(24.dp))
    NeuTextField(
        value = s.reason,
        onValueChange = vm::onReasonChange,
        placeholder = "مثلاً: مشتری آدرس ارسال رو دایرکت داده و پیک منتظره",
    )
    Spacer(Modifier.height(14.dp))
    val length = UnlockRules.visibleLength(s.reason)
    Secondary(
        "حداقل ${Fa.digits(UnlockRules.MIN_REASON_LENGTH)} حرف لازمه. تا الان ${Fa.digits(length)} حرف نوشتی.",
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
    s.reasonError?.let {
        Spacer(Modifier.height(8.dp))
        Text(it, style = MaterialTheme.typography.bodyMedium, color = LocalPalette.current.accent,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive })
    }
}

@Composable
private fun WaitStep(s: EmergencyState) {
    val p = LocalPalette.current
    val seconds = (s.remainingMs + 999) / 1000
    val label = Fa.digits("%d:%02d".format(seconds / 60, seconds % 60))
    val progress = if (s.waitTotalMs > 0) s.remainingMs.toFloat() / s.waitTotalMs else 0f
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .size(250.dp)
                .raised(p, 125.dp)
                .semantics { contentDescription = "$label مونده" },
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.size(214.dp).pressed(p, 107.dp))
            Canvas(Modifier.size(214.dp)) {
                val stroke = 14.dp.toPx()
                drawArc(
                    brush = Brush.linearGradient(listOf(PrimaryStart, PrimaryEnd)),
                    startAngle = -90f,
                    sweepAngle = 360f * progress,
                    useCenter = false,
                    topLeft = Offset(stroke / 2, stroke / 2),
                    size = Size(size.width - stroke, size.height - stroke),
                    style = Stroke(stroke, cap = StrokeCap.Round),
                )
            }
            Text(label, style = MaterialTheme.typography.displaySmall.copy(fontSize = MaterialTheme.typography.displaySmall.fontSize * 1.6f), color = p.text)
        }
    }
    Spacer(Modifier.height(36.dp))
    Text("گوشی رو بذار زمین", style = MaterialTheme.typography.titleLarge, color = p.text,
        textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    Spacer(Modifier.height(10.dp))
    Secondary(
        "اگه از این صفحه بری بیرون یا صفحه خاموش بشه، ${Fa.digits((s.waitTotalMs / 60_000).toInt())} دقیقه از اول شروع می‌شه. اگه کسی زنگ بزنه، فقط مکث می‌کنه.",
        modifier = Modifier.fillMaxWidth(),
        align = TextAlign.Center,
    )
}

@Composable
private fun TypeStep(s: EmergencyState, vm: EmergencyViewModel) {
    val p = LocalPalette.current
    ScreenTitle("این جمله رو خودت تایپ کن")
    Spacer(Modifier.height(20.dp))
    Text(
        s.sentence,
        style = MaterialTheme.typography.titleMedium.copy(lineHeight = MaterialTheme.typography.titleLarge.lineHeight),
        color = p.text,
        modifier = Modifier.fillMaxWidth().raised(p, 24.dp).padding(22.dp),
    )
    Spacer(Modifier.height(18.dp))
    NeuTextField(
        value = s.typed,
        onValueChange = vm::onTyped,
        placeholder = "کپی و پیست کار نمی‌کنه، بنویس",
        noPaste = true,
        minHeight = 120.dp,
    )
    Spacer(Modifier.height(24.dp))
    Text("هزینه باز کردن", style = MaterialTheme.typography.titleMedium, color = p.text)
    Spacer(Modifier.height(6.dp))
    val streak = if (s.streak > 0) " زنجیره ${Fa.digits(s.streak)} شبه‌ات از اول شروع می‌شه و" else ""
    Secondary(
        "فقط ${s.appName} و فقط ${Fa.digits(UnlockRules.UNLOCK_MINUTES.toInt())} دقیقه باز می‌شه.$streak" +
            " دفعه بعد صبرش ${Fa.digits(s.nextWaitMinutes)} دقیقه‌ست.",
    )
}
