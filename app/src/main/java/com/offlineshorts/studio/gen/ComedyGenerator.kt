package com.offlineshorts.studio.gen

import com.offlineshorts.studio.gen.Topic.pick
import org.json.JSONArray
import org.json.JSONObject

/**
 * Offline comedy-skit writer. It follows the skill's script formula (hook → twist → push → flip,
 * 4-6 lines, 8 words or fewer, one *keyword* per line) with 12 premise patterns written in Arabic
 * and English, and fits any topic into them. The result is the skill's skit JSON.
 */
object ComedyGenerator {

    /** One line of a premise. who: 0 = the "sensible" character (A), 1 = the absurd one (B). */
    private class Ln(
        val who: Int, val say: String, val face: String, val pose: String, val shot: String,
        val mark: String? = null, val reactAll: String? = null, val react: Triple<String?, String?, String?>? = null,
        val sfx: String? = null, val after: String? = null, val shake: Boolean = false, val flash: Boolean = false, val pause: Double? = null,
    )

    private class Premise(val id: String, val en: (String) -> List<Ln>, val ar: (String) -> List<Ln>, val fits: Set<String> = emptySet(), val cast: String? = null)

    /** Wraps every word of the topic in stars so the whole topic is highlighted. */
    private fun st(t: String, tail: String = "") = t.split(" ").filter { it.isNotEmpty() }.joinToString(" ") { "*$it*" } + tail

    private val R_SHOCK = Triple<String?, String?, String?>("shock", "up", "!")
    private val R_FACEPALM = Triple<String?, String?, String?>("shock", "facepalm", "!")
    private val R_SWEAT = Triple<String?, String?, String?>("sad", null, "sweat")
    private val R_HAPPY = Triple<String?, String?, String?>("happy", "up", "sparkle")

    private val PREMISES = listOf(
        Premise("wrong_reason", en = { t ->
            listOf(
                Ln(0, "You did all this for ${st(t, "?!")}", "angry", "point", "wide", sfx = "boom", react = R_SWEAT),
                Ln(1, "$t is *better* than you think.", "smug", "shrug", "close"),
                Ln(0, "That is not a *reason!*", "angry", "hips", "close", mark = "anger"),
                Ln(1, "Five stars, sir. *Five.*", "happy", "wave", "medium", mark = "sparkle", reactAll = "think"),
                Ln(0, "Okay... where do I *sign up?*", "shock", "think", "close", sfx = "boing", after = "drum", shake = true, flash = true, react = R_SHOCK),
            )
        }, ar = { t ->
            listOf(
                Ln(0, "فعلت كل هذا من أجل ${st(t, "؟!")}", "angry", "point", "wide", sfx = "boom", react = R_SWEAT),
                Ln(1, "$t *أفضل* مما تتخيل.", "smug", "shrug", "close"),
                Ln(0, "هذا ليس *سببًا!*", "angry", "hips", "close", mark = "anger"),
                Ln(1, "خمس نجوم يا سيدي. *خمس.*", "happy", "wave", "medium", mark = "sparkle", reactAll = "think"),
                Ln(0, "حسنًا... أين *أشترك؟*", "shock", "think", "close", sfx = "boing", after = "drum", shake = true, flash = true, react = R_SHOCK),
            )
        }, fits = setOf("jail", "office", "park")),

        Premise("too_honest", en = { t ->
            listOf(
                Ln(0, "So, why do you love ${st(t, "?")}", "normal", "idle", "wide", reactAll = "smug"),
                Ln(1, "Honestly? I *don't.*", "smug", "shrug", "close"),
                Ln(0, "Then why are you *here?*", "shock", "up", "close", mark = "!"),
                Ln(1, "The chairs here are *comfy.*", "happy", "hips", "medium", mark = "sparkle"),
                Ln(0, "...Fair. You're *hired.*", "think", "think", "close", sfx = "boing", after = "drum", shake = true, react = R_SHOCK),
            )
        }, ar = { t ->
            listOf(
                Ln(0, "إذن، لماذا تحب ${st(t, "؟")}", "normal", "idle", "wide", reactAll = "smug"),
                Ln(1, "بصراحة؟ *لا* أحبه أبدًا.", "smug", "shrug", "close"),
                Ln(0, "إذن لماذا أنت *هنا؟*", "shock", "up", "close", mark = "!"),
                Ln(1, "الكراسي هنا *مريحة.*", "happy", "hips", "medium", mark = "sparkle"),
                Ln(0, "...معك حق. أنت *مقبول.*", "think", "think", "close", sfx = "boing", after = "drum", shake = true, react = R_SHOCK),
            )
        }, fits = setOf("office")),

        Premise("literal", en = { t ->
            listOf(
                Ln(0, "Take ${st(t)} seriously, okay?", "angry", "point", "wide", react = R_SWEAT),
                Ln(1, "Done. I took it *home.*", "happy", "wave", "close", mark = "sparkle"),
                Ln(0, "Not *literally!*", "shock", "facepalm", "close", mark = "!", sfx = "boing"),
                Ln(1, "It's sleeping in my *bed.*", "smug", "shrug", "medium"),
                Ln(0, "...Does it *snore?*", "think", "think", "close", after = "drum", shake = true, react = R_HAPPY),
            )
        }, ar = { t ->
            listOf(
                Ln(0, "خذ ${st(t)} بجدية، اتفقنا؟", "angry", "point", "wide", react = R_SWEAT),
                Ln(1, "تم. أخذته إلى *البيت.*", "happy", "wave", "close", mark = "sparkle"),
                Ln(0, "ليس *حرفيًا!*", "shock", "facepalm", "close", mark = "!", sfx = "boing"),
                Ln(1, "إنه نائم في *سريري.*", "smug", "shrug", "medium"),
                Ln(0, "...وهل *يشخر؟*", "think", "think", "close", after = "drum", shake = true, react = R_HAPPY),
            )
        }, fits = setOf("home", "office", "plain")),

        Premise("role_swap", en = { t ->
            listOf(
                Ln(0, "I need advice about ${st(t, ".")}", "sad", "shrug", "wide", reactAll = "smug"),
                Ln(1, "You? Asking *me?*", "shock", "up", "close", mark = "?"),
                Ln(0, "You're the *expert* here.", "think", "think", "medium"),
                Ln(1, "Step one: *panic.*", "smug", "hips", "close", mark = "sparkle"),
                Ln(0, "...I'm already *great* at that.", "happy", "up", "close", sfx = "boing", after = "drum", shake = true, react = R_SHOCK),
            )
        }, ar = { t ->
            listOf(
                Ln(0, "أحتاج نصيحتك في ${st(t, ".")}", "sad", "shrug", "wide", reactAll = "smug"),
                Ln(1, "أنت؟ تسألني *أنا؟*", "shock", "up", "close", mark = "?"),
                Ln(0, "أنت *الخبير* هنا.", "think", "think", "medium"),
                Ln(1, "الخطوة الأولى: *الذعر.*", "smug", "hips", "close", mark = "sparkle"),
                Ln(0, "...أنا *محترف* في هذه.", "happy", "up", "close", sfx = "boing", after = "drum", shake = true, react = R_SHOCK),
            )
        }, fits = setOf("jail", "office")),

        Premise("bad_math", en = { t ->
            listOf(
                Ln(0, "I quit ${st(t)} forever!", "happy", "wave", "wide", sfx = "ding"),
                Ln(1, "Nice! Since *when?*", "normal", "point", "close"),
                Ln(0, "Since *breakfast.*", "smug", "hips", "close", mark = "sparkle"),
                Ln(1, "It is *nine* in the morning.", "think", "think", "medium", mark = "?"),
                Ln(0, "Best *two hours* of my life.", "happy", "up", "close", after = "drum", shake = true, react = R_FACEPALM),
            )
        }, ar = { t ->
            listOf(
                Ln(0, "تركت ${st(t)} للأبد!", "happy", "wave", "wide", sfx = "ding"),
                Ln(1, "رائع! منذ *متى؟*", "normal", "point", "close"),
                Ln(0, "منذ *الفطور.*", "smug", "hips", "close", mark = "sparkle"),
                Ln(1, "الساعة الآن *التاسعة* صباحًا.", "think", "think", "medium", mark = "?"),
                Ln(0, "أفضل *ساعتين* في حياتي.", "happy", "up", "close", after = "drum", shake = true, react = R_FACEPALM),
            )
        }, fits = setOf("park", "home")),

        Premise("same_problem", en = { t ->
            listOf(
                Ln(0, "I need help with ${st(t, ".")}", "normal", "idle", "wide", reactAll = "smug"),
                Ln(1, "Give me *three* reasons.", "smug", "hips", "close"),
                Ln(0, "Time. Money. And my *sanity.*", "sad", "shrug", "medium", mark = "sweat"),
                Ln(1, "Those are *my* reasons too!", "sad", "facepalm", "close", sfx = "boing", shake = true, react = Triple("shock", null, "?")),
                Ln(0, "So we are *both* doomed?", "shock", "up", "wide", after = "drum", react = Triple("sad", "shrug", "sweat")),
            )
        }, ar = { t ->
            listOf(
                Ln(0, "أحتاج مساعدة في ${st(t, ".")}", "normal", "idle", "wide", reactAll = "smug"),
                Ln(1, "أعطني *ثلاثة* أسباب.", "smug", "hips", "close"),
                Ln(0, "الوقت. المال. *وأعصابي.*", "sad", "shrug", "medium", mark = "sweat"),
                Ln(1, "هذه *أسبابي* أنا أيضًا!", "sad", "facepalm", "close", sfx = "boing", shake = true, react = Triple("shock", null, "?")),
                Ln(0, "يعني كلانا *ضائع؟*", "shock", "up", "wide", after = "drum", react = Triple("sad", "shrug", "sweat")),
            )
        }, fits = setOf("office", "park")),

        Premise("overreaction", en = { t ->
            listOf(
                Ln(0, "Emergency! It's about ${st(t, "!")}", "scared", "up", "wide", sfx = "boom", reactAll = "shock"),
                Ln(1, "Calm down. What *happened?*", "normal", "point", "close"),
                Ln(0, "It came back *again.*", "sad", "shrug", "close", mark = "sweat"),
                Ln(1, "Call *everyone.* Now!", "shock", "up", "medium", mark = "!", reactAll = "scared"),
                Ln(0, "I already called my *mom.*", "smug", "hips", "close", after = "drum", shake = true, react = R_FACEPALM),
            )
        }, ar = { t ->
            listOf(
                Ln(0, "طوارئ! المشكلة في ${st(t, "!")}", "scared", "up", "wide", sfx = "boom", reactAll = "shock"),
                Ln(1, "اهدأ. ماذا *حدث؟*", "normal", "point", "close"),
                Ln(0, "لقد عادت *من جديد.*", "sad", "shrug", "close", mark = "sweat"),
                Ln(1, "اتصل *بالجميع.* الآن!", "shock", "up", "medium", mark = "!", reactAll = "scared"),
                Ln(0, "اتصلت *بأمي* بالفعل.", "smug", "hips", "close", after = "drum", shake = true, react = R_FACEPALM),
            )
        }, fits = setOf("home", "plain")),

        Premise("excuses", en = { t ->
            listOf(
                Ln(0, "Why haven't you started ${st(t, "?")}", "angry", "point", "wide", react = R_SWEAT),
                Ln(1, "My dog ate my *motivation.*", "sad", "shrug", "close"),
                Ln(0, "You don't have a *dog.*", "angry", "hips", "close", mark = "anger"),
                Ln(1, "He ate the *dog* too.", "smug", "shrug", "medium", mark = "sparkle", reactAll = "think"),
                Ln(0, "...That's a *hungry* dog.", "think", "think", "close", sfx = "boing", after = "drum", shake = true, react = R_HAPPY),
            )
        }, ar = { t ->
            listOf(
                Ln(0, "لماذا لم تبدأ ${st(t)} بعد؟", "angry", "point", "wide", react = R_SWEAT),
                Ln(1, "قطتي أكلت *حماسي.*", "sad", "shrug", "close"),
                Ln(0, "ليس لديك *قطة!*", "angry", "hips", "close", mark = "anger"),
                Ln(1, "أكلت *القطة* أيضًا.", "smug", "shrug", "medium", mark = "sparkle", reactAll = "think"),
                Ln(0, "...يا لها من قطة *جائعة.*", "think", "think", "close", sfx = "boing", after = "drum", shake = true, react = R_HAPPY),
            )
        }, fits = setOf("home", "office")),

        Premise("expert_fail", en = { t ->
            listOf(
                Ln(1, "Doctor, ${st(t)} is ruining me!", "sad", "shrug", "wide", reactAll = "think"),
                Ln(0, "Easy. Do it *less.*", "smug", "point", "close"),
                Ln(1, "That's your *advice?*", "angry", "hips", "close", mark = "anger"),
                Ln(0, "Fine. Do it *more.*", "happy", "shrug", "medium", mark = "sparkle", reactAll = "shock"),
                Ln(0, "That's *two hundred* dollars, please.", "smug", "hips", "close", sfx = "boing", after = "drum", shake = true, react = R_FACEPALM),
            )
        }, ar = { t ->
            listOf(
                Ln(1, "يا دكتور، ${st(t)} يتعبني!", "sad", "shrug", "wide", reactAll = "think"),
                Ln(0, "سهلة. قلّل *منه.*", "smug", "point", "close"),
                Ln(1, "هذه هي *نصيحتك؟*", "angry", "hips", "close", mark = "anger"),
                Ln(0, "حسنًا. زِد *منه.*", "happy", "shrug", "medium", mark = "sparkle", reactAll = "shock"),
                Ln(0, "الحساب *مئتا* دولار من فضلك.", "smug", "hips", "close", sfx = "boing", after = "drum", shake = true, react = R_FACEPALM),
            )
        }, fits = setOf("plain"), cast = "doctor"),

        Premise("kid_logic", en = { t ->
            listOf(
                Ln(1, "Dad, why is ${st(t)} so hard?", "sad", "shrug", "wide", reactAll = "think"),
                Ln(0, "Because life is *complicated.*", "think", "think", "close"),
                Ln(1, "Then let's make it *simple.*", "happy", "up", "close", mark = "sparkle"),
                Ln(0, "*How?*", "shock", "point", "medium", mark = "?"),
                Ln(1, "Ask *Grandma.* She knows everything.", "smug", "hips", "close", after = "drum", shake = true, react = R_FACEPALM),
            )
        }, ar = { t ->
            listOf(
                Ln(1, "أبي، لماذا ${st(t)} بهذه الصعوبة؟", "sad", "shrug", "wide", reactAll = "think"),
                Ln(0, "لأن الحياة *معقدة* يا بني.", "think", "think", "close"),
                Ln(1, "إذن لنجعلها *بسيطة.*", "happy", "up", "close", mark = "sparkle"),
                Ln(0, "*كيف؟*", "shock", "point", "medium", mark = "?"),
                Ln(1, "اسأل *جدتي.* هي تعرف كل شيء.", "smug", "hips", "close", after = "drum", shake = true, react = R_FACEPALM),
            )
        }, fits = setOf("home"), cast = "kid"),

        Premise("loophole", en = { t ->
            listOf(
                Ln(0, "No ${st(t)} in here!", "angry", "point", "wide", sfx = "boom", react = R_SWEAT),
                Ln(1, "Okay. I'll do it *outside.*", "smug", "shrug", "close"),
                Ln(0, "You're standing *outside* now?", "shock", "up", "close", mark = "?"),
                Ln(1, "My *feet* are outside.", "happy", "wave", "medium", mark = "sparkle", reactAll = "think"),
                Ln(0, "...Technically, he's *right.*", "think", "think", "close", sfx = "boing", after = "drum", shake = true, react = R_HAPPY),
            )
        }, ar = { t ->
            listOf(
                Ln(0, "ممنوع ${st(t)} هنا!", "angry", "point", "wide", sfx = "boom", react = R_SWEAT),
                Ln(1, "حسنًا. سأفعلها في *الخارج.*", "smug", "shrug", "close"),
                Ln(0, "وهل أنت في الخارج *الآن؟*", "shock", "up", "close", mark = "?"),
                Ln(1, "*قدماي* في الخارج.", "happy", "wave", "medium", mark = "sparkle", reactAll = "think"),
                Ln(0, "...قانونيًا، *معه حق.*", "think", "think", "close", sfx = "boing", after = "drum", shake = true, react = R_HAPPY),
            )
        }, fits = setOf("jail", "office")),

        Premise("time_skip", en = { t ->
            listOf(
                Ln(0, "This time, ${st(t)} will be perfect.", "happy", "wave", "wide", sfx = "ding"),
                Ln(1, "You *promise?*", "think", "point", "close"),
                Ln(0, "One hundred *percent.*", "smug", "hips", "close", mark = "sparkle"),
                Ln(1, "It's been *five minutes.*", "think", "think", "medium", mark = "?", pause = 0.6),
                Ln(0, "Plan B: *pretend* it worked.", "happy", "up", "close", after = "drum", shake = true, react = R_FACEPALM),
            )
        }, ar = { t ->
            listOf(
                Ln(0, "هذه المرة، ${st(t)} بلا أي أخطاء.", "happy", "wave", "wide", sfx = "ding"),
                Ln(1, "*تعدني؟*", "think", "point", "close"),
                Ln(0, "مئة *بالمئة.*", "smug", "hips", "close", mark = "sparkle"),
                Ln(1, "مرّت *خمس دقائق* فقط...", "think", "think", "medium", mark = "?", pause = 0.6),
                Ln(0, "الخطة ب: *نتظاهر* أنها نجحت.", "happy", "up", "close", after = "drum", shake = true, react = R_FACEPALM),
            )
        }, fits = setOf("park", "home", "plain")),
    )

    val premiseIds: List<String> get() = PREMISES.map { it.id }
    val SCENES = listOf("jail", "office", "home", "park", "plain")

    private val SCENE_WORDS = mapOf(
        "jail" to listOf("سجن", "شرط", "حرامي", "لص", "قانون", "محكم", "jail", "prison", "police", "thief", "cop", "law", "court"),
        "office" to listOf("عمل", "وظيف", "مدير", "راتب", "اجتماع", "شرك", "مقابل", "دوام", "زميل", "work", "job", "boss", "salary", "meeting", "office", "interview", "monday", "raise", "deadline"),
        "home" to listOf("بيت", "منزل", "ام ", "اب ", "ابن", "واجب", "مدرس", "امتحان", "دراس", "نوم", "اطفال", "منبه", "home", "mom", "dad", "kid", "homework", "school", "exam", "study", "sleep", "chores", "alarm", "family"),
        "park" to listOf("رياض", "جيم", "رجيم", "دايت", "صديق", "حب", "زواج", "جري", "مشي", "نادي", "gym", "diet", "sport", "friend", "date", "running", "weekend", "fitness", "walk"),
    )
    private val DOCTOR_WORDS = listOf("طبيب", "دكتور", "مستشف", "صح", "دواء", "مرض", "doctor", "hospital", "health", "medicine", "sick", "dentist")
    private val CHEF_WORDS = listOf("طبخ", "اكل", "مطعم", "طعام", "وصف", "مطبخ", "cook", "food", "restaurant", "chef", "recipe", "kitchen", "pizza")

    fun detectScene(topic: String): String {
        for ((scene, words) in SCENE_WORDS) if (Topic.hasAny(topic, words)) return scene
        return "auto"
    }

    /**
     * @param scene "auto" or one of [SCENES]. @param premise null = pick one that fits.
     * @param variant changes the choice so "regenerate" gives a different script.
     */
    fun generate(topic: String, lang: String, scene: String = "auto", premise: String? = null, variant: Int = 0, handle: String? = null): JSONObject {
        val rng = Topic.rng(topic, variant)
        val t = Topic.short(topic).ifEmpty { if (lang == "ar") "الحياة" else "life" }
        val doctor = Topic.hasAny(topic, DOCTOR_WORDS)
        val chef = Topic.hasAny(topic, CHEF_WORDS)
        var sc = if (scene == "auto") detectScene(topic) else scene
        val pr: Premise = premise?.let { id -> PREMISES.firstOrNull { it.id == id } } ?: run {
            val pool = when {
                doctor && sc == "auto" -> PREMISES.filter { it.id == "expert_fail" } + PREMISES.filter { it.cast == null }.shuffled(rng).take(2)
                sc == "auto" -> PREMISES
                else -> PREMISES.filter { sc in it.fits }.ifEmpty { PREMISES.filter { it.cast == null } }
            }
            pool[(rng.nextInt(pool.size) + variant) % pool.size]
        }
        if (sc == "auto") sc = when (pr.cast) {
            "doctor" -> "plain"
            "kid" -> "home"
            else -> pr.fits.toList().ifEmpty { listOf("plain") }.let { rng.pick(it) }
        }
        val lines = if (lang == "ar") pr.ar(t) else pr.en(t)
        val cast = castFor(sc, pr.cast ?: if (doctor) "doctor" else if (chef) "chef" else null, rng)

        val j = JSONObject()
        j.put("title", if (lang == "ar") "سكتش: $t" else "Skit: $t")
        j.put("lang", lang)
        j.put("scene", sc)
        if (sc == "jail" && pr.id == "wrong_reason") j.put("props", JSONArray().put("hole"))
        if (sc == "jail" && pr.id == "loophole") j.put("sign", if (lang == "ar") "ممنوع $t" else "NO $t")
        handle?.takeIf { it.isNotBlank() }?.let { j.put("handle", it) }
        j.put("end_shot", "wide")
        j.put("tail", 1.3)
        val castJ = JSONObject()
        castJ.put("a", cast.first)
        castJ.put("b", cast.second)
        j.put("cast", castJ)
        val arr = JSONArray()
        for (l in lines) {
            val o = JSONObject()
            o.put("who", if (l.who == 0) "a" else "b")
            o.put("say", l.say)
            o.put("face", l.face)
            o.put("pose", l.pose)
            o.put("shot", l.shot)
            l.mark?.let { o.put("mark", it) }
            l.reactAll?.let { o.put("react", it) }
            l.react?.let { (f, p, m) ->
                val other = if (l.who == 0) "b" else "a"
                val r = JSONObject()
                f?.let { r.put("face", it) }
                p?.let { r.put("pose", it) }
                m?.let { r.put("mark", it) }
                o.put("react", JSONObject().put(other, r))
            }
            l.sfx?.let { o.put("sfx", it) }
            l.after?.let { o.put("after_sfx", it) }
            if (l.shake) o.put("shake", true)
            if (l.flash) o.put("flash", true)
            l.pause?.let { o.put("pause", it) }
            arr.put(o)
        }
        j.put("lines", arr)
        return j
    }

    private val SHIRTS = listOf("#e8413c", "#3b7dd8", "#3fa34d", "#8e5bd8", "#f0b429", "#ff8a1f", "#27a6a0")
    private val PANTS = listOf("#2b2d36", "#2f4f8f", "#3a3a44", "#2f5fb3")

    private fun castFor(scene: String, special: String?, rng: java.util.Random): Pair<JSONObject, JSONObject> {
        fun casual(shirt: String? = null) = JSONObject().put("outfit", "casual").put("shirt", shirt ?: rng.pick(SHIRTS)).put("pants", rng.pick(PANTS))
        val a: JSONObject
        val b: JSONObject
        when {
            special == "doctor" -> { a = JSONObject().put("outfit", "doctor"); b = casual() }
            special == "kid" -> {
                a = casual("#3b7dd8")
                b = casual("#f0b429").put("scale", 1.05).put("voice", JSONObject().put("cartoon", 1.35))
            }
            scene == "jail" -> { a = JSONObject().put("outfit", "police"); b = JSONObject().put("outfit", "prisoner") }
            scene == "office" -> { a = JSONObject().put("outfit", "suit"); b = casual("#3fa34d") }
            special == "chef" -> { a = JSONObject().put("outfit", "chef"); b = casual() }
            else -> {
                val s1 = rng.pick(SHIRTS)
                a = casual(s1)
                b = casual(SHIRTS.filter { it != s1 }.let { rng.pick(it) })
            }
        }
        return a to b
    }
}
