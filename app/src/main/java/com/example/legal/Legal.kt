package com.example.legal

import android.content.Context

/** One source the app takes its texts, recitations or fonts from. */
data class Source(val title: String, val credit: String)

/** The privacy policy, the sources and the licences, as shown on the page "privacy". */
object Legal {
    /** Title and text of each part. The page on the web must say the same: change both together. */
    val privacy: List<Pair<String, String>> = listOf(
        "الخلاصة" to "نور المرتل مجاني، ومن غير حساب ولا إعلانات ولا تتبّع. بياناتك محفوظة على موبايلك، ومفيش عندنا خادم بيجمعها.",
        "اللي بيتحفظ على موبايلك" to "إعداداتك ومدينتك وعلاماتك، وسجل الختمة والسماع والحفظ والصلاة والصيام والأذكار، والتلاوات والكتب اللي بتنزّلها، ومفتاح الذكاء الاصطناعي لو ضفته.",
        "الموقع" to "لو سمحت بيه، المواقيت والقبلة بيتحسبوا على موبايلك. الإحداثيات بتتبعت لخدمة العناوين في أندرويد عشان نعرف اسم مدينتك. وتقدر تختار المدينة بإيدك بدل كده.",
        "الميكروفون" to "للتسميع والأوامر الصوتية. خدمة التعرف على الكلام في موبايلك هي اللي بتحوّل الصوت لنص، وممكن تبعته للشركة اللي بتقدمها. إحنا مش بنحتفظ بتسجيل لصوتك.",
        "المكالمة مع نور" to "صوتك بيتبعت لـ Google طول المكالمة، بمفتاح Gemini بتاعك. مع المفتاح المجاني Google ممكن تستخدم الكلام في تحسين خدماتها. الميكروفون بيقفل أثناء التلاوة ولما تخرج من الشاشة.",
        "الكاميرا" to "للقبلة ولتصوير صفحة من المصحف. صورة القبلة مش بتتحفظ. صورة الصفحة بتتبعت لخدمة الذكاء الاصطناعي اللي اخترتها عشان تتعرف عليها.",
        "المساعد" to "لو استخدمته بمفتاحك، أسئلتك والآية اللي بتقراها بتتبعت لـ Google Gemini أو xAI Grok، وكل واحدة ليها سياستها. لو شغّلت «يعرف يومي»، صلاتك ووردك وصيامك بيتبعتوا مع السؤال، والاختيار ده مقفول من الأول. الموديل اللي على الموبايل مش بيبعت حاجة.",
        "التنزيل والاستماع" to "البرنامج بيتصل بمواقع التلاوات والكتب والموديلات زي Islamic Network و Quran.com و mp3quran.net و GitHub و Hugging Face. المواقع دي بتشوف عنوان الإنترنت بتاعك زي أي موقع بتفتحه.",
        "النسخ الاحتياطي" to "أندرويد ممكن يحفظ نسخة من بيانات البرنامج في حسابك على Google لو النسخ شغّال في موبايلك، ومفاتيح الذكاء الاصطناعي مش بتدخل فيها. والبرنامج بيحفظ ملف نسخة احتياطية في مجلد التنزيلات، وتقدر توقفه من صفحة النسخ الاحتياطي.",
        "الحذف" to "امسح بيانات البرنامج من إعدادات الموبايل أو شيل البرنامج، وامسح ملفات النسخ الاحتياطية من التنزيلات. مفيش نسخة عندنا.",
        "الأطفال" to "البرنامج موجّه لمن عمره ١٣ سنة فأكثر، ومش بنجمع بيانات من الأطفال."
    )

    val sources: List<Source> = listOf(
        Source("نص المصحف وخط حفص", "رواية حفص عن عاصم. الخط من مجمع الملك فهد لطباعة المصحف الشريف، من غير أي تعديل"),
        Source("صفحات المصحف", "ترتيب السطور من مشروع mushaf-text، sherifshabans"),
        Source("التلاوات", "Islamic Network، و mp3quran.net، و Quran.com. الحق لأصحاب التلاوات"),
        Source("توقيت الكلمات والآيات", "Quran.com و mp3quran.net"),
        Source("التفاسير وكتب الإعراب والغريب", "نصوص Quran.com عن طريق مشروع spa5k/tafsir_api. اسم كل كتاب ومؤلفه مكتوب في المكتبة"),
        Source("ترجمات المعاني", "Quran.com. اسم كل مترجم مكتوب جنب ترجمته"),
        Source("الواجهة الإنجليزية", "ترجمها الذكاء الاصطناعي، ولسه محتاجة مراجعة"),
        Source("القراءات والروايات", "مشروع fawazahmed0/quran-api"),
        Source("الأذكار", "حصن المسلم، سعيد بن علي بن وهف القحطاني"),
        Source("أسباب النزول", "صحيح أسباب النزول، إبراهيم العلي"),
        Source("الأحاديث", "مشروع fawazahmed0/hadith-api. أحكام الصحة منسوبة لأصحابها مع كل حديث"),
        Source("الموديل اللي على الموبايل", "Qwen برخصة Apache 2.0، من litert-community على Hugging Face"),
        Source("الخطوط", "Amiri و Amiri Quran و Cairo برخصة SIL Open Font License"),
        Source("المسجد والحرم", "نماذج تقريبية مرسومة بالكود للتدريب، ومش مطابقة للمكان الحقيقي"),
        Source("رحلة السيرة", "الأحاديث من صحيح البخاري بنصها. ارتفاعات الأرض من Terrain Tiles (Mapzen على AWS)، من بيانات NASA SRTM و USGS و GMTED2010 و ETOPO1. خط الطريق ومباني المسجد تقريبية، ولسه ماراجعهاش عالم"),
        Source("مشاهد قصص القرآن", "مشاهد تخيّلية للأماكن والطبيعة بس، مرسومة بالكود، ولسه ماراجعهاش عالم")
    )

    /** Licence files packed with the app (folder "licenses" of the repository). */
    val licences: List<Pair<String, String>> = listOf(
        "خط حفص، مجمع الملك فهد" to "KFGQPC-UthmanicHafs-LICENSE.txt",
        "خط Amiri" to "OFL-Amiri.txt",
        "خط Cairo" to "OFL-Cairo.txt",
        "كود صفحات المصحف" to "mushaf-text-MIT-LICENSE.txt",
        "مكتبات أندرويد و OkHttp و LiteRT-LM و Qwen" to "Apache-2.0.txt"
    )

    fun licence(context: Context, file: String): String = context.assets.open(file).bufferedReader().use { it.readText() }
}
