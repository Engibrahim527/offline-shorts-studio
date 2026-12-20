package com.offlineshorts.studio.gen

import org.json.JSONObject

/**
 * Offline parking-tutorial config writer. The engine plans the real car path itself, so the
 * topic only has to choose: the method, which mistake to show, the bay, the car colour, the
 * parked cars, and the title. Works for Arabic and English topics.
 */
object ParkingGenerator {

    val METHODS = listOf("reverse_bay", "forward_bay", "parallel")

    private val COLORS = mapOf(
        listOf("اصفر", "yellow") to "#f4c430",
        listOf("ازرق", "blue") to "#2f7de1",
        listOf("احمر", "red") to "#e03131",
        listOf("اخضر", "green") to "#2f9e44",
        listOf("ابيض", "white") to "#e9ecef",
        listOf("اسود", "black") to "#343a40",
        listOf("برتقالي", "orange") to "#f76707",
        listOf("بنفسجي", "purple") to "#7048e8",
        listOf("فضي", "رمادي", "silver", "grey", "gray") to "#adb5bd",
    )
    private val DEFAULT_COLORS = listOf("#f4c430", "#2f7de1", "#e03131", "#2f9e44", "#f76707", "#7048e8")

    fun detectMethod(topic: String): String? = when {
        Topic.hasAny(topic, listOf("موازي", "توازي", "جانبي", "بين سيارتين", "شارع", "parallel", "street", "curb", "kerb")) -> "parallel"
        Topic.hasAny(topic, listOf("امام", "للامام", "اماميه", "forward", "front", "nose in", "nose-in", "drive in")) -> "forward_bay"
        Topic.hasAny(topic, listOf("رجوع", "خلفي", "للخلف", "عكسي", "reverse", "backward", "back in", "back-in")) -> "reverse_bay"
        else -> null
    }

    fun generate(topic: String, lang: String, method: String = "auto", mistake: String = "auto", variant: Int = 0, handle: String? = null): JSONObject {
        val rng = Topic.rng(topic, variant)
        val m = if (method == "auto") detectMethod(topic) ?: METHODS[(rng.nextInt(3) + variant) % 3] else method
        val mk = when {
            mistake != "auto" -> mistake
            Topic.hasAny(topic, listOf("متاخر", "late")) -> "late"
            Topic.hasAny(topic, listOf("مبكر", "early")) -> "early"
            Topic.hasAny(topic, listOf("بدون خطا", "مباشر", "no mistake", "perfect only")) -> "none"
            else -> if ((rng.nextInt(2) + variant) % 2 == 0) "early" else "late"
        }
        val color = COLORS.entries.firstOrNull { Topic.hasAny(topic, it.key) }?.value ?: DEFAULT_COLORS[(rng.nextInt(DEFAULT_COLORS.size) + variant) % DEFAULT_COLORS.size]
        val j = JSONObject()
        j.put("title", topic.trim().ifEmpty { defaultTitle(m, lang) })
        j.put("lang", lang)
        j.put("method", m)
        if (m != "parallel") j.put("slot", 2 + rng.nextInt(3))
        j.put("car", color)
        if (mk == "none") j.put("wrong", false) else j.put("wrong", JSONObject().put("mistake", mk))
        if (Topic.hasAny(topic, listOf("ضيق", "صعب", "مزدحم", "tight", "narrow", "busy", "hard"))) {
            j.put("parked", org.json.JSONArray(listOf("#343a40", "#495057", "#212529", "#5c636a", "#343a40", "#212529", "#495057")))
        }
        j.put("seed", 1 + rng.nextInt(50))
        handle?.takeIf { it.isNotBlank() }?.let { j.put("handle", it) }
        return j
    }

    fun defaultTitle(method: String, lang: String): String = if (lang == "ar") when (method) {
        "parallel" -> "الركن الموازي في 3 حركات"
        "forward_bay" -> "الدخول للموقف للأمام"
        else -> "الركن بالرجوع داخل الموقف"
    } else when (method) {
        "parallel" -> "Parallel Parking in 3 Moves"
        "forward_bay" -> "Forward Bay Parking"
        else -> "Reverse Bay Parking"
    }
}
