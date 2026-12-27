package com.example.ui.daily

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
        HubItem("hajj", "⛺", "رفيق الحج", "يوم بيوم، وعدّاد الأشواط والحصى", HubGroup.DAILY, "مناسك عرفة منى مزدلفة جمرات رمي تروية هدي وداع تمتع"),
        HubItem("khushu", "🤲", "وضع الخشوع", "يوقف الإزعاج ويدفّي الإضاءة", HubGroup.DAILY, "صامت تركيز عدم الازعاج"),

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
        HubItem("arqibla", "🕋", "القبلة بالكاميرا", "الكعبة مرسومة على اللي قدامك", HubGroup.TOOLS, "اتجاه بوصلة مكة"),
        HubItem("zakat", "🪙", "حاسبة الزكاة", "زكاة المال والذهب والفطر", HubGroup.TOOLS, "نصاب فلوس صدقة فطر"),
        HubItem("camera", "📷", "المصحف بالكاميرا", "صوّر الصفحة وافتح مكانها", HubGroup.TOOLS, "صورة تصوير"),
        HubItem("a11y", "♿", "القارئ الميسّر", "خط كبير وتباين عالي", HubGroup.TOOLS, "مكفوفين كبار السن نظر"),
        HubItem("stats", "🏅", "إنجازاتي", "الصلاة والصيام والقيام والقراءة", HubGroup.TOOLS, "احصائيات سلسلة تقرير"),
        HubItem("home", "🧩", "ترتيب صفحة اليوم", "اختار الكروت والاختصارات", HubGroup.TOOLS, "تخصيص رئيسية اخفاء اختصارات"),
        HubItem("backup", "💾", "النسخ الاحتياطي", "احفظ بياناتك وارجعلها", HubGroup.TOOLS, "استرجاع نقل موبايل جديد"),
        HubItem("privacy", "🔐", "الخصوصية والمصادر", "بياناتك بتروح فين، ومصادر النصوص والتلاوات", HubGroup.TOOLS, "سياسة بيانات رخص حقوق مراجع خطوط"),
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
            HubGroup.entries.forEach { group ->
                Title(group.title, palette, Modifier.padding(top = 4.dp))
                Grid(found.filter { it.group == group }, khushuOn, palette, onOpen)
            }
        } else if (found.isEmpty()) {
            Label("مفيش ميزة بالاسم ده.", palette, Modifier.padding(16.dp))
        } else {
            Grid(found, khushuOn, palette, onOpen)
        }
        com.example.ui.deep.BigAction("دوّر في الآيات والسور والقراء كمان", palette, Modifier.fillMaxWidth().testTag("hub_global"), filled = false) { onOpen("search") }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun Grid(items: List<HubItem>, khushuOn: Boolean, palette: NoorPalette, onOpen: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { item -> Tile(item, item.key == "khushu" && khushuOn, palette, Modifier.weight(1f).fillMaxHeight()) { onOpen(item.key) } }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun Tile(item: HubItem, on: Boolean, palette: NoorPalette, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier.clip(shape).background(palette.card)
            .border(1.dp, palette.accent.copy(alpha = if (on) 0.8f else 0.16f), shape)
            .clickable(onClick = onClick)
            .testTag("menu_${item.key}")
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(34.dp).clip(CircleShape).background(palette.accent.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                Text(item.glyph, fontSize = 16.sp)
            }
            Text(item.title + if (on) " • شغال" else "", color = palette.text, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
        }
        Label(item.description, palette)
    }
}
