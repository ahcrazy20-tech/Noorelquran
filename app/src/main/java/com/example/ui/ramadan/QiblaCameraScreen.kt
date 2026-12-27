package com.example.ui.ramadan

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.deep.Haptics
import com.example.ui.deep.BigAction
import com.example.ui.deep.ar
import com.example.ui.theme.LocalNoorPalette
import com.example.ui.viewmodel.NoorMainViewModel
import com.example.util.CameraAim
import com.example.util.LocationAndQiblaManager
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.roundToInt
import kotlin.math.tan

/** Signed turn from [from] to [to] in degrees, -180‥180: positive is to the right. */
internal fun turn(from: Float, to: Float): Float = ((to - from + 540f) % 360f) - 180f

/** Half the angle the camera sees along the long side of its picture, in degrees. */
private fun halfFieldOfView(context: Context): Float = runCatching {
    val m = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
    val id = m.cameraIdList.first { m.getCameraCharacteristics(it).get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK }
    val c = m.getCameraCharacteristics(id)
    val f = c.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)!!.first()
    val s = c.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)!!
    Math.toDegrees(atan(maxOf(s.width, s.height) / (2.0 * f))).toFloat().coerceIn(20f, 50f)
}.getOrDefault(33f)

/** The direction of the Kaaba drawn over what the camera sees. */
@Composable
fun QiblaCameraScreen(viewModel: NoorMainViewModel) {
    val palette = LocalNoorPalette.current
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val settings by viewModel.settings.collectAsState()
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    LaunchedEffect(Unit) { if (!granted) permission.launch(Manifest.permission.CAMERA) }
    val place = settings.place
    var aim by remember { mutableStateOf<CameraAim?>(null) }
    LaunchedEffect(place) { if (place != null) LocationAndQiblaManager(context).observeCamera(place.latitude, place.longitude).collect { aim = it } }
    val qibla = place?.let { LocationAndQiblaManager.qiblaBearing(it.latitude, it.longitude) }
    val off = if (aim != null && qibla != null) turn(aim!!.headingDegrees, qibla) else null
    val facing = off != null && abs(off) < 3f
    LaunchedEffect(facing) { if (facing) Haptics.play(context, Haptics.Kind.MILESTONE) }
    val half = remember(granted) { halfFieldOfView(context) }

    Box(Modifier.fillMaxSize().background(Color.Black).testTag("ar_qibla")) {
        if (granted) {
            AndroidView(
                factory = { ctx ->
                    PreviewView(ctx).apply {
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                        val future = ProcessCameraProvider.getInstance(ctx)
                        future.addListener({
                            runCatching {
                                val provider = future.get()
                                provider.unbindAll()
                                provider.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, Preview.Builder().build().also { it.setSurfaceProvider(surfaceProvider) })
                            }.onFailure { viewModel.showMessage("تعذر تشغيل الكاميرا") }
                        }, ContextCompat.getMainExecutor(ctx))
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
            DisposableEffect(Unit) { onDispose { runCatching { ProcessCameraProvider.getInstance(context).get().unbindAll() } } }
        }
        val a = aim
        if (off != null && a != null) Canvas(Modifier.fillMaxSize()) {
            // The preview fills the height, so the long side of the picture sets the scale.
            val focal = size.height / 2 / tan(Math.toRadians(half.toDouble())).toFloat()
            val gold = if (facing) Color(0xFF4FE0B0) else Color(0xFFEBC766)
            if (abs(off) < 60f) {
                val x = size.width / 2 + focal * tan(Math.toRadians(off.toDouble())).toFloat()
                val y = (size.height * 0.46f + focal * tan(Math.toRadians(a.pitchDegrees.coerceIn(-50f, 50f).toDouble())).toFloat()).coerceIn(size.height * 0.2f, size.height * 0.7f)
                drawRect(
                    Brush.verticalGradient(listOf(gold.copy(alpha = 0f), gold.copy(alpha = 0.55f), gold.copy(alpha = 0.1f)), 0f, size.height),
                    Offset(x - 3.dp.toPx(), 0f), Size(6.dp.toPx(), size.height)
                )
                drawKaaba(x, y, 62.dp.toPx(), gold)
            } else arrow(off > 0, gold)
            // Where the phone points.
            drawCircle(Color.White.copy(alpha = 0.8f), 26.dp.toPx(), Offset(size.width / 2, size.height * 0.46f), style = Stroke(2.dp.toPx()))
        }
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(14.dp).clip(RoundedCornerShape(20.dp)).background(Color.Black.copy(alpha = 0.6f)).padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            when {
                place == null -> {
                    Text("حدّد مدينتك الأول من صفحة الصلاة.", color = Color.White)
                    BigAction("اختار مدينتي", palette) { viewModel.navigate("PRAYER_ADHKAR") }
                }
                !granted -> {
                    Text("محتاجين إذن الكاميرا عشان نرسم الاتجاه فوق اللي قدامك. مفيش صورة بتتحفظ.", color = Color.White, textAlign = TextAlign.Center)
                    BigAction("السماح بالكاميرا", palette) { permission.launch(Manifest.permission.CAMERA) }
                }
                off == null -> Text("مستني حسّاس الاتجاه… لو طوّل، يبقى موبايلك مفيهوش بوصلة.", color = Color.White, textAlign = TextAlign.Center)
                else -> {
                    Text(
                        when { facing -> "أنت على القبلة ✓"; off > 0 -> "لف يمين ${ar(abs(off).roundToInt())}°"; else -> "لف شمال ${ar(abs(off).roundToInt())}°" },
                        color = if (facing) Color(0xFF4FE0B0) else Color.White, fontWeight = FontWeight.Bold, fontSize = 24.sp
                    )
                    Text("مكة على بُعد ${ar(LocationAndQiblaManager.distanceToKaabaKm(place.latitude, place.longitude))} كم", color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.bodySmall)
                    if ((aim?.accuracy ?: 3) < 2) Text("البوصلة محتاجة ضبط: حرّك الموبايل في الهوا على شكل 8، وابعده عن أي معدن.", color = Color(0xFFFFB4A2), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

/** The Kaaba in slight perspective, with its gold band and door. */
private fun DrawScope.drawKaaba(x: Float, y: Float, s: Float, glow: Color) {
    drawCircle(Brush.radialGradient(listOf(glow.copy(alpha = 0.55f), Color.Transparent), Offset(x, y), s * 1.7f), s * 1.7f, Offset(x, y))
    val w = s * 0.78f
    val h = s * 0.86f
    fun side(dir: Float, color: Color) = drawPath(Path().apply {
        moveTo(x, y - h); lineTo(x + dir * w, y - h * 0.8f); lineTo(x + dir * w, y + h * 0.66f); lineTo(x, y + h); close()
    }, color)
    side(-1f, Color(0xFF17171B)); side(1f, Color(0xFF26262C))
    fun band(dir: Float) = drawPath(Path().apply {
        moveTo(x, y - h * 0.55f); lineTo(x + dir * w, y - h * 0.43f); lineTo(x + dir * w, y - h * 0.26f); lineTo(x, y - h * 0.34f); close()
    }, Color(0xFFD9B24A))
    band(-1f); band(1f)
    drawRoundRect(Color(0xFFD9B24A), Offset(x + w * 0.42f, y + h * 0.12f), Size(w * 0.26f, h * 0.52f), CornerRadius(3f, 3f))
}

private fun DrawScope.arrow(right: Boolean, color: Color) {
    val d = if (right) 1f else -1f
    val x = if (right) size.width - 46.dp.toPx() else 46.dp.toPx()
    val y = size.height * 0.46f
    val r = 26.dp.toPx()
    for (k in 0..1) {
        val o = x - d * k * r * 0.8f
        drawPath(Path().apply { moveTo(o - d * r * 0.5f, y - r); lineTo(o + d * r * 0.5f, y); lineTo(o - d * r * 0.5f, y + r) }, color.copy(alpha = if (k == 0) 1f else 0.5f), style = Stroke(7.dp.toPx(), cap = StrokeCap.Round))
    }
}
