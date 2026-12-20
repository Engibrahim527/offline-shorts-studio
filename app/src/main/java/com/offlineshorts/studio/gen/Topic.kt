package com.offlineshorts.studio.gen

import com.offlineshorts.studio.core.isRtl
import java.util.Random

/** Helpers to read a free-text topic offline (Arabic or English) without any AI model. */
object Topic {
    private val diacritics = Regex("[\\u064B-\\u0652\\u0640]")

    /** Lower-case, no Arabic diacritics/tatweel, unified alef / ya / ta marbuta. */
    fun norm(s: String): String = s.lowercase()
        .replace(diacritics, "")
        .replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا')
        .replace('ى', 'ي').replace('ة', 'ه')
        .trim()

    fun hasAny(topic: String, words: Collection<String>): Boolean {
        val t = " " + norm(topic) + " "
        return words.any { w -> t.contains(norm(w)) }
    }

    /** Picks the language of the content: Arabic if the topic is written in Arabic. */
    fun langOf(topic: String, fallback: String): String = when {
        topic.isBlank() -> fallback
        isRtl(topic) -> "ar"
        else -> "en"
    }

    /** A short noun phrase (max [maxWords] words) that fits in an 8-word caption line. */
    fun short(topic: String, maxWords: Int = 3): String {
        val clean = topic.replace(Regex("[\"“”'«»*^_~؟?!.,،]"), " ").trim()
        val words = clean.split(Regex("\\s+")).filter { it.isNotEmpty() }
        val out = words.take(maxWords).toMutableList()
        while (out.size > 1 && norm(out.last()) in STOP) out.removeAt(out.size - 1)
        return out.joinToString(" ")
    }

    private val STOP = setOf("من", "في", "علي", "على", "الي", "إلى", "عن", "مع", "و", "او", "ام", "ثم", "لـ", "ل", "اجل",
        "for", "of", "the", "a", "an", "to", "with", "and", "or", "vs", "in", "on", "at", "my", "your", "by").map { norm(it) }.toSet()

    /** Deterministic randomness per topic + variation, so "regenerate" gives a new version. */
    fun rng(topic: String, variant: Int): Random = Random(norm(topic).hashCode().toLong() * 31 + variant * 7919L)

    fun <T> Random.pick(list: List<T>): T = list[nextInt(list.size)]
}
