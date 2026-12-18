package ir.khamooshi.app.block

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.AlarmClock
import android.provider.Telephony
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ir.khamooshi.app.R
import ir.khamooshi.app.khamooshi
import ir.khamooshi.app.ui.Fa
import ir.khamooshi.app.ui.theme.KhamooshiTheme
import ir.khamooshi.app.ui.theme.NightPalette
import ir.khamooshi.app.ui.theme.OnPrimary
import ir.khamooshi.app.ui.theme.PrimaryEnd
import ir.khamooshi.app.ui.theme.PrimaryStart
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId

/** Full-screen dark page shown over a locked app. Back always goes to the home screen. */
class BlockActivity : ComponentActivity() {

    private var blockedPackage by mutableStateOf("")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        blockedPackage = intent.getStringExtra(EXTRA_PACKAGE).orEmpty()
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = goHome()
        })
        setContent {
            KhamooshiTheme(night = true) {
                BlockScreen(
                    appName = appLabel(blockedPackage),
                    onCall = { launch(Intent(Intent.ACTION_DIAL)) },
                    onSms = { openSms() },
                    onAlarm = { launch(Intent(AlarmClock.ACTION_SHOW_ALARMS)) },
                    onSleep = { goHome() },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        blockedPackage = intent.getStringExtra(EXTRA_PACKAGE).orEmpty()
    }

    override fun onResume() {
        super.onResume()
        // The lock may have ended while this page was in the background.
        if (!khamooshi.lockController.shouldBlock(blockedPackage)) finish()
    }

    private fun appLabel(pkg: String): String = runCatching {
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
    }.getOrDefault(getString(R.string.block_this_app))

    private fun goHome() {
        launch(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME))
        finish()
    }

    private fun openSms() {
        val sms = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MESSAGING)
        if (!launch(sms)) {
            val pkg = runCatching { Telephony.Sms.getDefaultSmsPackage(this) }.getOrNull()
            val fallback = pkg?.let { packageManager.getLaunchIntentForPackage(it) }
                ?: Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:"))
            launch(fallback)
        }
    }

    private fun launch(intent: Intent): Boolean = try {
        startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (e: ActivityNotFoundException) {
        Log.w(TAG, "no app for $intent", e)
        false
    }

    companion object {
        private const val TAG = "BlockActivity"
        private const val EXTRA_PACKAGE = "package"

        fun show(context: Context, pkg: String) {
            try {
                context.startActivity(
                    Intent(context, BlockActivity::class.java)
                        .putExtra(EXTRA_PACKAGE, pkg)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION),
                )
            } catch (t: Throwable) {
                Log.w(TAG, "could not show block screen", t)
            }
        }
    }
}

@Composable
private fun BlockScreen(
    appName: String,
    onCall: () -> Unit,
    onSms: () -> Unit,
    onAlarm: () -> Unit,
    onSleep: () -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(15_000)
        }
    }
    val lock = remember(now) { context.khamooshi.lockController.currentLock() }
    val zone = ZoneId.systemDefault()
    val nowTime = Instant.ofEpochMilli(now).atZone(zone)
    val end = lock?.let { Instant.ofEpochMilli(it.endWallMillis).atZone(zone) }
    val p = NightPalette

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(p.background)
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(48.dp))
        Image(painterResource(R.drawable.moon), contentDescription = null, modifier = Modifier.size(150.dp))
        Spacer(Modifier.height(36.dp))
        val title = if (end != null) {
            "$appName تا ${Fa.shortClock(end.hour, end.minute)} ${Fa.partOfDay(end.hour)} خاموشه"
        } else {
            "$appName الان خاموشه"
        }
        Text(title, style = MaterialTheme.typography.headlineMedium, color = p.text, textAlign = TextAlign.Center)
        Spacer(Modifier.height(16.dp))
        val remaining = end?.let { ((it.toInstant().toEpochMilli() - now) / 60_000) } ?: 0
        Text(
            "ساعت ${Fa.clock(nowTime.hour, nowTime.minute)} ${Fa.partOfDay(nowTime.hour)}ه. " +
                "اگه الان بخوابی، ${Fa.duration(remaining)} می‌خوابی.",
            style = MaterialTheme.typography.bodyLarge,
            color = p.secondaryText,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(48.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            QuickButton("تماس", R.drawable.ic_call, onCall, Modifier.weight(1f))
            QuickButton("پیامک", R.drawable.ic_sms, onSms, Modifier.weight(1f))
            QuickButton("زنگ صبح", R.drawable.ic_alarm, onAlarm, Modifier.weight(1f))
        }
        Spacer(Modifier.height(14.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 58.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(Brush.linearGradient(listOf(PrimaryStart, PrimaryEnd)))
                .clickable(role = Role.Button, onClick = onSleep),
            contentAlignment = Alignment.Center,
        ) {
            Text("باشه، می‌خوابم", style = MaterialTheme.typography.labelLarge, color = OnPrimary)
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun QuickButton(label: String, icon: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val p = NightPalette
    val shape = RoundedCornerShape(24.dp)
    Column(
        modifier = modifier
            .heightIn(min = 104.dp)
            .clip(shape)
            .background(Brush.linearGradient(listOf(p.raisedStart, p.raisedEnd)))
            .border(1.dp, p.raisedBorder, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 18.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(painterResource(icon), contentDescription = null, tint = p.accent, modifier = Modifier.size(28.dp))
        Spacer(Modifier.height(10.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, color = p.text, textAlign = TextAlign.Center)
    }
}
