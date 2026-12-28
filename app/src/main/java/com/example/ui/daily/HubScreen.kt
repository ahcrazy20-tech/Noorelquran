package com.example.ui.daily

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import com.example.i18n.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import com.example.i18n.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.daily.HubMemory
import com.example.domain.ArabicText
import com.example.ui.deep.Label
import com.example.ui.deep.Title
import com.example.ui.theme.LocalNoorPalette
import com.example.ui.theme.NoorPalette

/** One feature in the hub. [keywords] are the other words people search for. */
data class HubItem(val key: String, val glyph: String, val title: String, val description: String, val group: HubGroup, val keywords: String = "")

enum class HubGroup(val title: String) {
    DAILY("يومي"),
    HIFZ("الحفظ والمراجعة"),
    LISTEN("الاستماع"),
    UNDERSTAND("التدبّر والفهم"),
    TOOLS("أدوات")
}

object Hub {
    val items = listOf(
        HubItem("salah", "🕌", "سجل الصلاة", "الصلوات الخمس والسنن والقضاء", HubGroup.DAILY, "قضاء فوائت فاتتني نوافل وتر ضحى جماعة متابعة"),
        HubItem("ramadan", "🌙", "رمضان", "الاستعداد والإمساكية والصيام والقضاء", HubGroup.DAILY, "صوم صيام قضاء امساكية تراويح سحور افطار ليلة القدر عشر اواخر اعتكاف"),
        HubItem("qiyam", "🌌", "قيام الليل", "الثلث الأخير ومنبّه وتقسيم الآيات", HubGroup.DAILY, "تهجد تراويح وتر ليل منبه ركعات"),
        HubItem("appointments", "🗓️", "مواعيد السور", "الكهف كل جمعة، والملك قبل النوم", HubGroup.DAILY, "تذكير كهف ملك بقرة جمعة تنبيه"),
        HubItem("khatmat", "📖", "ختماتي", "ورد كل يوم لحد الختمة", HubGroup.DAILY, "ختمة ورد قراءة خطة"),
        HubItem("briefing", "🌅", "النشرة الصباحية", "صلاتك ووردك وآية اليوم بالصوت", HubGroup.DAILY, "صباح نشرة ملخص"),
        HubItem("hisn", "📿", "حصن المسلم", "كل أبواب الأذكار والأدعية بالعدّاد", HubGroup.DAILY, "ذكر اذكار دعاء ادعية صباح مساء نوم سفر كرب استخارة"),
        HubItem("sky", "🌅", "سماء الصلاة", "الشمس والقمر والهلال، والقبلة من غير بوصلة", HubGroup.DAILY, "خلفية متحركة هلال بدر شروق غروب قبلة شمس شاشة توقف فلك"),
        HubItem("routines", "⏰", "روتيني", "سورة بتشتغل لوحدها في معادها", HubGroup.DAILY, "تلقائي اوتوماتيك جدول تشغيل بعد الفجر كل يوم"),
        HubItem("umrah", "🕋", "رفيق العمرة", "خطوة بخطوة، وعدّاد الطواف والسعي", HubGroup.DAILY, "مناسك احرام طواف سعي زمزم مكة تلبية ميقات"),
        HubItem("haram", "🕋", "في رحاب الحرم", "طوف واسعى بالأبعاد الثلاثة، تدريب قبل العمرة", HubGroup.DAILY, "كعبة مكة طواف سعي صفا مروة حجر اسود مقام ثلاثي الابعاد عمرة حج مناسك محاكاة"),
        HubItem("seerah", "🐪", "رحلة السيرة", "طريق الهجرة فوق جباله الحقيقية، والمسجد النبوي زي ما اتبنى", HubGroup.UNDERSTAND, "هجرة غار ثور سراقة قباء المدينة مسجد نبوي روضة منبر صفة سيرة نبي ثلاثي الابعاد"),
        HubItem("hajj", "⛺", "رفيق الحج", "يوم بيوم، وعدّاد الأشواط والحصى", HubGroup.DAILY, "مناسك عرفة منى مزدلفة جمرات رمي تروية هدي وداع تمتع"),
        HubItem("khushu", "🤲", "وضع الخشوع", "يوقف الإزعاج ويدفّي الإضاءة", HubGroup.DAILY, "صامت تركيز عدم الازعاج"),

        HubItem("teacher", "👨‍🏫", "معلّمي", "درس كل يوم على قدّك، بيتغيّر مع اللي بتعمله", HubGroup.HIFZ, "معلم شخصي مدرس شيخ محفظ درس خطة ورد يومي تلقائي"),
        HubItem("hifzplan", "🎯", "خطة الحفظ", "جديد ومراجعة قريبة وبعيدة كل يوم", HubGroup.HIFZ, "حفظ مراجعة ورد تحفيظ جزء عم"),
        HubItem("kids", "🧒", "ركن الأطفال", "قصار السور يكرّرها ورا الشيخ", HubGroup.HIFZ, "طفل اولاد تعليم معلم جزء عم صغار نجوم"),
        HubItem("review", "🧠", "المراجعة الذكية", "اختبر نفسك كلمة بكلمة", HubGroup.HIFZ, "ضعف اختبار نسيان خريطة"),
        HubItem("mutashabihat", "🔀", "المتشابهات", "الآيات اللي بتتلخبط في بعض", HubGroup.HIFZ, "متشابه تشابه لخبطة"),

        HubItem("mosque", "🕌", "مجلس النور", "ادخل مسجد حواليك من كل ناحية واسمع بصداه", HubGroup.LISTEN, "مسجد ثلاثي الابعاد صدى محراب قبة صحن قناديل واقع افتراضي خشوع"),
        HubItem("cinema", "🎞️", "الوضع السينمائي", "اسمع والآيات بتنوّر على سماء حية", HubGroup.LISTEN, "شاشة كاملة خلفية نوم استرخاء كلمات"),
        HubItem("reciters", "🎧", "القراء والتحميل", "اختار قارئك وحمّل السور", HubGroup.LISTEN, "شيخ تلاوة تنزيل صوت مشاري الحصري المنشاوي"),
        HubItem("audio", "📻", "الإذاعات والبث المباشر", "مكة والمدينة ومكتبة صوتية", HubGroup.LISTEN, "راديو حرم بث تفسير صوتي"),
        HubItem("compare", "🎚️", "مقارنة القراء", "نفس الآية بأكتر من صوت", HubGroup.LISTEN, "قراء صوت"),
        HubItem("shazam", "🎙️", "ما هذه الآية؟", "يسمع التلاوة ويقولك السورة", HubGroup.LISTEN, "شازام تعرف صوت"),

        HubItem("tadabbur", "💡", "دقيقة تدبّر", "معنى جديد كل يوم", HubGroup.UNDERSTAND, "معاني تفكر"),
        HubItem("journal", "📓", "دفتر التدبّر", "اكتب خواطرك مع الآيات", HubGroup.UNDERSTAND, "ملاحظات خواطر كتابة"),
        HubItem("books", "📚", "مكتبة التفاسير", "التفسير والإعراب والغريب", HubGroup.UNDERSTAND, "ابن كثير السعدي اعراب كتب"),
        HubItem("riwayat", "📜", "القراءات والروايات", "ورش وقالون والدوري", HubGroup.UNDERSTAND, "رواية ورش قالون"),
        HubItem("stories", "🏛️", "قصص القرآن", "شاهد قصص الأنبياء: الآيات بصوت الشيخ فوق أماكنها", HubGroup.UNDERSTAND, "نبي انبياء موسى يوسف نوح ابراهيم عيسى مريم كهف قصة فيلم فيديو"),
        HubItem("journey", "🧭", "رحلة مع السورة", "موضوعها وأماكنها وقصتها", HubGroup.UNDERSTAND, "سورة قصة خريطة"),
        HubItem("live", "📞", "كلّم نور", "مكالمة صوتية: اسأل واطلب وقاطع براحتك", HubGroup.UNDERSTAND, "مساعد صوت مكالمة محادثة جيميناي ذكاء اتكلم لايف"),
        HubItem("ask", "❓", "اسأل المصحف", "اسأل وهيرد عليك بالآيات", HubGroup.UNDERSTAND, "سؤال بحث معنى"),
        HubItem("topics", "🗺️", "خريطة الموضوعات", "الآيات حسب الموضوع", HubGroup.UNDERSTAND, "موضوع صبر رزق"),
        HubItem("galaxy", "✨", "مجرة القرآن", "الآيات القريبة في المعنى كأنها نجوم", HubGroup.UNDERSTAND, "نجوم معنى علاقات"),

        HubItem("studio", "🎬", "استوديو الفيديو", "فيديو بالآيات والتلاوة للحالات", HubGroup.TOOLS, "ريلز حالة واتساب تيك توك مونتاج مشاركة تصميم"),
        HubItem("myfilm", "🌠", "رحلتي مع القرآن", "فيلم من قرايتك وسماعك وحفظك، بصوت قارئك", HubGroup.TOOLS, "فيلم فيديو سنة ملخص حصاد احصائيات ذكرى سينما قارئ"),
        HubItem("arqibla", "🕋", "القبلة بالكاميرا", "الكعبة مرسومة على اللي قدامك", HubGroup.TOOLS, "اتجاه بوصلة مكة"),
        HubItem("zakat", "🪙", "حاسبة الزكاة", "زكاة المال والذهب والفطر", HubGroup.TOOLS, "نصاب فلوس صدقة فطر"),
        HubItem("camera", "📷", "المصحف بالكاميرا", "صوّر الصفحة وافتح مكانها", HubGroup.TOOLS, "صورة تصوير"),
        HubItem("language", "🌍", "اللغة", "الواجهة بالإنجليزي، ومعاني القرآن بأكتر من ٥٠ لغة", HubGroup.TOOLS, "language english translation ترجمة انجليزي فرنسي اردو معاني لغات"),
        HubItem("a11y", "♿", "القارئ الميسّر", "خط كبير وتباين عالي", HubGroup.TOOLS, "مكفوفين كبار السن نظر"),
        HubItem("stats", "🏅", "إنجازاتي", "الصلاة والصيام والقيام والقراءة", HubGroup.TOOLS, "احصائيات سلسلة تقرير"),
        HubItem("home", "🧩", "ترتيب صفحة اليوم", "اختار الكروت والاختصارات", HubGroup.TOOLS, "تخصيص رئيسية اخفاء اختصارات"),
        HubItem("backup", "💾", "النسخ الاحتياطي", "احفظ بياناتك وارجعلها", HubGroup.TOOLS, "استرجاع نقل موبايل جديد"),
        HubItem("privacy", "🔐", "الخصوصية والمصادر", "بياناتك بتروح فين، ومصادر النصوص والتلاوات", HubGroup.TOOLS, "سياسة بيانات رخص حقوق مراجع خطوط"),
        HubItem("phonecheck", "🩺", "افحص موبايلي", "يقيس التقطيع والسخونة والبطارية ويطلّع تقرير", HubGroup.TOOLS, "اداء بطيء تهنيج تقطيع سخونة بطارية سرعة تقرير فحص سامسونج"),
        HubItem("settings", "⚙️", "الإعدادات", "المظهر والتنبيهات والذكاء الاصطناعي", HubGroup.TOOLS, "ثيم لون خط صوت اذان تنبيهات اشعارات صلاة على النبي ودجت")
    )

    private fun key(s: String) = ArabicText.normalize(s).replace("ال", "")

    /** Items whose title, description or keywords contain every word of [query]. Title matches come first. */
    fun search(query: String): List<HubItem> {
        val words = key(query).split(' ').filter { it.isNotBlank() }
        if (words.isEmpty()) return items
        return items.filter { i -> val all = key("${i.title} ${i.description} ${i.keywords}"); words.all { it in all } }
            .sortedByDescending { i -> val t = key(i.title); words.count { it in t } }
    }
}

/** Every feature on one page, grouped, with a search box. */
@Composable
fun HubScreen(khushuOn: Boolean, onOpen: (String) -> Unit) {
    val palette = LocalNoorPalette.current
    var query by rememberSaveable { mutableStateOf("") }
    var only by rememberSaveable { mutableStateOf<HubGroup?>(null) }
    val memory = HubMemory.get(LocalContext.current)
    val use by memory.use.collectAsState()
    // The order stays while the page is open, so that nothing moves under the finger; pins show at once.
    val recent = remember { memory.use.value.recent }
    val near = remember(use.pinned) { use.copy(recent = recent).near.mapNotNull { key -> Hub.items.firstOrNull { it.key == key } } }
    val pin: (String) -> Unit = { key -> memory.update { it.togglePin(key) } }
    val found = remember(query) { Hub.search(query) }
    DailyPage(palette) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            singleLine = true,
            placeholder = { Text("دوّر على أي حاجة: تفسير، قضاء، ورش…", color = palette.textSecondary) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = palette.accent) },
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().testTag("hub_search")
        )
        if (query.isBlank()) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Choice("الكل", only == null, palette) { only = null }
                HubGroup.entries.forEach { g -> Choice(g.title, only == g, palette, Modifier.testTag("hub_only_${g.name}")) { only = if (only == g) null else g } }
            }
            if (only == null) {
                if (near.isNotEmpty()) {
                    Title(if (use.pinned.isEmpty()) "آخر اللي فتحته" else "اللي بتستخدمه", palette, Modifier.padding(top = 4.dp))
                    Near(near, use.pinned, palette, onOpen, pin)
                }
                Label("دوس مطوّلاً على أي ميزة تثبّتها هنا.", palette)
            }
            HubGroup.entries.filter { only == null || it == only }.forEach { group ->
                Title(group.title, palette, Modifier.padding(top = 4.dp))
                Grid(found.filter { it.group == group }, use.pinned, khushuOn, palette, onOpen, pin)
            }
        } else if (found.isEmpty()) {
            Label("مفيش ميزة بالاسم ده.", palette, Modifier.padding(16.dp))
        } else {
            Grid(found, use.pinned, khushuOn, palette, onOpen, pin)
        }
        com.example.ui.deep.BigAction("دوّر في الآيات والسور والقراء كمان", palette, Modifier.fillMaxWidth().testTag("hub_global"), filled = false) { onOpen("search") }
        Spacer(Modifier.height(12.dp))
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun Near(items: List<HubItem>, pinned: List<String>, palette: NoorPalette, onOpen: (String) -> Unit, onPin: (String) -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { item ->
                    Column(
                        Modifier.weight(1f).fillMaxHeight().clip(shape).background(palette.accent.copy(alpha = 0.12f))
                            .combinedClickable(onLongClickLabel = com.example.i18n.say(pinLabel(item.key in pinned)), onLongClick = { onPin(item.key) }) { onOpen(item.key) }
                            .testTag("near_${item.key}").padding(vertical = 10.dp, horizontal = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(item.glyph, fontSize = 22.sp)
                        Text((if (item.key in pinned) "📌 " else "") + item.title, color = palette.text, style = MaterialTheme.typography.labelLarge, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

private fun pinLabel(pinned: Boolean) = if (pinned) "إلغاء التثبيت" else "تثبيت في الأول"

@Composable
private fun Grid(items: List<HubItem>, pinned: List<String>, khushuOn: Boolean, palette: NoorPalette, onOpen: (String) -> Unit, onPin: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { item -> Tile(item, item.key == "khushu" && khushuOn, item.key in pinned, palette, Modifier.weight(1f).fillMaxHeight(), { onPin(item.key) }) { onOpen(item.key) } }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun Tile(item: HubItem, on: Boolean, pinned: Boolean, palette: NoorPalette, modifier: Modifier, onPin: () -> Unit, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier.clip(shape).background(palette.card)
            .border(1.dp, palette.accent.copy(alpha = if (on) 0.8f else 0.16f), shape)
            .combinedClickable(onLongClickLabel = com.example.i18n.say(pinLabel(pinned)), onLongClick = onPin, onClick = onClick)
            .testTag("menu_${item.key}")
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(34.dp).clip(CircleShape).background(palette.accent.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                Text(item.glyph, fontSize = 16.sp)
            }
            Text((if (pinned) "📌 " else "") + item.title + if (on) " • شغال" else "", color = palette.text, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
        }
        Label(item.description, palette)
    }
}
