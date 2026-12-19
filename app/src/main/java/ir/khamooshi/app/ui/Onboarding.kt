package ir.khamooshi.app.ui

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import ir.khamooshi.app.R
import ir.khamooshi.app.ui.theme.LocalPalette
import ir.khamooshi.app.ui.theme.pressed

enum class OnboardingPage { WELCOME, NOTIFICATIONS, ACCESSIBILITY, USAGE, OVERLAY, EXACT_ALARM, BATTERY, PHONE_BRAND, DONE }

enum class Brand { XIAOMI, SAMSUNG, OTHER }

fun phoneBrand(): Brand {
    val m = (Build.MANUFACTURER + " " + Build.BRAND).lowercase()
    return when {
        "xiaomi" in m || "redmi" in m || "poco" in m -> Brand.XIAOMI
        "samsung" in m -> Brand.SAMSUNG
        else -> Brand.OTHER
    }
}

/** Pages that apply to this phone right now, in order. */
private fun pagesFor(perms: PermissionStatus): List<OnboardingPage> = OnboardingPage.entries.filter {
    when (it) {
        OnboardingPage.NOTIFICATIONS -> Build.VERSION.SDK_INT >= 33
        OnboardingPage.USAGE, OnboardingPage.OVERLAY -> !perms.accessibility
        OnboardingPage.EXACT_ALARM -> Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
        OnboardingPage.PHONE_BRAND -> phoneBrand() != Brand.OTHER
        else -> true
    }
}

private fun Context.openSettings(intent: Intent) {
    try {
        startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
        openAppDetails()
    } catch (_: SecurityException) {
        openAppDetails()
    }
}

fun Context.openAppDetails() {
    runCatching {
        startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}

/**
 * One permission per screen. Each says why it is needed and what the app cannot see.
 * With [single], only that page is shown (fixing a permission from the home screen).
 */
@Composable
fun OnboardingScreen(
    vm: MainViewModel,
    start: OnboardingPage,
    single: Boolean,
    replay: Boolean = false,
    onFinish: () -> Unit,
) {
    val perms by vm.permissions.collectAsState()
    var page by rememberSaveable { mutableStateOf(start) }
    val pages = pagesFor(perms)
    fun next() {
        if (single) {
            onFinish(); return
        }
        page = pages.getOrNull(pages.indexOf(page) + 1) ?: OnboardingPage.DONE
    }
    val context = LocalContext.current
    val p = LocalPalette.current
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { vm.onResume() }
    var consent by rememberSaveable { mutableStateOf(false) }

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
                .padding(vertical = 24.dp),
        ) {
            if (!single && page != OnboardingPage.WELCOME) {
                val i = pages.indexOf(page).coerceAtLeast(0)
                Secondary("${Fa.digits(i)} از ${Fa.digits(pages.size - 2)}")
                Spacer(Modifier.height(12.dp))
            }
            when (page) {
                OnboardingPage.WELCOME -> {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Image(painterResource(R.drawable.moon), contentDescription = null, modifier = Modifier.size(120.dp))
                    }
                    Spacer(Modifier.height(24.dp))
                    Title("سلام! من خاموشی‌ام.")
                    Body(
                        "از ساعتی که خودت می‌گی تا صبح، اپ‌هایی که انتخاب کردی رو قفل می‌کنم تا راحت‌تر بخوابی. " +
                            "تماس، پیامک و زنگ ساعت همیشه کار می‌کنن.",
                    )
                    CantSee(
                        "این اپ اصلاً به اینترنت وصل نمی‌شه. نه تبلیغ داره، نه ثبت‌نام. هر چی هست فقط روی همین گوشی می‌مونه.",
                    )
                    Body("چند تا اجازه لازم دارم. هر کدوم رو جدا توضیح می‌دم.")
                }
                OnboardingPage.NOTIFICATIONS -> PermissionPage(
                    title = "اعلان‌ها",
                    why = "۳۰ و ۵ دقیقه قبل از خاموشی خبرت می‌کنم، و صبح گزارش دیشب رو می‌فرستم.",
                    cantSee = "اعلان‌های اپ‌های دیگه رو نمی‌بینم و نمی‌خونم.",
                    granted = perms.notifications,
                    action = "اجازه بده",
                ) { notifLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS) }
                OnboardingPage.ACCESSIBILITY -> {
                    Title("دسترسی‌پذیری (Accessibility)")
                    Body(
                        "با این دسترسی می‌فهمم کدوم اپ رو باز کردی، تا اگه وقت خواب بود و قفل بود، صفحه‌ی خاموشی رو جلوش بیارم.",
                    )
                    CantSee(
                        "فقط اسم اپی که جلوی صفحه‌ست رو می‌بینم. متن صفحه، پیام‌ها، رمزها و اعلان‌ها رو نمی‌بینم و نمی‌خونم. " +
                            "هیچ چیزی از گوشی بیرون نمی‌ره. هر وقت بخوای می‌تونی خاموشش کنی.",
                    )
                    if (perms.accessibility) {
                        Granted()
                    } else {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                                .toggleable(consent, role = Role.Checkbox) { consent = it },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(consent, null, colors = CheckboxDefaults.colors(checkedColor = p.accent))
                            Spacer(Modifier.width(8.dp))
                            Text("خوندم و موافقم که خاموشی این دسترسی رو داشته باشه.", style = MaterialTheme.typography.bodyMedium, color = p.text)
                        }
                        Spacer(Modifier.height(12.dp))
                        PrimaryButton("برو به تنظیمات دسترسی‌پذیری", enabled = consent) {
                            context.openSettings(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                        }
                        Spacer(Modifier.height(20.dp))
                        Text("اگه گزینه‌ش خاکستری بود یا نوشت «تنظیم محدودشده»:", style = MaterialTheme.typography.titleMedium, color = p.text)
                        Spacer(Modifier.height(6.dp))
                        Body(
                            "۱. دکمه‌ی پایین رو بزن تا صفحه‌ی خاموشی توی تنظیمات باز بشه.\n" +
                                "۲. بالا سمت راست روی سه‌نقطه ⋮ بزن.\n" +
                                "۳. «اجازه دادن به تنظیمات محدودشده» (Allow restricted settings) رو بزن.\n" +
                                "۴. برگرد و دوباره دسترسی‌پذیری رو روشن کن.",
                        )
                        NeuButton("باز کردن صفحه‌ی خاموشی در تنظیمات", Modifier.fillMaxWidth()) { context.openAppDetails() }
                    }
                }
                OnboardingPage.USAGE -> PermissionPage(
                    title = "روش جایگزین: آمار استفاده",
                    why = "اگه دسترسی‌پذیری روشن نشد، با این اجازه می‌فهمم کدوم اپ بازه. فقط موقع خاموشی استفاده می‌شه.",
                    cantSee = "فقط اسم اپ و زمان استفاده رو می‌بینم، نه چیزی که توی اپ می‌بینی یا می‌نویسی.",
                    granted = perms.usageAccess,
                    action = "روشن کن",
                ) { context.openSettings(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
                OnboardingPage.OVERLAY -> PermissionPage(
                    title = "روش جایگزین: نمایش روی اپ‌های دیگه",
                    why = "با روش جایگزین، برای اینکه صفحه‌ی خاموشی بتونه روی اپ قفل‌شده بیاد، این اجازه لازمه.",
                    cantSee = "با این اجازه چیزی از صفحه‌ی اپ‌های دیگه نمی‌بینم. فقط می‌تونم صفحه‌ی خودم رو نشون بدم.",
                    granted = perms.overlay,
                    action = "روشن کن",
                ) { context.openSettings(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))) }
                OnboardingPage.EXACT_ALARM -> PermissionPage(
                    title = "زنگ دقیق",
                    why = "تا قفل سر همون دقیقه‌ای که گفتی شروع و تموم بشه، نه چند دقیقه دیرتر.",
                    cantSee = "به زنگ‌های ساعتت دست نمی‌زنم و اون‌ها رو نمی‌بینم.",
                    granted = perms.exactAlarm,
                    action = "روشن کن",
                ) {
                    context.openSettings(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}")))
                }
                OnboardingPage.BATTERY -> PermissionPage(
                    title = "صرفه‌جویی باتری",
                    why = "بعضی گوشی‌ها برای صرفه‌جویی، اپ‌ها رو وسط شب می‌بندن. اینجا اجازه بده خاموشی بیدار بمونه. " +
                        "خاموشی خودش تقریباً باتری مصرف نمی‌کنه.",
                    cantSee = "این اجازه هیچ اطلاعاتی به من نمی‌ده.",
                    granted = perms.battery,
                    action = "اجازه بده",
                ) {
                    context.openSettings(
                        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}")),
                    )
                }
                OnboardingPage.PHONE_BRAND -> BrandGuide(context)
                OnboardingPage.DONE -> {
                    Title("همه چی آماده‌ست")
                    Body(
                        if (replay) "اگه دسترسی‌ای خاموش بود، از تنظیمات هم می‌تونی روشنش کنی."
                        else "حالا اپ‌هایی که می‌خوای شب‌ها قفل بشن رو انتخاب کن.",
                    )
                }
            }
        }
        PrimaryButton(
            when {
                single -> "برگشت"
                page == OnboardingPage.WELCOME -> "شروع کنیم"
                page == OnboardingPage.DONE -> if (replay) "تموم شد" else "انتخاب اپ‌ها"
                else -> "بعدی"
            },
            onClick = { if (page == OnboardingPage.DONE) onFinish() else next() },
        )
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun Title(text: String) {
    Text(text, style = MaterialTheme.typography.headlineMedium, color = LocalPalette.current.text, modifier = Modifier.semantics { heading() })
    Spacer(Modifier.height(14.dp))
}

@Composable
private fun Body(text: String) {
    Text(text, style = MaterialTheme.typography.bodyLarge, color = LocalPalette.current.text)
    Spacer(Modifier.height(16.dp))
}

@Composable
private fun CantSee(text: String) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxWidth().pressed(p, 20.dp).padding(18.dp)) {
        Text("چیزی که نمی‌بینم", style = MaterialTheme.typography.titleMedium, color = p.text)
        Spacer(Modifier.height(6.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = p.secondaryText)
    }
    Spacer(Modifier.height(20.dp))
}

@Composable
private fun Granted() {
    Text("✓ روشنه", style = MaterialTheme.typography.titleMedium, color = LocalPalette.current.accent)
    Spacer(Modifier.height(12.dp))
}

@Composable
private fun PermissionPage(title: String, why: String, cantSee: String, granted: Boolean, action: String, onGrant: () -> Unit) {
    Title(title)
    Body(why)
    CantSee(cantSee)
    if (granted) Granted() else NeuButton(action, Modifier.fillMaxWidth(), onClick = onGrant)
}

@Composable
private fun BrandGuide(context: Context) {
    when (phoneBrand()) {
        Brand.XIAOMI -> {
            Title("تنظیم گوشی شیائومی")
            Body(
                "گوشی‌های شیائومی (و ردمی و پوکو) اپ‌ها رو زیاد می‌بندن. این سه تا رو روشن کن:\n" +
                    "۱. اجرای خودکار (Autostart) برای خاموشی.\n" +
                    "۲. توی «مجوزهای دیگر»: «نمایش پنجره‌های بازشو هنگام اجرا در پس‌زمینه».\n" +
                    "۳. صرفه‌جویی باتری خاموشی: «بدون محدودیت» (No restrictions).",
            )
            NeuButton("باز کردن اجرای خودکار", Modifier.fillMaxWidth()) {
                val autostart = Intent().setComponent(
                    ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"),
                )
                context.openSettings(autostart)
            }
            Spacer(Modifier.height(14.dp))
            NeuButton("باز کردن مجوزهای دیگر", Modifier.fillMaxWidth()) {
                context.openSettings(
                    Intent("miui.intent.action.APP_PERM_EDITOR").putExtra("extra_pkgname", context.packageName),
                )
            }
            Spacer(Modifier.height(14.dp))
            NeuButton("باز کردن صفحه‌ی خاموشی", Modifier.fillMaxWidth()) { context.openAppDetails() }
        }
        Brand.SAMSUNG -> {
            Title("تنظیم گوشی سامسونگ")
            Body(
                "سامسونگ اپ‌هایی که مدتی باز نشدن رو می‌خوابونه. برای اینکه خاموشی همیشه بیدار باشه:\n" +
                    "۱. تنظیمات ← باتری ← محدودیت‌های استفاده در پس‌زمینه (Background usage limits).\n" +
                    "۲. «اپ‌هایی که هرگز نمی‌خوابن» (Never sleeping apps) رو بزن و خاموشی رو اضافه کن.\n" +
                    "۳. توی صفحه‌ی خاموشی ← باتری، گزینه‌ی «بدون محدودیت» (Unrestricted) رو بزن.",
            )
            NeuButton("باز کردن صفحه‌ی خاموشی", Modifier.fillMaxWidth()) { context.openAppDetails() }
        }
        Brand.OTHER -> Unit
    }
}
