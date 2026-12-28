package com.example.notifications

import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import com.example.i18n.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.prefs.NoorPreferences
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.LocalNoorPalette
import com.example.ui.theme.MyApplicationTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Full-screen adhan page: lights the screen over the lock screen at prayer time, with a large
 * stop button. Any volume key stops the adhan too. After the adhan it shows the dua.
 */
class AdhanActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        com.example.i18n.Tongue.load(this)
        val theme = NoorPreferences.get(this).current.themeMode
        setContent {
            MyApplicationTheme(themeMode = theme) {
                AdhanScreen(
                    onStop = { AdhanPlayerService.stop(this) },
                    onClose = { finish() }
                )
            }
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if ((keyCode == KeyEvent.KEYCODE_VOLUME_DOWN || keyCode == KeyEvent.KEYCODE_VOLUME_UP) && AdhanPlayerService.isPlaying) {
            AdhanPlayerService.stop(this)
            return true
        }
        return super.onKeyDown(keyCode, event)
    }
}

@Composable
private fun AdhanScreen(onStop: () -> Unit, onClose: () -> Unit) {
    val palette = LocalNoorPalette.current
    val state by AdhanPlayerService.state.collectAsState()
    val s = state
    val playing = s?.playing == true
    val pulse = rememberInfiniteTransition(label = "adhan")
    val scale by pulse.animateFloat(
        initialValue = 1f,
        targetValue = if (playing) 1.08f else 1f,
        animationSpec = infiniteRepeatable(tween(1400), RepeatMode.Reverse),
        label = "pulse"
    )
    val time = SimpleDateFormat("h:mm a", Locale.forLanguageTag("ar")).format(Date())
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(palette.background, palette.surface, palette.background))),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(150.dp)
                    .scale(scale)
                    .clip(CircleShape)
                    .background(palette.accent.copy(alpha = 0.14f))
                    .border(2.dp, palette.accent, CircleShape),
                contentAlignment = Alignment.Center
            ) { Text("🕌", fontSize = 64.sp) }
            Spacer(Modifier.height(20.dp))
            Text(
                s?.title ?: "حان وقت الصلاة",
                fontFamily = AmiriFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 38.sp,
                color = palette.accent,
                textAlign = TextAlign.Center
            )
            Text(time, style = MaterialTheme.typography.titleMedium, color = palette.textSecondary)
            Spacer(Modifier.height(14.dp))
            Text(
                if (s?.isFajr == true) "الصلاة خير من النوم" else "حيّ على الصلاة • حيّ على الفلاح",
                fontFamily = AmiriFontFamily,
                fontSize = 24.sp,
                color = palette.text,
                textAlign = TextAlign.Center
            )
            if (!s?.body.isNullOrBlank()) {
                Text(
                    s?.body.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
            Spacer(Modifier.height(28.dp))
            if (playing) {
                Button(
                    onClick = onStop,
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.background),
                    shape = RoundedCornerShape(28.dp),
                    modifier = Modifier.fillMaxWidth().height(64.dp)
                ) { Text("⏹  إيقاف الأذان", fontSize = 20.sp, fontWeight = FontWeight.Bold) }
                Text(
                    "أو اضغط زر الصوت",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.textSecondary,
                    modifier = Modifier.padding(top = 8.dp)
                )
            } else {
                Text(
                    "دعاء ما بعد الأذان",
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.accent
                )
                Text(
                    AdhanPlayerService.DUA_AFTER_ADHAN,
                    fontFamily = AmiriFontFamily,
                    fontSize = 21.sp,
                    color = palette.text,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .padding(top = 8.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(palette.card)
                        .padding(16.dp)
                )
                Spacer(Modifier.height(20.dp))
                OutlinedButton(onClick = onClose, modifier = Modifier.fillMaxWidth().height(54.dp)) {
                    Text("تقبّل الله — إغلاق", color = palette.accent, fontSize = 17.sp)
                }
            }
        }
    }
}
