package ir.khamooshi.app.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.rememberCoroutineScope
import ir.khamooshi.app.R
import ir.khamooshi.app.data.SoundPrefs
import ir.khamooshi.app.khamooshi
import ir.khamooshi.app.sound.SleepSoundKind
import ir.khamooshi.app.sound.SleepSoundService
import kotlinx.coroutines.launch
import ir.khamooshi.app.schedule.LockConfig
import ir.khamooshi.app.ui.theme.LocalPalette
import ir.khamooshi.app.ui.theme.OnPrimary
import ir.khamooshi.app.ui.theme.PrimaryEnd
import ir.khamooshi.app.ui.theme.PrimaryStart
import ir.khamooshi.app.ui.theme.raised

/** Who made the app and how to reach them. Empty values are not shown. */
object AboutInfo {
    /** The family studio name shown above the makers. Empty = not shown. */
    const val STUDIO = "خاندان امینی"
    const val MAKER = "پدر و پسر، رسول و محمدرضا امینی"
    const val SUPPORT_EMAIL = ""
    const val SUPPORT_TELEGRAM = "mrak616" // username without @
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        color = LocalPalette.current.text,
        modifier = Modifier.padding(top = 26.dp, bottom = 12.dp).semantics { heading() },
    )
}

/** Every setting in one place, so nothing needs clearing the app's data to change. */
@Composable
fun SettingsScreen(
    vm: MainViewModel,
    onBack: () -> Unit,
    onOpenSchedule: () -> Unit,
    onOpenApps: () -> Unit,
    onFixPermission: (OnboardingPage) -> Unit,
    onOpenGuide: () -> Unit,
    onOpenAbout: () -> Unit,
) {
    val settings by vm.settings.collectAsState()
    val perms by vm.permissions.collectAsState()
    val p = LocalPalette.current
    val s = settings ?: return
    val desired = s.desired

    Column(
        Modifier
            .fillMaxSize()
            .background(p.background)
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp, vertical = 20.dp),
    ) {
        TopBar("تنظیمات", onBack)
        Spacer(Modifier.height(12.dp))
        val notice by vm.notice.collectAsState()
        notice?.let {
            Spacer(Modifier.height(8.dp))
            Text(
                it,
                style = MaterialTheme.typography.bodyMedium,
                color = p.text,
                modifier = Modifier.fillMaxWidth().raised(p, 20.dp).padding(16.dp),
            )
        }

        SectionTitle("خاموشی")
        RowButton("ساعت خاموشی", "", onOpenSchedule)
        Spacer(Modifier.height(14.dp))
        RowButton("اپ‌های قفل‌شونده", "${Fa.digits(desired.apps.size)} اپ", onOpenApps)

        SectionTitle("صبر قبل از ورود اضطراری")
        Secondary(
            "وقتی کارت واقعاً ضروریه، قبل از باز شدن اپ باید این‌قدر صبر کنی. " +
                "دفعه‌ی دوم توی یه شب دو برابر و دفعه‌ی سوم چهار برابر می‌شه.",
        )
        Spacer(Modifier.height(14.dp))
        WaitChooser(desired.waitMinutes) { vm.clearNotice(); vm.setWaitMinutes(it) }
        s.pending?.takeIf { it.config.waitMinutes != s.effective.waitMinutes }?.let {
            Spacer(Modifier.height(10.dp))
            Secondary(
                "تا شب ${Fa.dayName(it.fromNight.dayOfWeek)} همون ${Fa.digits(s.effective.waitMinutes)} دقیقه می‌مونه، " +
                    "چون کم کردن صبر هم مثل بقیه‌ی تغییرهای آسون‌کننده از شب بعد اعمال می‌شه.",
            )
        }

        SectionTitle("صدای خواب")
        Secondary("یه صدای آروم مثل بارون که کمک می‌کنه زودتر خوابت ببره. با دکمه‌های صدای گوشی کم و زیادش کن.")
        Spacer(Modifier.height(14.dp))
        SleepSoundCard()
        Spacer(Modifier.height(14.dp))
        val sound = s.sound
        Row(
            Modifier.fillMaxWidth().raised(p, 24.dp).padding(start = 18.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "وقتی خاموشی شروع می‌شه، خودش پخش بشه",
                style = MaterialTheme.typography.bodyLarge,
                color = p.text,
                modifier = Modifier.weight(1f),
            )
            NeuToggle(sound.auto, "پخش خودکار صدای خواب") { vm.setSound(sound.copy(auto = it)) }
        }
        Spacer(Modifier.height(14.dp))
        Secondary("بعد از چقدر خودش آروم قطع بشه؟")
        Spacer(Modifier.height(10.dp))
        ChoiceRow(
            SoundPrefs.TIMER_CHOICES.map { it to timerLabel(it) },
            sound.timerMinutes,
            { timerLabel(it) },
        ) { vm.setSound(sound.copy(timerMinutes = it)) }

        SectionTitle("دسترسی‌ها")
        PermissionRow("دیدن اپ باز", perms.detection) { onFixPermission(OnboardingPage.ACCESSIBILITY) }
        if (Build.VERSION.SDK_INT >= 33) {
            PermissionRow("اعلان‌ها", perms.notifications) { onFixPermission(OnboardingPage.NOTIFICATIONS) }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PermissionRow("زنگ دقیق", perms.exactAlarm) { onFixPermission(OnboardingPage.EXACT_ALARM) }
        }
        PermissionRow("باتری", perms.battery) { onFixPermission(OnboardingPage.BATTERY) }
        if (phoneBrand() != Brand.OTHER) {
            RowButton("تنظیمات مخصوص این گوشی", "", { onFixPermission(OnboardingPage.PHONE_BRAND) })
            Spacer(Modifier.height(14.dp))
        }

        SectionTitle("بیشتر")
        RowButton("راهنمای شروع رو دوباره ببین", "", onOpenGuide)
        Spacer(Modifier.height(14.dp))
        RowButton("درباره‌ی خاموشی", "", onOpenAbout)
        Spacer(Modifier.height(24.dp))
    }
}

private fun timerLabel(minutes: Int) = when (minutes) {
    0 -> "تا صبح"
    60 -> "۱ ساعت"
    120 -> "۲ ساعت"
    else -> "${Fa.digits(minutes)} دقیقه"
}

@Composable
private fun PermissionRow(title: String, granted: Boolean, onClick: () -> Unit) {
    RowButton(title, if (granted) "روشنه ✓" else "درستش کن", onClick)
    Spacer(Modifier.height(14.dp))
}

@Composable
private fun WaitChooser(selected: Int, onSelect: (Int) -> Unit) {
    ChoiceRow(LockConfig.WAIT_CHOICES.map { it to Fa.digits(it) }, selected, { "${Fa.digits(it)} دقیقه" }, onSelect)
    Spacer(Modifier.height(6.dp))
    Secondary("دقیقه", modifier = Modifier.fillMaxWidth(), align = TextAlign.Center)
}

/** A row of choices; the chosen one is orange. Spoken as radio buttons. */
@Composable
fun <T> ChoiceRow(options: List<Pair<T, String>>, selected: T, describe: (T) -> String, onSelect: (T) -> Unit) {
    val p = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        options.forEach { (value, label) ->
            val on = value == selected
            Box(
                Modifier
                    .weight(1f)
                    .heightIn(min = 56.dp)
                    .then(
                        if (on) {
                            Modifier.clip(RoundedCornerShape(18.dp))
                                .background(Brush.linearGradient(listOf(PrimaryStart, PrimaryEnd)))
                        } else {
                            Modifier.raised(p, 18.dp).clip(RoundedCornerShape(18.dp))
                        },
                    )
                    .selectable(on, role = Role.RadioButton) { onSelect(value) }
                    .semantics { contentDescription = describe(value) }
                    .padding(horizontal = 4.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (on) OnPrimary else p.text,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/** Pick a calm sound and play or stop it. Used on the night screens and in settings. */
@Composable
fun SleepSoundCard() {
    val context = LocalContext.current
    val controller = context.khamooshi.lockController
    val settings by controller.settings.collectAsState()
    val playing by SleepSoundService.playing.collectAsState()
    val scope = rememberCoroutineScope()
    val p = LocalPalette.current
    val kind = playing ?: settings?.sound?.kind ?: SleepSoundKind.RAIN
    Column(Modifier.fillMaxWidth().raised(p, 24.dp).padding(18.dp)) {
        Text("صدای خواب", style = MaterialTheme.typography.titleMedium, color = p.text)
        Spacer(Modifier.height(12.dp))
        ChoiceRow(SleepSoundKind.entries.map { it to it.label }, kind, { "صدای ${it.label}" }) {
            scope.launch {
                if (playing != null) controller.playSound(it)
                else controller.setSoundPrefs((settings?.sound ?: SoundPrefs()).copy(kind = it))
            }
        }
        Spacer(Modifier.height(14.dp))
        NeuButton(
            if (playing == null) "پخش ${kind.label}" else "قطع صدا",
            Modifier.fillMaxWidth(),
            minHeight = 56.dp,
        ) {
            scope.launch { if (playing == null) controller.playSound(kind) else controller.stopSound() }
        }
    }
}

// ---------------------------------------------------------------- about

@Composable
fun AboutScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val p = LocalPalette.current
    val version = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull()
    }
    Column(
        Modifier
            .fillMaxSize()
            .background(p.background)
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp, vertical = 20.dp),
    ) {
        TopBar("درباره‌ی خاموشی", onBack)
        Spacer(Modifier.height(24.dp))
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Image(painterResource(R.drawable.moon), contentDescription = null, modifier = Modifier.size(96.dp))
            Spacer(Modifier.height(12.dp))
            Text("خاموشی", style = MaterialTheme.typography.titleLarge, color = p.text)
            version?.let { Secondary("نسخه‌ی ${Fa.digits(it)}") }
        }
        Spacer(Modifier.height(20.dp))
        Text(
            "خاموشی کمکت می‌کنه شب‌ها اپ‌هایی که وقتت رو می‌گیرن کنار بذاری و راحت‌تر بخوابی. " +
                "تماس، پیامک و زنگ ساعت همیشه کار می‌کنن.",
            style = MaterialTheme.typography.bodyLarge,
            color = p.text,
        )

        SectionTitle("حریم خصوصی")
        NeuPanel {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(
                    "خاموشی اصلاً به اینترنت وصل نمی‌شه.",
                    "همه‌چیز فقط روی همین گوشی می‌مونه. نه حسابی داره، نه تبلیغی، نه آماری جایی فرستاده می‌شه.",
                    "فقط اسم اپی که بازه رو می‌بینه. متن صفحه‌ها، پیام‌ها و اعلان‌ها رو نمی‌خونه.",
                    "هر وقت بخوای، مثل هر اپ دیگه‌ای پاکش می‌کنی.",
                ).forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium, color = p.text) }
            }
        }

        val hasContact = AboutInfo.MAKER.isNotBlank() || AboutInfo.SUPPORT_EMAIL.isNotBlank() ||
            AboutInfo.SUPPORT_TELEGRAM.isNotBlank()
        if (hasContact) {
            SectionTitle("سازنده و پشتیبانی")
            if (AboutInfo.STUDIO.isNotBlank()) {
                Text(AboutInfo.STUDIO, style = MaterialTheme.typography.titleLarge, color = p.accent)
                Spacer(Modifier.height(4.dp))
            }
            if (AboutInfo.MAKER.isNotBlank()) {
                Text("ساخته‌ی ${AboutInfo.MAKER}", style = MaterialTheme.typography.bodyLarge, color = p.text)
                Spacer(Modifier.height(14.dp))
            }
            if (AboutInfo.SUPPORT_EMAIL.isNotBlank()) {
                RowButton("ایمیل پشتیبانی", "", {
                    context.openSafely(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${AboutInfo.SUPPORT_EMAIL}")))
                })
                Spacer(Modifier.height(14.dp))
            }
            if (AboutInfo.SUPPORT_TELEGRAM.isNotBlank()) {
                RowButton("پشتیبانی در تلگرام", "@${AboutInfo.SUPPORT_TELEGRAM}", {
                    context.openSafely(Intent(Intent.ACTION_VIEW, Uri.parse("https://t.me/${AboutInfo.SUPPORT_TELEGRAM}")))
                })
                Spacer(Modifier.height(14.dp))
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

private fun Context.openSafely(intent: Intent) {
    try {
        startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
    } catch (_: SecurityException) {
    }
}
