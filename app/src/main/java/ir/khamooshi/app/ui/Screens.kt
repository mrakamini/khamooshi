package ir.khamooshi.app.ui

import android.app.TimePickerDialog
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ir.khamooshi.app.report.NightLook
import ir.khamooshi.app.report.NightStats
import ir.khamooshi.app.schedule.DaySchedule
import ir.khamooshi.app.schedule.WeekSchedule
import ir.khamooshi.app.ui.theme.LocalPalette
import ir.khamooshi.app.ui.theme.PrimaryEnd
import ir.khamooshi.app.ui.theme.PrimaryStart
import ir.khamooshi.app.ui.theme.pressed
import ir.khamooshi.app.ui.theme.raised
import java.time.DayOfWeek

/** Page title row: back button at the far right, title next to it. */
@Composable
fun TopBar(title: String, onBack: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        BackButton(onBack)
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            color = LocalPalette.current.text,
            modifier = Modifier.padding(start = 16.dp).semantics { heading() },
        )
    }
}

@Composable
private fun Notice(vm: MainViewModel) {
    val notice by vm.notice.collectAsState()
    notice?.let {
        Text(
            it,
            style = MaterialTheme.typography.bodyMedium,
            color = LocalPalette.current.text,
            modifier = Modifier.fillMaxWidth().pressed(LocalPalette.current, 20.dp).padding(16.dp),
        )
        Spacer(Modifier.height(16.dp))
    }
}

// ---------------------------------------------------------------- schedule

@Composable
fun ScheduleScreen(vm: MainViewModel, onBack: () -> Unit) {
    val settings by vm.settings.collectAsState()
    val p = LocalPalette.current
    val s = settings ?: return
    Column(
        Modifier
            .fillMaxSize()
            .background(p.background)
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp, vertical = 20.dp),
    ) {
        TopBar("ساعت خاموشی", onBack)
        Spacer(Modifier.height(16.dp))
        Secondary(
            if (vm.looseningIsDelayed()) {
                "دیرتر کردن یا کوتاه کردن خاموشی از فردا شب اعمال می‌شه. سخت‌ترش کنی، همین الان."
            } else {
                "برای هر شب ساعت جدا بذار. شبی که از نیمه‌شب رد بشه، مال همون روزیه که شروع شده."
            },
        )
        Spacer(Modifier.height(20.dp))
        Notice(vm)
        s.pending?.let {
            Text(
                "ساعت‌هایی که این‌جا می‌بینی از شب ${Fa.dayName(it.fromNight.dayOfWeek)} اعمال می‌شن. " +
                    "تا اون موقع ساعت‌های قبلی سر جاشونه.",
                style = MaterialTheme.typography.bodyMedium,
                color = p.text,
                modifier = Modifier.fillMaxWidth().pressed(p, 20.dp).padding(16.dp),
            )
            Spacer(Modifier.height(16.dp))
        }
        AllNightsRow(s.desired.schedule, vm)
        Spacer(Modifier.height(20.dp))
        Text("یا برای هر شب جدا", style = MaterialTheme.typography.titleMedium, color = p.text)
        Spacer(Modifier.height(12.dp))
        NeuPanel {
            WeekSchedule.WEEK_ORDER.forEachIndexed { i, day ->
                if (i > 0) Box(Modifier.fillMaxWidth().padding(horizontal = 18.dp).height(1.dp).background(p.inputBorder.copy(alpha = 0.5f)))
                DayRow(day, s.desired.schedule.forDay(day)) { vm.setDay(day, it) }
            }
        }
        Spacer(Modifier.height(24.dp))
        PrimaryButton("تموم شد", onClick = onBack)
    }
}

/** One start and end time for the whole week. Shows a time only when every night already shares it. */
@Composable
private fun AllNightsRow(schedule: WeekSchedule, vm: MainViewModel) {
    val context = LocalContext.current
    val p = LocalPalette.current
    val days = WeekSchedule.WEEK_ORDER.map { schedule.forDay(it) }
    val start = days.map { it.startMinute }.distinct().singleOrNull()
    val end = days.map { it.endMinute }.distinct().singleOrNull()
    fun pick(initial: Int, done: (Int) -> Unit) {
        TimePickerDialog(context, { _, h, m -> done(h * 60 + m) }, initial / 60, initial % 60, true).show()
    }
    Column(Modifier.fillMaxWidth().raised(p, 24.dp).padding(18.dp)) {
        Text("همه‌ی شب‌ها با هم", style = MaterialTheme.typography.titleMedium, color = p.text)
        Spacer(Modifier.height(4.dp))
        Secondary("یه بار بزن، برای هر هفت شب ثبت می‌شه.")
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            NeuButton(
                start?.let { "خاموشی ${Fa.clock(it)}" } ?: "ساعت خاموشی",
                Modifier.weight(1f),
                minHeight = 56.dp,
                radius = 18.dp,
            ) { pick(start ?: days.first().startMinute) { vm.setAllDays(startMinute = it) } }
            Spacer(Modifier.width(12.dp))
            NeuButton(
                end?.let { "روشن ${Fa.clock(it)}" } ?: "ساعت روشن شدن",
                Modifier.weight(1f),
                minHeight = 56.dp,
                radius = 18.dp,
            ) { pick(end ?: days.first().endMinute) { vm.setAllDays(endMinute = it) } }
        }
    }
}

@Composable
private fun DayRow(day: DayOfWeek, schedule: DaySchedule, onChange: (DaySchedule) -> Unit) {
    val context = LocalContext.current
    val p = LocalPalette.current
    fun pick(initial: Int, done: (Int) -> Unit) {
        TimePickerDialog(context, { _, h, m -> done(h * 60 + m) }, initial / 60, initial % 60, true).show()
    }
    Row(
        Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(Fa.dayName(day), style = MaterialTheme.typography.bodyLarge, color = p.text, modifier = Modifier.weight(1f))
        NeuButton(Fa.clock(schedule.startMinute), minHeight = 48.dp, radius = 16.dp, enabled = schedule.enabled) {
            pick(schedule.startMinute) { onChange(schedule.copy(startMinute = it)) }
        }
        Text("تا", color = p.secondaryText, modifier = Modifier.padding(horizontal = 8.dp))
        NeuButton(Fa.clock(schedule.endMinute), minHeight = 48.dp, radius = 16.dp, enabled = schedule.enabled) {
            pick(schedule.endMinute) { onChange(schedule.copy(endMinute = it)) }
        }
        NeuToggle(schedule.enabled, "خاموشی شب ${Fa.dayName(day)}") { onChange(schedule.copy(enabled = it)) }
    }
}

// ---------------------------------------------------------------- apps

@Composable
fun AppsScreen(vm: MainViewModel, onBack: () -> Unit) {
    val settings by vm.settings.collectAsState()
    val apps by vm.apps.collectAsState()
    val p = LocalPalette.current
    LaunchedEffect(Unit) { vm.loadApps() }
    val s = settings ?: return
    var draft by remember(s.desired.apps) { mutableStateOf(s.desired.apps) }
    var query by rememberSaveable { mutableStateOf("") }
    var removedNote by remember { mutableStateOf(false) }
    val delayed = remember { vm.looseningIsDelayed() }

    val list = apps
    val filtered = list?.filter {
        query.isBlank() || it.label.contains(query.trim(), ignoreCase = true) || it.packageName.contains(query.trim(), ignoreCase = true)
    }.orEmpty()
    val suggested = filtered.filter { it.suggested && !it.alwaysOpen }
    val others = filtered.filter { !it.suggested && !it.alwaysOpen }
    val alwaysOpen = filtered.filter { it.alwaysOpen }

    Column(Modifier.fillMaxSize().background(p.background).safeDrawingPadding()) {
        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 22.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item { TopBar("اپ‌های قفل‌شونده", onBack) }
            item {
                Secondary(
                    if (delayed) "اضافه کردن اپ همین امشب اعمال می‌شه. برداشتنش از فردا شب."
                    else "اپ‌هایی رو روشن کن که شب‌ها وقتت رو می‌گیرن.",
                )
            }
            if (removedNote) {
                item {
                    Text(
                        "این اپ امشب هنوز قفل می‌مونه و از فردا شب آزاد می‌شه.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = p.text,
                        modifier = Modifier.fillMaxWidth().pressed(p, 20.dp).padding(16.dp),
                    )
                }
            }
            item {
                NeuTextField(query, { query = it }, "جستجو", minHeight = 56.dp, singleLine = true)
            }
            if (list == null) {
                item { Secondary("در حال خوندن فهرست اپ‌ها…") }
            }
            fun section(title: String, items: List<AppItem>) {
                if (items.isEmpty()) return
                item { Text(title, style = MaterialTheme.typography.titleMedium, color = p.text, modifier = Modifier.padding(top = 8.dp).semantics { heading() }) }
                items(items, key = { it.packageName }) { app ->
                    AppRow(app, checked = app.packageName in draft) { on ->
                        draft = if (on) draft + app.packageName else draft - app.packageName
                        if (!on && delayed && app.packageName in s.effective.apps) removedNote = true
                    }
                }
            }
            section("پیشنهادها", suggested)
            section("بقیه‌ی اپ‌ها", others)
            section("همیشه باز", alwaysOpen)
            item {
                Secondary(
                    "تماس، پیامک و ساعت هیچ‌وقت قفل نمی‌شن.",
                    modifier = Modifier.fillMaxWidth().raised(p, 24.dp).padding(18.dp),
                    align = TextAlign.Center,
                )
            }
        }
        Box(Modifier.padding(horizontal = 22.dp, vertical = 14.dp)) {
            PrimaryButton("ذخیره", enabled = list != null) {
                vm.saveApps(draft)
                onBack()
            }
        }
    }
}

@Composable
private fun AppRow(app: AppItem, checked: Boolean, onChange: (Boolean) -> Unit) {
    val p = LocalPalette.current
    Row(
        Modifier
            .fillMaxWidth()
            .raised(p, 24.dp)
            .heightIn(min = 72.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (app.icon != null) {
            Image(app.icon, contentDescription = null, modifier = Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)))
        } else {
            Box(Modifier.size(44.dp).pressed(p, 14.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(app.label, style = MaterialTheme.typography.bodyLarge, color = p.text)
            app.minutesLastNight?.let { Secondary("دیشب ${Fa.duration(it)}") }
        }
        if (app.alwaysOpen) {
            Text("همیشه باز", style = MaterialTheme.typography.labelMedium, color = p.secondaryText)
        } else {
            NeuToggle(checked, app.label, onChange = onChange)
        }
    }
}

// ---------------------------------------------------------------- morning report

@Composable
fun ReportScreen(vm: MainViewModel, onDone: () -> Unit) {
    val nights by vm.nights.collectAsState()
    val lastReason by vm.lastReason.collectAsState()
    val answers by vm.answers.collectAsState()
    val p = LocalPalette.current
    val last = nights.firstOrNull { it.finished }

    Column(
        Modifier
            .fillMaxSize()
            .background(p.background)
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp, vertical = 20.dp),
    ) {
        Text("صبح بخیر", style = MaterialTheme.typography.titleMedium, color = p.text)
        Spacer(Modifier.height(12.dp))
        val headline = if (last == null) {
            "هنوز شبی ثبت نشده. امشب اولین شبه."
        } else {
            "دیشب ${Fa.duration(NightStats.quietMinutes(last))} کامل گوشی کاریت نداشت."
        }
        Text(headline, style = MaterialTheme.typography.headlineMedium, color = p.text, modifier = Modifier.semantics { heading() })
        Spacer(Modifier.height(26.dp))

        if (last != null) {
            NeuPanel(Modifier) {
                Column(Modifier.padding(18.dp)) {
                    val seven = NightStats.lastSeven(nights, last.night)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        seven.forEach { (date, look) ->
                            NightWindow(Fa.dayName(date.dayOfWeek), look, Modifier.weight(1f))
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Secondary("پنجره تاریک یعنی اون شب قفل رو باز نکردی. روشن یعنی بازش کردی.")
                }
            }
            Spacer(Modifier.height(22.dp))
            val week = nights.filter { it.finished && !it.night.isBefore(last.night.minusDays(6)) }
            NeuPanel {
                StatRow("سراغ اپ‌ها رفتی و برگشتی", "${Fa.digits(last.stops)} بار")
                Divider()
                StatRow("زمانی که این هفته پس گرفتی", Fa.duration(week.sumOf { NightStats.quietMinutes(it) }))
                Divider()
                StatRow("قفل رو باز کردی", "${Fa.digits(last.unlocks)} بار")
                Divider()
                StatRow("شب‌های پشت سر هم", "${Fa.digits(NightStats.streak(nights))} شب")
            }
            val reason = lastReason
            if (reason != null) {
                Spacer(Modifier.height(22.dp))
                NeuPanel {
                    Column(Modifier.padding(18.dp)) {
                        Secondary("دیشب نوشتی:")
                        Spacer(Modifier.height(6.dp))
                        Text("«${reason.reason}»", style = MaterialTheme.typography.bodyLarge, color = p.text)
                        Spacer(Modifier.height(14.dp))
                        val answer = answers[last.night]
                        if (answer == null) {
                            Text("واقعاً ضروری بود؟", style = MaterialTheme.typography.titleMedium, color = p.text)
                            Spacer(Modifier.height(12.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                NeuButton("بله", Modifier.weight(1f)) { vm.answer(last.night, true) }
                                NeuButton("نه", Modifier.weight(1f)) { vm.answer(last.night, false) }
                            }
                        } else {
                            Secondary(if (answer == 1) "ثبت شد: ضروری بود." else "ثبت شد: ضروری نبود. امشب یه فرصت تازه‌ست.")
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(28.dp))
        PrimaryButton("تنظیم برای امشب", onClick = onDone)
    }
}

@Composable
private fun NightWindow(dayName: String, look: NightLook, modifier: Modifier) {
    val p = LocalPalette.current
    val state = when (look) {
        NightLook.QUIET -> "قفل باز نشد"
        NightLook.UNLOCKED -> "قفل باز شد"
        NightLook.NONE -> "قفلی نبود"
    }
    Column(modifier.semantics(mergeDescendants = true) { contentDescription = "$dayName: $state" }, horizontalAlignment = Alignment.CenterHorizontally) {
        val shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 8.dp, bottomEnd = 8.dp)
        val window = Modifier.fillMaxWidth().height(58.dp)
        Box(
            when (look) {
                NightLook.QUIET -> window.clip(shape).background(Color(0xFF3B5063))
                NightLook.UNLOCKED -> window.shadow(10.dp, shape, ambientColor = PrimaryEnd, spotColor = PrimaryEnd)
                    .background(Brush.verticalGradient(listOf(PrimaryStart, Color(0xFFFFC966))), shape)
                NightLook.NONE -> window.pressed(p, 12.dp)
            },
        )
        Spacer(Modifier.height(8.dp))
        Text(dayName.take(1), style = MaterialTheme.typography.labelMedium, color = p.text)
    }
}

@Composable
private fun StatRow(title: String, value: String) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.bodyLarge, color = p.text, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.titleMedium, color = p.text)
    }
}

@Composable
private fun Divider() {
    Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp).height(1.dp).background(LocalPalette.current.inputBorder.copy(alpha = 0.5f)))
}
