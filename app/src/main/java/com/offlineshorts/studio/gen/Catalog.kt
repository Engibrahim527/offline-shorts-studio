package com.offlineshorts.studio.gen

import com.offlineshorts.studio.engine.VideoKind
import org.json.JSONObject

/** A built-in idea: a topic plus optional fixed settings for the generator. */
data class Idea(val kind: VideoKind, val ar: String, val en: String, val preset: String = "auto", val example: String? = null) {
    fun topic(lang: String) = if (lang == "ar") ar else en
}

/** Built-in topics for each video type (from the skills' idea banks), in Arabic and English. */
object Catalog {

    val COMEDY = listOf(
        Idea(VideoKind.COMEDY, "حفر نفقًا من أجل الواي فاي", "dug a tunnel for wifi", "jail", "comedy/tunnel-wifi.json"),
        Idea(VideoKind.COMEDY, "الرجيم يبدأ يوم الاثنين", "the diet starts Monday", "park", "comedy/diet-plan.json"),
        Idea(VideoKind.COMEDY, "طلب زيادة في الراتب", "asking for a raise", "office", "comedy/raise-day.json"),
        Idea(VideoKind.COMEDY, "الواجب المدرسي", "homework", "home"),
        Idea(VideoKind.COMEDY, "منبه الصباح", "the morning alarm", "home"),
        Idea(VideoKind.COMEDY, "مقابلة العمل", "the job interview", "office"),
        Idea(VideoKind.COMEDY, "النادي الرياضي", "the gym", "park"),
        Idea(VideoKind.COMEDY, "الاجتماع الذي كان يمكن أن يكون رسالة", "the meeting that could be an email", "office"),
        Idea(VideoKind.COMEDY, "شحن الجوال", "phone battery at 1%", "plain"),
        Idea(VideoKind.COMEDY, "زيارة الطبيب", "the doctor visit", "plain"),
        Idea(VideoKind.COMEDY, "امتحان الغد", "tomorrow's exam", "home"),
        Idea(VideoKind.COMEDY, "الهروب بالملعقة", "escaping with a spoon", "jail"),
        Idea(VideoKind.COMEDY, "الطبخ لأول مرة", "cooking for the first time", "home"),
        Idea(VideoKind.COMEDY, "كلمة السر المنسية", "the forgotten password", "office"),
        Idea(VideoKind.COMEDY, "الجري الصباحي", "morning running", "park"),
        Idea(VideoKind.COMEDY, "ترتيب الغرفة", "cleaning my room", "home"),
    )

    val MONEY = listOf(
        Idea(VideoKind.MONEY, "اصرفه أم ازرعه", "spend it or plant it", "street", "money/plant-vs-spend.json"),
        Idea(VideoKind.MONEY, "هاتف جديد كل سنة", "a new phone every year", "houses", "money/upgrades-vs-savings.json"),
        Idea(VideoKind.MONEY, "ادفع لنفسك أولًا", "pay yourself first", "plain", "money/pay-yourself-first.json"),
        Idea(VideoKind.MONEY, "أكل المطاعم كل ليلة أم الطبخ في البيت", "takeaway every night vs cooking", "houses"),
        Idea(VideoKind.MONEY, "التقسيط أم الانتظار والدفع نقدًا", "instalments vs waiting and paying cash", "houses"),
        Idea(VideoKind.MONEY, "اليانصيب أم ادخار أسبوعي صغير", "lottery tickets vs a small weekly saving", "street"),
        Idea(VideoKind.MONEY, "ترقية السيارة أم الاحتفاظ بالقديمة", "upgrading the car vs keeping the old one", "houses"),
        Idea(VideoKind.MONEY, "اشتراكات منسية", "subscriptions you forget", "houses"),
        Idea(VideoKind.MONEY, "التفاخر أمام الناس أم البناء بهدوء", "showing off vs building quietly", "street"),
        Idea(VideoKind.MONEY, "زيادة الراتب: اصرفها كلها أم ادخر نصفها", "a raise: spend it all or save half", "street"),
        Idea(VideoKind.MONEY, "قاعدة الانتظار 48 ساعة قبل الشراء", "the 48-hour wait rule", "plain"),
        Idea(VideoKind.MONEY, "بطاقة الائتمان: الحد الأدنى أم السداد الكامل", "credit card minimum vs paying in full", "houses"),
        Idea(VideoKind.MONEY, "صندوق الطوارئ", "the emergency fund", "street"),
        Idea(VideoKind.MONEY, "تسوق التخفيضات بلا تخطيط", "impulse sale shopping", "houses"),
        Idea(VideoKind.MONEY, "قهوة المقهى اليومية", "the daily coffee shop", "street"),
        Idea(VideoKind.MONEY, "مشتريات الألعاب أم ميزانية للمتعة", "gaming purchases vs a fun budget", "houses"),
        Idea(VideoKind.MONEY, "التسريبات الصغيرة اليومية", "small daily money leaks", "plain"),
        Idea(VideoKind.MONEY, "تتبع مصاريفك 30 يومًا", "track your spending for 30 days", "plain"),
        Idea(VideoKind.MONEY, "المكافأة: رحلة كاملة أم نصف ونصف", "the bonus: a trip or half and half", "street"),
        Idea(VideoKind.MONEY, "قائمة أمنيات 30 يومًا", "a 30-day wish list", "plain"),
        Idea(VideoKind.MONEY, "تعلم مهارة ليلًا أم التصفح", "learning a skill vs scrolling at night", "street"),
        Idea(VideoKind.MONEY, "سكن أكبر من الحاجة", "renting bigger than you need", "houses"),
        Idea(VideoKind.MONEY, "الإقراض للجميع بلا حد", "lending to everyone with no limit", "street"),
        Idea(VideoKind.MONEY, "عرس بالديون أم عرس صغير", "a wedding on debt vs a small one", "houses"),
    )

    val PARKING = listOf(
        Idea(VideoKind.PARKING, "الركن بالرجوع داخل الموقف", "reverse bay parking", "reverse_bay", "parking/reverse-bay.json"),
        Idea(VideoKind.PARKING, "الدخول للموقف للأمام", "forward bay parking", "forward_bay", "parking/forward-bay.json"),
        Idea(VideoKind.PARKING, "الركن الموازي في 3 حركات", "parallel parking in 3 moves", "parallel", "parking/parallel-park.json"),
        Idea(VideoKind.PARKING, "خطأ اللف المتأخر في الرجوع", "reverse parking: turning too late", "reverse_bay"),
        Idea(VideoKind.PARKING, "خطأ الرجوع المبكر في الموازي", "parallel parking: reversing too early", "parallel"),
        Idea(VideoKind.PARKING, "موقف ضيق بين سيارتين", "a tight bay between two cars", "reverse_bay"),
        Idea(VideoKind.PARKING, "ركن موازي في شارع مزدحم", "parallel parking on a busy street", "parallel"),
        Idea(VideoKind.PARKING, "الدخول للأمام بدون احتكاك", "forward parking without scraping", "forward_bay"),
    )

    fun of(kind: VideoKind): List<Idea> = when (kind) {
        VideoKind.COMEDY -> COMEDY
        VideoKind.MONEY -> MONEY
        VideoKind.PARKING -> PARKING
    }

    fun random(kind: VideoKind, seed: Long = System.nanoTime()): Idea = of(kind).let { it[java.util.Random(seed).nextInt(it.size)] }

    /** Script for a topic. [option] is the scene / template / method ("auto" = guess from the topic). */
    fun generate(kind: VideoKind, topic: String, lang: String, option: String = "auto", variant: Int = 0, handle: String? = null, narrate: Boolean = true): JSONObject = when (kind) {
        VideoKind.COMEDY -> ComedyGenerator.generate(topic, lang, option, null, variant, handle)
        VideoKind.MONEY -> MoneyGenerator.generate(topic, lang, option, variant, handle, narrate)
        VideoKind.PARKING -> ParkingGenerator.generate(topic, lang, option, "auto", variant, handle)
    }

    fun options(kind: VideoKind): List<String> = listOf("auto") + when (kind) {
        VideoKind.COMEDY -> ComedyGenerator.SCENES
        VideoKind.MONEY -> MoneyGenerator.TEMPLATES
        VideoKind.PARKING -> ParkingGenerator.METHODS
    }

    /** Text to paste when posting (the skills' caption formulas, with their honesty/safety lines). */
    fun postCaption(kind: VideoKind, topic: String, lang: String): String {
        val ar = lang == "ar"
        return when (kind) {
            VideoKind.COMEDY -> if (ar) "😂 $topic... من يعرف شخصًا هكذا؟ اكتب منشنًا له!\nتابع للجزء الثاني 👀\n#كوميديا #ضحك #ستيك_مان #شورتس"
            else "😂 $topic... tag someone who does this!\nFollow for part 2 👀\n#comedy #stickman #funny #shorts"
            VideoKind.MONEY -> if (ar) "💰 $topic\nأيهما أنت؟ اكتب في التعليقات 👇\nليست نصيحة مالية، مجرد عادات.\n#المال #ادخار #عادات_مالية #شورتس"
            else "💰 $topic\nWhich one are you? Tell me below 👇\nNot financial advice. Just habits.\n#money #saving #moneyhabits #shorts"
            VideoKind.PARKING -> if (ar) "🅿️ هل تستطيع الركن أفضل؟ $topic\nالتزم دائمًا بقوانين المرور المحلية وتحقق من المرايا.\n#نصائح_القيادة #ركن_السيارة #تعليم_القيادة #شورتس"
            else "🅿️ Can you park it better? $topic\nAlways follow your local road rules and check mirrors.\n#parkingtips #drivingtips #learntodrive #shorts"
        }
    }
}
