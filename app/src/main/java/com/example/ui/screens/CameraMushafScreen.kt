package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.local.QuranStaticCatalog
import com.example.ui.components.arabicNumber
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.LocalNoorPalette
import com.example.ui.viewmodel.NoorMainViewModel
import java.io.ByteArrayOutputStream

private fun ImageProxy.toJpegBase64(maxSide: Int = 1600): String {
    val bmp = toBitmap()
    val rotated = if (imageInfo.rotationDegrees != 0) {
        Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(imageInfo.rotationDegrees.toFloat()) }, true)
    } else bmp
    val scale = maxSide.toFloat() / maxOf(rotated.width, rotated.height)
    val scaled = if (scale < 1f) Bitmap.createScaledBitmap(rotated, (rotated.width * scale).toInt(), (rotated.height * scale).toInt(), true) else rotated
    val out = ByteArrayOutputStream()
    scaled.compress(Bitmap.CompressFormat.JPEG, 82, out)
    return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
}

/** Point the camera at a printed mushaf: the ayat are recognised and their tafsir and recitation appear over the page. */
@Composable
fun CameraMushafScreen(viewModel: NoorMainViewModel, onOpenMushaf: () -> Unit) {
    val palette = LocalNoorPalette.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val state by viewModel.camera.collectAsState()
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    LaunchedEffect(Unit) { if (!granted) permission.launch(Manifest.permission.CAMERA) }
    DisposableEffect(Unit) { onDispose { viewModel.resetCamera() } }

    val imageCapture = remember { ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build() }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        if (granted) {
            AndroidView(
                factory = { ctx ->
                    val view = PreviewView(ctx).apply { scaleType = PreviewView.ScaleType.FILL_CENTER }
                    val providerFuture = ProcessCameraProvider.getInstance(ctx)
                    providerFuture.addListener({
                        val provider = providerFuture.get()
                        val preview = Preview.Builder().build().also { it.setSurfaceProvider(view.surfaceProvider) }
                        runCatching {
                            provider.unbindAll()
                            provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, imageCapture)
                        }.onFailure { viewModel.showMessage("تعذر تشغيل الكاميرا") }
                    }, ContextCompat.getMainExecutor(ctx))
                    view
                },
                modifier = Modifier.fillMaxSize()
            )
            DisposableEffect(Unit) {
                onDispose { runCatching { ProcessCameraProvider.getInstance(context).get().unbindAll() } }
            }
            // Framing guide.
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(28.dp)
                    .fillMaxWidth()
                    .heightIn(min = 300.dp)
                    .border(2.dp, palette.accent.copy(alpha = 0.8f), RoundedCornerShape(18.dp))
            )
        } else {
            Column(modifier = Modifier.align(Alignment.Center).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("نحتاج إذن الكاميرا لنقرأ صفحة المصحف الورقي. لا تُحفظ أي صورة.", color = Color.White, textAlign = TextAlign.Center)
                Button(onClick = { permission.launch(Manifest.permission.CAMERA) }, colors = ButtonDefaults.buttonColors(containerColor = palette.accent)) { Text("السماح بالكاميرا") }
            }
        }

        Text(
            "وجّه الكاميرا على صفحة المصحف ثم اضغط «تعرّف»",
            color = Color.White,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.align(Alignment.TopCenter).padding(12.dp).clip(RoundedCornerShape(12.dp)).background(Color.Black.copy(alpha = 0.5f)).padding(horizontal = 12.dp, vertical = 6.dp)
        )

        // Overlay panel with the recognised ayat.
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .background(palette.surface.copy(alpha = 0.94f))
                .padding(14.dp)
        ) {
            when (val st = state) {
                NoorMainViewModel.CameraState.Idle -> Text("سأتعرف على الآيات وأعرض تفسيرها وأشغّلها بصوت القارئ.", color = palette.textSecondary, style = MaterialTheme.typography.bodySmall)
                NoorMainViewModel.CameraState.Reading -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), color = palette.accent, strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("أقرأ الصفحة…", color = palette.text)
                }
                NoorMainViewModel.CameraState.NoKey -> Text("قراءة الصفحة تحتاج مفتاح Gemini المجاني (يقرأ الصور). أضفه من شاشة المساعد مرة واحدة.", color = palette.text)
                is NoorMainViewModel.CameraState.Error -> Text(st.message, color = palette.text, style = MaterialTheme.typography.bodySmall)
                is NoorMainViewModel.CameraState.Found -> {
                    val first = st.hit.verses.first()
                    val name = QuranStaticCatalog.allSurahs.firstOrNull { it.number == first.surah }?.nameArabic.orEmpty()
                    Text("سورة $name • الآيات ${arabicNumber(first.ayah)}–${arabicNumber(st.hit.verses.last().ayah)} • صفحة ${arabicNumber(first.page)}", color = palette.accent, style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 6.dp)) {
                        Button(onClick = { viewModel.playVerses(st.hit.verses) }, colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.background)) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null); Text(" استمع")
                        }
                        OutlinedButton(onClick = { viewModel.openAyah(first.surah, first.ayah); onOpenMushaf() }) { Text("افتح في المصحف", color = palette.accent) }
                    }
                    LazyColumn(modifier = Modifier.heightIn(max = 260.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(st.hit.verses, key = { it.globalNumber }) { v ->
                            Column(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(palette.card).clickable { viewModel.playVerses(listOf(v)) }.padding(10.dp)) {
                                Text(v.text + " " + com.example.domain.ArabicText.ayahMarker(v.ayah), fontFamily = AmiriFontFamily, fontSize = 18.sp, color = palette.text)
                                st.hit.tafsir[v.globalNumber]?.let { Text(it, color = palette.textSecondary, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp)) }
                            }
                        }
                    }
                }
            }
            Button(
                onClick = {
                    imageCapture.takePicture(ContextCompat.getMainExecutor(context), object : ImageCapture.OnImageCapturedCallback() {
                        override fun onCaptureSuccess(image: ImageProxy) {
                            val b64 = runCatching { image.toJpegBase64() }.getOrNull()
                            image.close()
                            if (b64 != null) viewModel.recognizeMushafPhoto(b64) else viewModel.showMessage("تعذر التقاط الصورة")
                        }
                        override fun onError(exception: ImageCaptureException) { viewModel.showMessage("تعذر التقاط الصورة") }
                    })
                },
                enabled = granted && state !is NoorMainViewModel.CameraState.Reading,
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.background),
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp).testTag("camera_recognize")
            ) {
                Box(modifier = Modifier.size(14.dp).clip(CircleShape).background(palette.background))
                Text("  تعرّف على الصفحة")
            }
        }
    }
}
