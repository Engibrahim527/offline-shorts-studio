package com.offlineshorts.studio.gen

import com.offlineshorts.studio.gen.Topic.pick
import org.json.JSONArray
import org.json.JSONObject

/**
 * Offline money-mindset story writer. Following the skill: a split-screen "same pay, two habits"
 * story (street / houses) or a one-person lesson (plain), from a topic in Arabic or English.
 * The habit the topic names (phones, cars, coffee, subscriptions...) picks the props.
 * Never financial advice: no promised returns, no products, just habits.
 */
object MoneyGenerator {

    val TEMPLATES = listOf("street", "houses", "plain")

    /** What the "spender" buys, by topic keywords. */
    private class Habit(
        val id: String, val words: List<String>,
        val en: String, val ar: String,               // short noun for the tag: "NEW PHONE EVERY YEAR"
        val props1: Map<String, Any>, val props2: Map<String, Any>, val pose: String,
    )

    private val HABITS = listOf(
        Habit("phone", listOf("جوال", "هاتف", "موبايل", "ايفون", "phone", "iphone", "smartphone", "gadget"), "A NEW PHONE EVERY YEAR", "هاتف جديد كل سنة", mapOf("phone" to 1, "bags" to 1), mapOf("phone" to 1, "bags" to 2, "tv" to 1), "phone"),
        Habit("car", listOf("سياره", "سيارة", "عربيه", "car", "lease", "vehicle"), "A NEW CAR ON CREDIT", "سيارة جديدة بالتقسيط", mapOf("car" to 1), mapOf("car" to 1, "bills" to 3), "stand"),
        Habit("tv", listOf("تلفاز", "شاشه", "العاب", "بلايستيشن", "tv", "gaming", "console", "electronics"), "THE BIGGEST SCREEN", "أكبر شاشة في السوق", mapOf("tv" to 1), mapOf("tv" to 1, "bags" to 2), "stand"),
        Habit("shopping", listOf("تسوق", "ملابس", "ماركات", "خصوم", "عروض", "shopping", "clothes", "brand", "sale", "fashion"), "SHOPPING EVERY WEEKEND", "تسوق كل نهاية أسبوع", mapOf("bags" to 2), mapOf("bags" to 4), "carry"),
        Habit("food", listOf("قهوه", "مطاعم", "مطعم", "توصيل", "اكل", "coffee", "restaurant", "delivery", "takeout", "eating out", "food"), "EATING OUT EVERY DAY", "أكل المطاعم كل يوم", mapOf("bags" to 1), mapOf("bags" to 3, "bills" to 2), "carry"),
        Habit("subs", listOf("اشتراك", "اشتراكات", "subscription", "streaming", "apps", "membership"), "10 SUBSCRIPTIONS", "عشرة اشتراكات شهرية", mapOf("bills" to 2), mapOf("bills" to 5, "tv" to 1), "phone"),
        Habit("debt", listOf("دين", "ديون", "قرض", "قروض", "بطاقه", "ائتمان", "تقسيط", "debt", "loan", "credit card", "credit", "bnpl", "installment"), "BUY NOW, PAY LATER", "اشترِ الآن وادفع لاحقًا", mapOf("debt" to 0.4, "bags" to 1), mapOf("debt" to 1.0, "bills" to 3), "carry"),
        Habit("party", listOf("سهر", "حفلات", "سفر", "رحلات", "party", "nightlife", "vacation", "travel", "trips"), "PARTY EVERY WEEKEND", "سهر كل نهاية أسبوع", mapOf("bags" to 1), mapOf("bags" to 2), "dance"),
        Habit("lottery", listOf("يانصيب", "حظ", "ثراء سريع", "مراهن", "lottery", "gamble", "betting", "get rich", "quick money"), "WAITING TO GET LUCKY", "ينتظر ضربة حظ", mapOf("bills" to 1), mapOf("bills" to 3), "think"),
    )

    /** The habit of the "saver", for topics about saving. */
    private val SAVE_WORDS = listOf("ادخار", "توفير", "استثمار", "ميزانيه", "راتب", "save", "saving", "invest", "budget", "salary", "paycheck", "emergency", "habit")

    fun detectTemplate(topic: String): String = when {
        Topic.hasAny(topic, listOf("قاعده", "خطوات", "كيف", "طريقه", "rule", "how to", "steps", "tip", "first")) -> "plain"
        Topic.hasAny(topic, listOf("بيت", "منزل", "جيران", "جار", "house", "home", "neighbor", "neighbour")) -> "houses"
        else -> "auto"
    }

    private fun habitOf(topic: String, variant: Int): Habit =
        HABITS.firstOrNull { Topic.hasAny(topic, it.words) } ?: HABITS[(Topic.norm(topic).hashCode().mod(HABITS.size) + variant).mod(HABITS.size)]

    private class Txt(val lang: String) {
        val ar = lang == "ar"
        fun year(n: Int) = if (ar) "السنة $n" else "YEAR $n"
        fun month1() = if (ar) "الشهر 1" else "MONTH 1"
        fun payday() = if (ar) "يوم الراتب" else "PAYDAY"
        fun everyPayday() = if (ar) "كل يوم راتب" else "EVERY PAYDAY"
        fun step(n: Int) = if (ar) "الخطوة $n" else "STEP $n"
    }

    fun generate(topic: String, lang: String, template: String = "auto", variant: Int = 0, handle: String? = null, narrate: Boolean = true): JSONObject {
        val rng = Topic.rng(topic, variant)
        var tpl = if (template == "auto") detectTemplate(topic) else template
        if (tpl == "auto") tpl = listOf("street", "houses")[(rng.nextInt(2) + variant) % 2]
        val habit = habitOf(topic, variant)
        val t = Topic.short(topic, 4).ifEmpty { if (lang == "ar") "المال" else "money" }
        val j = when (tpl) {
            "plain" -> lesson(t, lang, habit, rng)
            "houses" -> houses(t, lang, habit, rng)
            else -> street(t, lang, habit, rng)
        }
        j.put("lang", lang)
        j.put("voice", if (narrate) "android" else "none")
        j.put("title_text", t)
        handle?.takeIf { it.isNotBlank() }?.let { j.put("handle", it) }
        if (!narrate) {
            val beats = j.getJSONArray("beats")
            for (i in 0 until beats.length()) beats.getJSONObject(i).remove("say")
        }
        return j
    }

    private fun o(vararg kv: Pair<String, Any?>): JSONObject = JSONObject().apply { for ((k, v) in kv) if (v != null) put(k, if (v is Map<*, *>) JSONObject(v) else if (v is List<*>) JSONArray(v) else v) }

    // ------------------------------------------------------------------ street: spender vs planter
    private fun street(t: String, lang: String, h: Habit, rng: java.util.Random): JSONObject {
        val x = Txt(lang)
        val ar = x.ar
        val (spendSign, plantSign, paysSign) = if (ar) Triple("صرفه", "زرعه", "صار يدفع") else Triple("SPENT IT", "PLANTED IT", "IT PAYS")
        val beats = JSONArray()
        beats.put(o(
            "dur" to 3.2, "label" to x.payday(), "tag" to (if (ar) h.ar else h.en),
            "quote" to (if (ar) "نفس الراتب.\nخطتان مختلفتان." else "Same paycheck.\nTwo different plans."),
            "lights" to mapOf("lamp" to 1, "spot" to 0.5, "moon" to 0.6),
            "left" to mapOf("flow" to "payday", "pose" to "give"), "right" to mapOf("flow" to "payday", "pose" to "give"),
            "quote_y" to 1420, "say" to (if (ar) "نفس الراتب، لكن خطتان مختلفتان تمامًا." else "Same paycheck. Two very different plans."),
        ))
        beats.put(o(
            "dur" to 3.6, "label" to x.year(1), "quote" to "", "crowd" to 4, "sfx" to listOf("whoosh"),
            "lights" to mapOf("lamp" to 1, "spot" to 0, "disco" to 1, "moon" to 0.6),
            "left" to mapOf("pose" to h.pose, "flow" to "spend", "sign" to spendSign, "props" to h.props1),
            "right" to mapOf("pose" to "plant", "flow" to "save", "sign" to plantSign, "props" to mapOf("tree" to 0.08)),
            "say" to (if (ar) "الأول يصرفه على $t. الثاني يزرع جزءًا منه." else "One spends it on $t. The other plants a part of it."),
        ))
        beats.put(o(
            "dur" to 3.4, "label" to x.year(3),
            "left" to mapOf("pose" to "dance", "flow" to "spend", "props" to h.props2),
            "right" to mapOf("pose" to "tend", "flow" to "save", "props" to mapOf("tree" to 0.35, "fruit" to 2)),
            "say" to (if (ar) "بعد ثلاث سنوات، الفرق صغير... لكنه يكبر." else "Three years later, the gap is small, but growing."),
        ))
        beats.put(o(
            "dur" to 3.6, "label" to x.year(5), "storm" to 1, "lightning" to true, "crowd" to 0, "sfx" to listOf("sad"),
            "lights" to mapOf("disco" to 0.15),
            "left" to mapOf("pose" to "sad", "flow" to "none", "props" to mapOf("debt" to 0.6, "bills" to 3)),
            "right" to mapOf("pose" to "stand", "flow" to "save", "props" to mapOf("tree" to 0.55, "fruit" to 5)),
            "say" to (if (ar) "ثم جاءت عاصفة. واحد غارق، والثاني مستعد." else "Then a storm hits. One is drowning. One is ready."),
        ))
        beats.put(o(
            "dur" to 3.6, "label" to x.year(10), "storm" to 0, "lights" to mapOf("disco" to 0, "lamp" to 1),
            "left" to mapOf("pose" to "beg"),
            "right" to mapOf("pose" to "give", "flow" to "harvest", "props" to mapOf("tree" to 0.8, "fruit" to 9, "pile" to 14), "at" to mapOf("tree" to -150, "pile" to 120)),
            "say" to (if (ar) "بعد عشر سنوات، الشجرة تعطي وحدها." else "Ten years in, the tree gives back on its own."),
        ))
        beats.put(o(
            "dur" to 4.6, "label" to x.year(20), "sfx" to listOf("sparkle"),
            "quote" to (if (ar) "اصرفه: *يختفي*.\nازرعه: ^يثمر^." else "Spend it: it's *gone*.\nPlant it: it ^pays^."),
            "left" to mapOf("pose" to "think", "sign" to ""),
            "right" to mapOf("x" to 560, "flow" to "harvest", "sign" to paysSign, "props" to mapOf("tree" to 1.0, "fruit" to 13, "pile" to 0, "bars" to 9, "hammock" to 1), "at" to mapOf("tree" to -260, "bars" to -130)),
            "say" to (if (ar) "اصرفه فيختفي، أو ازرعه فيثمر. القرار لك." else "Spend it and it's gone. Plant it and it pays. Your call."),
        ))
        return o("stage" to "street", "music" to rng.pick(listOf("calm", "hopeful")), "captions" to true,
            "cast" to mapOf("left" to mapOf("x" to 300, "face" to 1), "right" to mapOf("x" to 690, "face" to -1, "at" to mapOf("tree" to -150))),
            "beats" to beats)
    }

    // ------------------------------------------------------------------ houses: upgrades vs savings
    private fun houses(t: String, lang: String, h: Habit, rng: java.util.Random): JSONObject {
        val x = Txt(lang)
        val ar = x.ar
        val beats = JSONArray()
        val hl = if (ar) h.ar else h.en
        beats.put(o(
            "dur" to 3.0, "tag" to hl, "label" to x.month1(),
            "title" to (if (ar) listOf("نفس الراتب.", "*$t* أم ^الادخار^") else listOf("SAME PAY.", "*${t.uppercase()}* VS ^SAVINGS^")),
            "lights" to mapOf("spotL" to 1, "spotR" to 1),
            "left" to mapOf("flow" to "payday", "pose" to "give"), "right" to mapOf("flow" to "payday", "pose" to "give"),
            "say" to (if (ar) "جاران، ونفس الراتب بالضبط." else "Two neighbours. The exact same pay."),
        ))
        beats.put(o(
            "dur" to 3.4, "label" to x.year(1), "sfx" to listOf("whoosh"),
            "left" to mapOf("pose" to h.pose, "flow" to "spend", "sign" to (if (ar) "اشترِ الآن" else "BUY NOW"), "props" to h.props1),
            "right" to mapOf("pose" to "give", "flow" to "save", "sign" to (if (ar) "ادّخر أولًا" else "SAVE FIRST"), "props" to mapOf("jar" to 0.35)),
            "say" to (if (ar) "الأول يشتري أولًا. الثاني يدّخر أولًا." else "One buys first. The other saves first."),
        ))
        beats.put(o(
            "dur" to 3.4, "label" to x.year(2), "lights" to mapOf("disco" to 0.6),
            "left" to mapOf("pose" to "dance", "flow" to "spend", "sign" to "", "props" to h.props2 + mapOf("debt" to 0.35)),
            "right" to mapOf("pose" to "tend", "flow" to "save", "sign" to "", "props" to mapOf("jar" to 0.8)),
            "say" to (if (ar) "الترقيات تبدو رائعة... والأقساط أيضًا تكبر." else "The upgrades look great. So do the payments."),
        ))
        beats.put(o(
            "dur" to 3.6, "label" to x.year(4), "lights" to mapOf("disco" to 0), "sfx" to listOf("sad"),
            "left" to mapOf("pose" to "sad", "flow" to "none", "sign" to (if (ar) "ما زال يدفع" else "STILL PAYING"), "props" to mapOf("debt" to 1.0, "bills" to 4)),
            "right" to mapOf("pose" to "stand", "flow" to "save", "sign" to "", "props" to mapOf("jar" to 1.0, "pile" to 18)),
            "say" to (if (ar) "بعد أربع سنوات، واحد ما زال يدفع." else "Four years later, one is still paying."),
        ))
        beats.put(o(
            "dur" to 4.4, "label" to x.year(6), "sfx" to listOf("sparkle"),
            "quote" to (if (ar) "الأشياء *تقدم*.\nالمدخرات ^تكبر^." else "Stuff gets *old*.\nSavings ^grow^."),
            "left" to mapOf("pose" to "think", "sign" to ""),
            "right" to mapOf("pose" to "cheer", "flow" to "none", "sign" to (if (ar) "سدّد نفسه" else "PAID HIMSELF"), "props" to mapOf("jar" to 0.3, "pile" to 0, "bars" to 10)),
            "say" to (if (ar) "الأشياء تقدم، والمدخرات تكبر." else "Stuff gets old. Savings grow."),
        ))
        return o("stage" to "houses", "music" to rng.pick(listOf("hopeful", "calm")), "captions" to true,
            "cast" to mapOf(
                "left" to mapOf("x" to 300, "face" to 1, "at" to mapOf("tv" to -170, "debt" to -40, "bags" to 100, "bills" to -70, "car" to -170)),
                "right" to mapOf("x" to 700, "face" to 1, "at" to mapOf("jar" to 110, "pile" to 215, "bars" to 215))),
            "beats" to beats)
    }

    // ------------------------------------------------------------------ plain: one-person rule
    private fun lesson(t: String, lang: String, h: Habit, rng: java.util.Random): JSONObject {
        val x = Txt(lang)
        val ar = x.ar
        val pct = rng.pick(listOf(10, 15, 20))
        val beats = JSONArray()
        beats.put(o(
            "dur" to 3.0, "label" to x.everyPayday(), "tag" to t.uppercase(),
            "quote" to (if (ar) "قاعدة ^$pct٪^." else "The ^$pct%^ rule."),
            "lights" to mapOf("spot" to 1), "right" to mapOf("flow" to "payday", "pose" to "give"),
            "say" to (if (ar) "في $t، جرّب قاعدة $pct بالمئة مع كل راتب." else "For $t, try the $pct percent rule every payday."),
        ))
        beats.put(o(
            "dur" to 3.4, "label" to x.step(1), "sfx" to listOf("pop"),
            "quote" to (if (ar) "ادّخر *أولًا*، لا ما تبقّى." else "Save *first*, not what's left."),
            "right" to mapOf("flow" to "save", "pose" to "give", "rate" to 0.7, "sign" to (if (ar) "ادّخر أولًا" else "SAVE FIRST"), "props" to mapOf("jar" to 0.25)),
            "say" to (if (ar) "ادّخر أولًا، وليس ما يتبقى آخر الشهر." else "Save first, not what's left at the end of the month."),
        ))
        beats.put(o(
            "dur" to 3.4, "label" to x.step(2), "sfx" to listOf("pop"),
            "quote" to (if (ar) "قلّل *الكماليات*، لا الفرح." else "Trim the *extras*, not the joy."),
            "right" to mapOf("flow" to "save", "pose" to "think", "props" to mapOf("jar" to 0.5)),
            "say" to (if (ar) "خفّف قليلًا من ${h.ar}، ولا تحرم نفسك." else "Trim a little, don't cut everything."),
        ))
        beats.put(o(
            "dur" to 3.4, "label" to x.year(1),
            "quote" to (if (ar) "صغير، لكن كل شهر." else "Small, but every month."),
            "right" to mapOf("flow" to "save", "pose" to "tend", "props" to mapOf("jar" to 0.8)),
            "say" to (if (ar) "يبدو صغيرًا، لكنه يتكرر كل شهر." else "It looks small, but it happens every single month."),
        ))
        beats.put(o(
            "dur" to 3.4, "label" to x.year(3),
            "quote" to (if (ar) "الجرة امتلأت. استمر." else "The jar is full. Keep going."),
            "right" to mapOf("flow" to "save", "pose" to "give", "props" to mapOf("jar" to 1.0, "pile" to 22)),
            "say" to (if (ar) "السنة الثالثة. الجرة امتلأت، فاستمر." else "Year three. The jar is full, so keep going."),
        ))
        beats.put(o(
            "dur" to 4.2, "label" to x.year(5), "sfx" to listOf("sparkle"),
            "quote" to (if (ar) "ادفع ^لنفسك^ أولًا." else "Pay ^yourself^ first."),
            "right" to mapOf("flow" to "none", "pose" to "cheer", "sign" to (if (ar) "أنت في المستقبل" else "FUTURE YOU"), "props" to mapOf("jar" to 0.2, "pile" to 0, "bars" to 12)),
            "say" to (if (ar) "ادفع لنفسك أولًا. ستشكرك نفسك لاحقًا." else "Pay yourself first. Future you will thank you."),
        ))
        return o("stage" to "plain", "music" to "hopeful", "captions" to false,
            "cast" to mapOf("left" to mapOf("show" to false), "right" to mapOf("x" to 470, "face" to 1, "at" to mapOf("jar" to 170, "pile" to 300, "bars" to 300))),
            "beats" to beats)
    }
}
