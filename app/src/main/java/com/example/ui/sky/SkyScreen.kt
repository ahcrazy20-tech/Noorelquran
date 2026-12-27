package com.example.ui.sky

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.prefs.NoorSettings
import com.example.data.prefs.SavedPlace
import com.example.domain.Prayer
import com.example.sky.Crescent
import com.example.sky.SkyMath
import com.example.sky.SkyNow
import com.example.sky.SkyPainter
import com.example.sky.SkyPlace
import com.example.sky.SkyWallpaper
import com.example.ui.daily.Choice
import com.example.ui.daily.DailyPage
import com.example.ui.daily.clock
import com.example.ui.daily.rememberNow
import com.example.ui.deep.BigAction
import com.example.ui.deep.Label
import com.example.ui.deep.Panel
import com.example.ui.deep.Title
import com.example.ui.deep.ar
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.LocalNoorPalette
import com.example.ui.theme.NoorPalette
import com.example.ui.viewmodel.NoorMainViewModel
import com.example.util.LocationAndQiblaManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private val MONTHS = listOf("يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو", "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر")
private val WEEK = listOf("الأحد", "الاثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت")

/** "الجمعة ٦ فبراير" */
private fun day(at: Long): String = Calendar.getInstance().apply { timeInMillis = at }.let { "${WEEK[it.get(Calendar.DAY_OF_WEEK) - 1]} ${ar(it.get(Calendar.DAY_OF_MONTH))} ${MONTHS[it.get(Calendar.MONTH)]}" }

/** The real sky over the user's city: any hour of the day, the moon and its crescent, and the qibla from the sun. */
@Composable
fun SkyScreen(viewModel: NoorMainViewModel, onOpen: (String) -> Unit) {
    val palette = LocalNoorPalette.current
    val settings by viewModel.settings.collectAsState()
    val now by rememberNow()
    val place = SkyPlace.of(settings)
    /** Minutes away from the present, moved by the slider. */
    var shift by rememberSaveable { mutableStateOf(0f) }
    val shown = now + shift.roundToInt() * SkyMath.MINUTE
    DailyPage(palette) {
        Hero(settings, place, shown, now, palette)
        Slider(
            value = shift, onValueChange = { shift = it }, valueRange = -720f..720f,
            colors = SliderDefaults.colors(thumbColor = palette.accent, activeTrackColor = palette.accent, inactiveTrackColor = palette.accent.copy(alpha = 0.3f)),
            modifier = Modifier.fillMaxWidth().testTag("sky_slider").semantics { contentDescription = "حرّك الوقت" }
        )
        if (abs(shift) < 1f) Label("حرّك الشريط وشوف السماء قبل دلوقتي أو بعده.", palette)
        else BigAction("ارجع لدلوقتي", palette, Modifier.fillMaxWidth().testTag("sky_now"), filled = false) { shift = 0f }
        if (settings.place == null) Panel(palette) {
            Text("دي سماء مكة. اختار مدينتك عشان تشوف سماءها.", color = palette.text)
            BigAction("اختار مدينتي", palette, Modifier.fillMaxWidth().padding(top = 8.dp)) { onOpen("PRAYER_ADHKAR") }
        }
        SunQibla(place, now, palette)
        MoonCard(place, now, palette)
        Outside(palette)
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun Hero(settings: NoorSettings, place: SavedPlace, shown: Long, now: Long, palette: NoorPalette) {
    val sky = remember(shown, place) { SkyMath.at(shown, place.latitude, place.longitude) }
    val dayKey = remember(shown, place) { SkyPlace.times(settings, shown) }
    // The way of the sun on the shown day, and the prayers along it.
    val way = remember(dayKey, place) {
        val from = dayKey.epochMillis(Prayer.SUNRISE) - 10 * SkyMath.MINUTE
        val to = dayKey.epochMillis(Prayer.MAGHRIB) + 10 * SkyMath.MINUTE
        (0..72).map { SkyMath.sun(from + (to - from) * it / 72, place.latitude, place.longitude) }
    }
    val marks = remember(dayKey, place) { listOf(Prayer.SUNRISE, Prayer.DHUHR, Prayer.ASR, Prayer.MAGHRIB).map { SkyMath.sun(dayKey.epochMillis(it), place.latitude, place.longitude) } }
    val painters = remember { HashMap<Triple<Int, Int, Boolean>, SkyPainter>() }
    val (prayer, at) = remember(settings, shown) { SkyPlace.nextPrayer(settings, shown) }
    val moment = remember(settings, shown) { SkyPlace.moment(settings, shown) }
    Box(
        Modifier.fillMaxWidth().aspectRatio(0.92f).clip(RoundedCornerShape(26.dp)).testTag("sky_hero")
            .semantics { contentDescription = "سماء ${place.nameArabic}: $moment. الشمس على ارتفاع ${ar(sky.sun.altitude.roundToInt())} درجة" }
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val key = Triple(size.width.toInt(), size.height.toInt(), place.latitude < 0)
            val p = painters[key] ?: SkyPainter(key.first, key.second, key.third).also { painters.clear(); painters[key] = it }
            drawIntoCanvas {
                p.draw(it.nativeCanvas, sky)
                p.sunPath(it.nativeCanvas, way, marks)
            }
        }
        // White on a sky that can be bright: a soft shadow keeps it readable.
        val shadow = androidx.compose.ui.text.TextStyle(shadow = androidx.compose.ui.graphics.Shadow(Color(0xB3000000), Offset(0f, 2f), 12f))
        Row(Modifier.fillMaxWidth().padding(16.dp)) {
            Column(Modifier.weight(1f)) {
                Text(moment, color = Color.White, fontFamily = AmiriFontFamily, fontWeight = FontWeight.Bold, fontSize = 28.sp, style = shadow)
                Text("${prayer.arabicName} ${clock(at)}", color = Color.White, style = shadow.copy(fontSize = 15.sp))
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(clock(shown), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 24.sp, style = shadow)
                Text(if (shown == now) "دلوقتي • ${place.nameArabic}" else day(shown), color = Color.White, style = shadow.copy(fontSize = 13.sp))
            }
        }
        Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            // The picture is not mirrored for Arabic: east stays on its own side.
            val left = if (place.latitude < 0) "الغرب" else "الشرق"
            val right = if (place.latitude < 0) "الشرق" else "الغرب"
            Text(right, color = Color.White.copy(alpha = 0.75f), fontSize = 12.sp)
            Text(if (place.latitude < 0) "الشمال" else "الجنوب", color = Color.White.copy(alpha = 0.75f), fontSize = 12.sp)
            Text(left, color = Color.White.copy(alpha = 0.75f), fontSize = 12.sp)
        }
    }
}

/** The qibla with no compass: the sun (or the moon) shows it. */
@Composable
private fun SunQibla(place: SavedPlace, now: Long, palette: NoorPalette) {
    val sky = remember(now, place) { SkyMath.at(now, place.latitude, place.longitude) }
    val qibla = remember(place) { LocationAndQiblaManager.qiblaBearing(place.latitude, place.longitude).toDouble() }
    val bySun = sky.sun.altitude in 3.0..78.0
    val byMoon = !bySun && sky.sun.altitude < 0 && sky.moon.altitude in 5.0..78.0 && sky.moonLight > 0.08
    Panel(palette, Modifier.testTag("sky_qibla")) {
        Title("🧭 القبلة من غير بوصلة", palette)
        if (bySun || byMoon) {
            val body = if (bySun) sky.sun else sky.moon
            val turn = SkyMath.signed(qibla - body.azimuth)
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                Dial(turn, bySun, palette)
                Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                    Text(qiblaWords(turn, bySun), color = palette.text, fontWeight = FontWeight.Bold)
                    Label(
                        if (bySun) "ما تبصّش للشمس نفسها: اقف وضلّك وراك بالظبط، تبقى الشمس قدامك." else "الرسمة من فوق: القمر قدامك، والسهم الدهبي هو القبلة.",
                        palette, Modifier.padding(top = 6.dp)
                    )
                }
            }
        } else Text("الشمس والقمر مش في مكان ينفع نحسب منه دلوقتي. جرّب بعد الشروق.", color = palette.text, modifier = Modifier.padding(top = 6.dp))

        val exact = produceState<List<Pair<Long, Boolean>>>(emptyList(), place, now / SkyMath.DAY) {
            value = withContext(Dispatchers.Default) {
                val c = Calendar.getInstance(TimeZone.getTimeZone(place.timeZoneId)).apply { timeInMillis = now; set(Calendar.HOUR_OF_DAY, 3); set(Calendar.MINUTE, 0) }
                listOf(false, true).mapNotNull { b -> SkyMath.sunOverQibla(c.timeInMillis, c.timeInMillis + 20 * 60 * SkyMath.MINUTE, place.latitude, place.longitude, b)?.let { it to b } }
            }
        }.value
        exact.forEach { (at, behind) ->
            Label("🌞 النهارده ${clock(at)}: " + if (behind) "ضل أي حاجة واقفة بيشاور على القبلة بالظبط." else "الشمس فوق القبلة بالظبط، واجهها تبقى مستقبل القبلة.", palette, Modifier.padding(top = 8.dp))
        }
        val above = produceState(0L, now / SkyMath.DAY) { value = withContext(Dispatchers.Default) { SkyMath.sunAboveKaaba(now) } }.value
        if (above > 0) Label("🕋 ${day(above)} الساعة ${clock(above)}: الشمس عمودية على الكعبة، وأي مكان شايفها يعرف القبلة منها.", palette, Modifier.padding(top = 8.dp))
    }
}

internal fun qiblaWords(turn: Double, sun: Boolean): String {
    val body = if (sun) "الشمس" else "القمر"
    val d = abs(turn).roundToInt()
    return when {
        d < 5 -> "واجه $body، تبقى مستقبل القبلة."
        d > 175 -> "خلّي $body في ضهرك، تبقى مستقبل القبلة."
        else -> "واجه $body، ولفّ ${if (turn > 0) "يمين" else "شمال"} ${ar(d)}°" + when { d in 80..100 -> " (ربع لفة)"; d in 40..50 -> " (تُمن لفة)"; else -> "" } + "."
    }
}

@Composable
private fun Dial(turn: Double, sun: Boolean, palette: NoorPalette) {
    Canvas(Modifier.size(132.dp).semantics { contentDescription = "رسم اتجاه القبلة بالنسبة لـ" + if (sun) "الشمس" else "القمر" }) {
        val r = size.minDimension / 2
        val c = center
        drawCircle(palette.accent.copy(alpha = 0.10f), r * 0.96f)
        drawCircle(palette.accent.copy(alpha = 0.45f), r * 0.80f, style = Stroke(2.dp.toPx()))
        fun at(deg: Double, k: Float) = Offset(c.x + (r * k * sin(Math.toRadians(deg))).toFloat(), c.y - (r * k * cos(Math.toRadians(deg))).toFloat())
        // The person in the middle, facing up.
        drawCircle(palette.text, r * 0.09f)
        drawLine(palette.text.copy(alpha = 0.35f), c, at(0.0, 0.62f), 2.dp.toPx())
        drawCircle(if (sun) Color(0xFFFFC94D) else Color(0xFFE9E4CF), r * 0.13f, at(0.0, 0.80f))
        val tip = at(turn, 0.74f)
        drawLine(palette.accent, c, at(turn, 0.6f), 5.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
        drawPath(Path().apply { val a = at(turn - 14, 0.54f); val b = at(turn + 14, 0.54f); moveTo(tip.x, tip.y); lineTo(a.x, a.y); lineTo(b.x, b.y); close() }, palette.accent)
    }
}

private class MoonFacts(val rise: Long?, val set: Long?, val full: Long, val evenings: List<Crescent>)

@Composable
private fun MoonCard(place: SavedPlace, now: Long, palette: NoorPalette) {
    val sky: SkyNow = remember(now, place) { SkyMath.at(now, place.latitude, place.longitude) }
    val facts = produceState<MoonFacts?>(null, place, now / (30 * SkyMath.MINUTE)) {
        value = withContext(Dispatchers.Default) {
            // In the first days of a month the crescent of that month is the one to look for.
            val age = SkyMath.moonAngle(now)
            val birth = SkyMath.newMoon(if (age < 40) now - 5 * SkyMath.DAY else now)
            MoonFacts(SkyMath.moonrise(now, place.latitude, place.longitude), SkyMath.moonset(now, place.latitude, place.longitude), SkyMath.fullMoon(now), SkyMath.crescents(birth, place.latitude, place.longitude))
        }
    }.value
    Panel(palette, Modifier.testTag("sky_moon")) {
        Title("🌙 القمر الليلة", palette)
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
            val face = remember { SkyPainter(200, 200) }
            Canvas(Modifier.size(96.dp).clip(RoundedCornerShape(48.dp)).semantics { contentDescription = "شكل القمر: ${SkyMath.phaseName(sky.moonAngle)}" }) {
                drawRect(Color(0xFF0B1730))
                drawIntoCanvas { face.moonFace(it.nativeCanvas, center.x, center.y, size.minDimension * 0.40f, sky) }
            }
            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                Text(SkyMath.phaseName(sky.moonAngle), color = palette.text, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                Label("منوّر ${ar((sky.moonLight * 100).roundToInt())}٪", palette)
                facts?.let { f ->
                    // The next of the two comes first.
                    listOfNotNull(f.rise?.let { it to "يطلع" }, f.set?.let { it to "يغيب" }).sortedBy { it.first }.takeIf { it.isNotEmpty() }?.let { l ->
                        Label(l.joinToString(" • ") { "${it.second} ${clock(it.first)}" }, palette)
                    }
                    Label("البدر الجاي: ${day(f.full)}", palette)
                }
            }
        }
        facts?.evenings?.takeIf { it.isNotEmpty() }?.let { list ->
            Title("هلال الشهر", palette, Modifier.padding(top = 12.dp))
            Label("القمر بيتولد ${day(list.first().newMoon)} الساعة ${clock(list.first().newMoon)}. لو بصّيت ناحية الغرب بعد الغروب:", palette)
            list.forEach { c ->
                val glyph = when (c.sight) { Crescent.Sight.EASY -> "👁️"; Crescent.Sight.MAYBE -> "🌤️"; Crescent.Sight.OPTICAL -> "🔭"; Crescent.Sight.NO -> "✖️" }
                Text("$glyph ${day(c.sunset)}: ${c.sight.arabicName}", color = palette.text, modifier = Modifier.padding(top = 6.dp))
            }
            Label("ده حساب فلكي للاستئناس بس (معيار عودة)، وبداية الشهر على إعلان الجهة الشرعية في بلدك.", palette, Modifier.padding(top = 8.dp))
        }
    }
}

/** The same sky outside the app. */
@Composable
private fun Outside(palette: NoorPalette) {
    val context = LocalContext.current
    Panel(palette) {
        Title("🖼️ السماء دي على موبايلك", palette)
        Label("خلفية متحركة بتتغير مع الشمس والصلوات، وبتترسم مرة في الدقيقة بس عشان البطارية.", palette, Modifier.padding(vertical = 6.dp))
        BigAction("حطّها خلفية للموبايل", palette, Modifier.fillMaxWidth().testTag("sky_wallpaper")) { launch(context, SkyWallpaper.chooser(context), "الموبايل ده مش بيدعم الخلفيات المتحركة.") }
        Label("وكمان شاشة توقف وقت الشحن: ساعة والصلاة الجاية وآية. من الصفحة اللي هتفتح اختار «سماء نور المرتل».", palette, Modifier.padding(top = 12.dp, bottom = 6.dp))
        BigAction("شغّل شاشة التوقف", palette, Modifier.fillMaxWidth().testTag("sky_dream"), filled = false) { launch(context, Intent(Settings.ACTION_DREAM_SETTINGS), "إعدادات شاشة التوقف مش موجودة على الموبايل ده.") }
    }
}

private fun launch(context: Context, intent: Intent, failure: String) {
    try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(context, failure, Toast.LENGTH_LONG).show()
    }
}
