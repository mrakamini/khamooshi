package ir.khamooshi.app.ui

import android.app.TimePickerDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import ir.khamooshi.app.schedule.DaySchedule
import ir.khamooshi.app.schedule.WeekSchedule
import ir.khamooshi.app.ui.theme.DayPalette
import ir.khamooshi.app.ui.theme.KhamooshiTheme
import ir.khamooshi.app.ui.theme.OnPrimary
import ir.khamooshi.app.ui.theme.PrimaryEnd
import ir.khamooshi.app.ui.theme.PrimaryStart
import java.time.Instant
import java.time.ZoneId

/** Phase 1: a plain home screen to set the schedule, pick apps and grant permissions. */
class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            KhamooshiTheme(night = false) { HomeScreen(vm) }
        }
    }
}

@Composable
private fun HomeScreen(vm: MainViewModel) {
    val context = LocalContext.current
    val settings by vm.settings.collectAsState()
    val lock by vm.lock.collectAsState()
    val perms by vm.permissions.collectAsState()
    val apps by vm.apps.collectAsState()
    var showConsent by remember { mutableStateOf(false) }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { vm.onResume() }

    LifecycleResumeEffect(Unit) {
        vm.onResume()
        onPauseOrDispose { }
    }

    fun open(intent: Intent) {
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            context.startActivity(Intent(Settings.ACTION_SETTINGS))
        }
    }

    val p = DayPalette
    val s = settings
    LazyColumn(
        modifier = Modifier.fillMaxSize().background(p.background).safeDrawingPadding(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(22.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text("خاموشی", style = MaterialTheme.typography.titleLarge, color = p.text)
            Spacer(Modifier.height(8.dp))
            val status = lock?.let {
                val end = Instant.ofEpochMilli(it.endWallMillis).atZone(ZoneId.systemDefault())
                "الان قفله تا ${Fa.clock(end.hour, end.minute)}."
            } ?: "الان قفل نیست."
            Text(status, style = MaterialTheme.typography.headlineMedium, color = p.text)
        }
        item {
            PrimaryButton("همین الان می‌خوابم", enabled = s != null && lock == null) { vm.sleepNow() }
        }

        item { SectionTitle("دسترسی‌ها") }
        item {
            PermissionRow("دسترسی‌پذیری (روش اصلی)", perms.accessibility) { showConsent = true }
        }
        item {
            PermissionRow("دسترسی به آمار استفاده (روش جایگزین)", perms.usageAccess) {
                open(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
            }
        }
        item {
            PermissionRow("نمایش روی اپ‌های دیگه (روش جایگزین)", perms.overlay) {
                open(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")))
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            item {
                PermissionRow("زنگ دقیق برای شروع و پایان قفل", perms.exactAlarm) {
                    open(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}")))
                }
            }
        }
        if (Build.VERSION.SDK_INT >= 33) {
            item {
                PermissionRow("اعلان‌ها", perms.notifications) {
                    notifLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                }
            }
        }

        item { SectionTitle("ساعت خاموشی هر شب") }
        if (s != null) {
            items(WeekSchedule.WEEK_ORDER) { day ->
                DayRow(Fa.dayName(day), s.schedule.forDay(day)) { vm.setDay(day, it) }
            }
        }

        item { SectionTitle("اپ‌هایی که قفل می‌شن") }
        val list = apps
        if (list == null || s == null) {
            item { Text("در حال خوندن فهرست اپ‌ها…", color = p.secondaryText) }
        } else {
            items(list, key = { it.packageName }) { app ->
                AppRow(app, checked = app.packageName in s.selectedApps) { vm.toggleApp(app.packageName) }
            }
        }
    }

    if (showConsent) {
        AlertDialog(
            onDismissRequest = { showConsent = false },
            title = { Text("قبل از روشن کردن") },
            text = {
                Text(
                    "خاموشی با این دسترسی فقط اسم اپی رو می‌بینه که الان باز کردی، تا اگه قفل بود جلوش رو بگیره. " +
                        "متن صفحه، پیام‌ها و اعلان‌ها رو نمی‌خونه و هیچ چیزی از گوشیت بیرون نمی‌ره. " +
                        "هر وقت بخوای می‌تونی خاموشش کنی.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showConsent = false
                    open(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                }) { Text("قبول، برو به تنظیمات") }
            },
            dismissButton = { TextButton(onClick = { showConsent = false }) { Text("الان نه") } },
        )
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        color = DayPalette.text,
        modifier = Modifier.padding(top = 12.dp),
    )
}

@Composable
private fun Panel(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val p = DayPalette
    val shape = RoundedCornerShape(24.dp)
    Box(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Brush.linearGradient(listOf(p.raisedStart, p.raisedEnd)))
            .border(1.dp, p.raisedBorder, shape),
    ) { content() }
}

@Composable
private fun PrimaryButton(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 58.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(Brush.linearGradient(listOf(PrimaryStart, PrimaryEnd)))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = if (enabled) OnPrimary else OnPrimary.copy(alpha = 0.5f))
    }
}

@Composable
private fun PermissionRow(title: String, granted: Boolean, onFix: () -> Unit) {
    Panel {
        Row(
            Modifier
                .clickable(enabled = !granted, role = Role.Button, onClick = onFix)
                .heightIn(min = 56.dp)
                .padding(horizontal = 18.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = DayPalette.text)
            Text(
                if (granted) "روشنه" else "روشن کن",
                style = MaterialTheme.typography.labelMedium,
                color = if (granted) DayPalette.secondaryText else DayPalette.accent,
            )
        }
    }
}

@Composable
private fun DayRow(name: String, day: DaySchedule, onChange: (DaySchedule) -> Unit) {
    val context = LocalContext.current
    fun pick(initial: Int, done: (Int) -> Unit) {
        TimePickerDialog(context, { _, h, m -> done(h * 60 + m) }, initial / 60, initial % 60, true).show()
    }
    Panel {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = DayPalette.text)
            TextButton(onClick = { pick(day.startMinute) { onChange(day.copy(startMinute = it)) } }) {
                Text(Fa.clock(day.startMinute))
            }
            Text("تا", color = DayPalette.secondaryText)
            TextButton(onClick = { pick(day.endMinute) { onChange(day.copy(endMinute = it)) } }) {
                Text(Fa.clock(day.endMinute))
            }
            Switch(
                checked = day.enabled,
                onCheckedChange = { onChange(day.copy(enabled = it)) },
                modifier = Modifier.semantics { stateDescription = if (day.enabled) "روشن" else "خاموش" },
            )
        }
    }
}

@Composable
private fun AppRow(app: AppItem, checked: Boolean, onToggle: () -> Unit) {
    Panel {
        Row(
            Modifier
                .toggleable(value = checked, enabled = !app.alwaysOpen, role = Role.Checkbox, onValueChange = { onToggle() })
                .heightIn(min = 52.dp)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(app.label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = DayPalette.text)
            if (app.alwaysOpen) {
                Text("همیشه باز", style = MaterialTheme.typography.labelMedium, color = DayPalette.secondaryText)
            } else {
                Checkbox(checked = checked, onCheckedChange = null)
            }
        }
    }
}
