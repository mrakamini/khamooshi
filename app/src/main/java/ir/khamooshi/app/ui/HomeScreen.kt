package ir.khamooshi.app.ui

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ir.khamooshi.app.report.NightStats
import ir.khamooshi.app.schedule.LockEngine
import ir.khamooshi.app.ui.theme.LocalPalette
import ir.khamooshi.app.ui.theme.PrimaryEnd
import ir.khamooshi.app.ui.theme.PrimaryStart
import ir.khamooshi.app.ui.theme.animationsOff
import ir.khamooshi.app.ui.theme.neuInteractive
import ir.khamooshi.app.ui.theme.pressed
import ir.khamooshi.app.ui.theme.raised
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@Composable
fun HomeScreen(
    vm: MainViewModel,
    onOpenSchedule: () -> Unit,
    onOpenApps: () -> Unit,
    onOpenReport: () -> Unit,
    onOpenSettings: () -> Unit,
    onFixPermission: (OnboardingPage) -> Unit,
) {
    val settings by vm.settings.collectAsState()
    val lock by vm.lock.collectAsState()
    val perms by vm.permissions.collectAsState()
    val nights by vm.nights.collectAsState()
    val notice by vm.notice.collectAsState()
    val p = LocalPalette.current
    val s = settings ?: return
    val desired = s.desired
    val zone = ZoneId.systemDefault()
    val now = System.currentTimeMillis()

    // Tonight's night: the running lock's night, or the next one that has not started.
    val tonight: LocalDate = lock?.night
        ?: LockEngine.nextNight(desired.schedule, now, zone, enabled = true)?.night
        ?: LocalDate.now()
    // Tonight follows the saved hours; a change still waiting starts on its own night.
    val pending = s.pending
    val tonightConfig = if (pending != null && tonight.isBefore(pending.fromNight)) s.effective else desired
    val day = tonightConfig.schedule.forDay(tonight.dayOfWeek)
    val lockEnd = lock?.let { Instant.ofEpochMilli(it.endWallMillis).atZone(zone) }
    val streak = NightStats.streak(nights)

    // The main button stays fixed at the bottom so it is visible on short screens without scrolling.
    Column(Modifier.fillMaxSize().background(p.background).safeDrawingPadding()) {
    Column(
        Modifier
            .weight(1f)
            .verticalScroll(rememberScrollState())
            .padding(start = 22.dp, end = 22.dp, top = 16.dp, bottom = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("خاموشی", style = MaterialTheme.typography.titleLarge, color = p.text, modifier = Modifier.weight(1f))
            if (streak > 0) {
                Text(
                    "${Fa.digits(streak)} شب پشت سر هم",
                    style = MaterialTheme.typography.labelMedium,
                    color = p.text,
                    modifier = Modifier.raised(p, 24.dp).padding(horizontal = 18.dp, vertical = 12.dp),
                )
                Spacer(Modifier.width(12.dp))
            }
            RoundIconButton(ir.khamooshi.app.R.drawable.ic_settings, "تنظیمات", onOpenSettings)
        }
        Spacer(Modifier.height(16.dp))

        missingPermission(perms)?.let { (page, text) ->
            Column(Modifier.fillMaxWidth().raised(p, 24.dp).padding(18.dp)) {
                Text(text, style = MaterialTheme.typography.bodyMedium, color = p.text)
                Spacer(Modifier.height(10.dp))
                PrimaryButton("درستش کن", onClick = { onFixPermission(page) })
            }
            Spacer(Modifier.height(22.dp))
        }

        val headline = when {
            lock != null -> {
                val end = Instant.ofEpochMilli(lock!!.endWallMillis).atZone(zone)
                "خاموشی روشنه تا ${Fa.clock(end.hour, end.minute)}. شب بخیر."
            }
            !tonightConfig.enabled -> "خاموشی خاموشه. هر وقت خواستی کلید رو بزن."
            !desired.enabled && day.enabled ->
                "امشب ساعت ${Fa.clock(day.startMinute)} قفل هنوز روشن می‌شه. از فردا شب خاموشه."
            desired.apps.isEmpty() -> "هنوز اپی انتخاب نکردی. از پایین انتخاب کن."
            !day.enabled -> "امشب استراحت داری. خاموشی روشن نمی‌شه."
            else -> "امشب ساعت ${Fa.clock(day.startMinute)} ${Fa.digits(desired.apps.size)} اپ خاموش می‌شه."
        }
        Text(headline, style = MaterialTheme.typography.titleLarge, color = p.text)
        Spacer(Modifier.height(20.dp))

        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            WallSwitch(
                on = desired.enabled,
                label = when {
                    lock != null -> "قفله"
                    desired.enabled -> "آماده"
                    tonightConfig.enabled -> "از فردا خاموش"
                    else -> "خاموش"
                },
                onToggle = { vm.setEnabled(!desired.enabled) },
            )
        }
        Spacer(Modifier.height(20.dp))

        notice?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodyMedium,
                color = p.text,
                modifier = Modifier.fillMaxWidth().pressed(p, 20.dp).clickable { vm.clearNotice() }.padding(16.dp),
            )
            Spacer(Modifier.height(18.dp))
        }
        pending?.let {
            val next = it.config.schedule.forDay(it.fromNight.dayOfWeek)
            Secondary(
                "ساعتی که تازه گذاشتی از شب ${Fa.dayName(it.fromNight.dayOfWeek)} اعمال می‌شه " +
                    "(${Fa.clock(next.startMinute)} تا ${Fa.clock(next.endMinute)}). " +
                    "چون وقتی عوضش کردی قفل روشن بود یا کمتر از یه ساعت بهش مونده بود، امشب همون ساعت قبلی می‌مونه.",
            )
            Spacer(Modifier.height(14.dp))
        }

        if (lock != null) {
            SleepSoundCard()
            Spacer(Modifier.height(18.dp))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            TimeTile("خاموشی", Fa.clock(day.startMinute), Modifier.weight(1f), onOpenSchedule)
            TimeTile(
                "روشن شدن",
                lockEnd?.let { Fa.clock(it.hour, it.minute) } ?: Fa.clock(day.endMinute),
                Modifier.weight(1f),
                onOpenSchedule,
            )
        }
        Spacer(Modifier.height(18.dp))
        RowButton("اپ‌های قفل‌شونده", "${Fa.digits(desired.apps.size)} اپ", onOpenApps)
        if (nights.any { it.finished }) {
            Spacer(Modifier.height(18.dp))
            RowButton("گزارش دیشب", "", onOpenReport)
        }
    }
    Box(Modifier.padding(start = 22.dp, end = 22.dp, top = 6.dp, bottom = 14.dp)) {
        PrimaryButton(
            if (lock == null) "همین الان می‌خوابم" else "قفل روشنه، شب بخیر",
            enabled = lock == null,
            onClick = { vm.sleepNow() },
        )
    }
    }
}

private fun missingPermission(p: PermissionStatus): Pair<OnboardingPage, String>? = when {
    !p.detection -> OnboardingPage.ACCESSIBILITY to
        "خاموشی هنوز نمی‌تونه ببینه کدوم اپ بازه، پس فعلاً چیزی قفل نمی‌شه."
    !p.notifications -> OnboardingPage.NOTIFICATIONS to "اجازه‌ی اعلان خاموشه. هشدار قبل از خواب و گزارش صبح نمیاد."
    !p.exactAlarm -> OnboardingPage.EXACT_ALARM to "زنگ دقیق خاموشه. ممکنه قفل چند دقیقه دیرتر شروع بشه."
    !p.battery -> OnboardingPage.BATTERY to "صرفه‌جویی باتری ممکنه خاموشی رو وسط شب ببنده."
    else -> null
}

@Composable
private fun TimeTile(title: String, value: String, modifier: Modifier, onClick: () -> Unit) {
    val p = LocalPalette.current
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier
            .heightIn(min = 84.dp)
            .neuInteractive(p, interaction)
            .clip(RoundedCornerShape(24.dp))
            .clickable(interaction, indication = null, role = Role.Button, onClick = onClick)
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(title, style = MaterialTheme.typography.bodyMedium, color = p.secondaryText)
        Text(value, style = MaterialTheme.typography.headlineMedium, color = p.text)
    }
}

@Composable
fun RowButton(title: String, value: String, onClick: () -> Unit) {
    val p = LocalPalette.current
    val interaction = remember { MutableInteractionSource() }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .neuInteractive(p, interaction)
            .clip(RoundedCornerShape(24.dp))
            .clickable(interaction, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = 22.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge, color = p.text, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.titleMedium, color = p.text)
    }
}

/**
 * The big wall switch. Pressing it tilts the rocker and turns the orange lamp on or off, with a
 * light haptic tick, in under 250 ms (instantly when system animations are off).
 */
@Composable
fun WallSwitch(on: Boolean, label: String, onToggle: () -> Unit) {
    val p = LocalPalette.current
    val view = LocalView.current
    val spec = if (animationsOff()) snap<Float>() else tween(200)
    val tilt by animateFloatAsState(if (on) -7f else 7f, spec, label = "tilt")
    val glow by animateFloatAsState(if (on) 1f else 0f, spec, label = "glow")
    val interaction = remember { MutableInteractionSource() }
    Box(
        Modifier
            .size(width = 156.dp, height = 192.dp)
            .raised(p, 38.dp)
            .clip(RoundedCornerShape(38.dp))
            .clickable(interaction, indication = null) {
                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                onToggle()
            }
            .semantics {
                role = Role.Switch
                contentDescription = "کلید خاموشی شبانه"
                stateDescription = if (on) "روشن" else "خاموش"
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .size(width = 96.dp, height = 144.dp)
                .graphicsLayer {
                    rotationX = tilt
                    cameraDistance = 12f * density
                }
                .raised(p, 30.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(16.dp))
            Box(
                Modifier
                    .size(14.dp)
                    .shadow((10 * glow).dp, CircleShape, ambientColor = PrimaryEnd, spotColor = PrimaryEnd)
                    .background(
                        Brush.radialGradient(
                            listOf(
                                lerp(p.pressed, PrimaryStart, glow),
                                lerp(p.inputBorder, PrimaryEnd, glow),
                            ),
                        ),
                        CircleShape,
                    ),
            )
            Spacer(Modifier.height(26.dp))
            Box(Modifier.width(36.dp).height(4.dp).background(p.secondaryText, RoundedCornerShape(2.dp)))
            Spacer(Modifier.weight(1f))
            Text(label, style = MaterialTheme.typography.labelLarge, color = p.text, textAlign = TextAlign.Center)
            Spacer(Modifier.height(16.dp))
        }
    }
}

private fun lerp(a: Color, b: Color, t: Float) = androidx.compose.ui.graphics.lerp(a, b, t)
