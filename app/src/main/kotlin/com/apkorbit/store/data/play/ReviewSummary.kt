package com.apkorbit.store.data.play

/**
 * "What people praise / complain about": the words that come up most in high-rated vs.
 * low-rated reviews. A simple frequency count, not AI: words (or two-word phrases) that appear
 * in at least two reviews, minus common filler words, ranked by how many reviews use them.
 */
object ReviewSummary {

    data class Summary(val praised: List<String>, val complaints: List<String>, val basedOn: Int)

    fun of(reviews: List<UserReview>, top: Int = 5): Summary? {
        if (reviews.size < 4) return null
        val good = reviews.filter { it.rating >= 4 }
        val bad = reviews.filter { it.rating in 1..2 }
        val praised = keywords(good, top)
        val complaints = keywords(bad, top)
        if (praised.isEmpty() && complaints.isEmpty()) return null
        return Summary(praised, complaints, reviews.size)
    }

    internal fun keywords(reviews: List<UserReview>, top: Int): List<String> {
        val counts = HashMap<String, Int>()
        reviews.forEach { r ->
            val words = tokens(r.title + " " + r.comment)
            val terms = (words + words.zipWithNext { a, b -> "$a $b" }).toSet() // once per review
            terms.forEach { counts[it] = (counts[it] ?: 0) + 1 }
        }
        val ranked = counts.filter { it.value >= 2 }.entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenByDescending { it.key.length })
            .map { it.key }
        // Prefer a phrase over its single words when both made the cut.
        val picked = mutableListOf<String>()
        for (term in ranked) {
            if (picked.size == top) break
            if (picked.any { it.contains(term) || term.contains(it) }) continue
            picked += term
        }
        return picked
    }

    private fun tokens(text: String): List<String> =
        text.lowercase()
            .replace(Regex("[^\\p{L}\\p{N}\\s]"), " ")
            .split(Regex("\\s+"))
            .map { it.removePrefix("ال").takeIf { w -> w.length > 2 } ?: it }
            .filter { it.length >= 3 && it !in STOP && it.toIntOrNull() == null }

    private val STOP = setOf(
        // English
        "the", "and", "for", "this", "that", "with", "you", "are", "was", "but", "not", "have", "has", "its", "it's",
        "app", "game", "very", "just", "all", "can", "get", "when", "they", "from", "your", "one", "out", "more",
        "would", "will", "there", "been", "really", "like", "even", "only", "also", "than", "what", "too", "much",
        "please", "time", "use", "good", "great", "best", "bad", "love", "nice", "don't", "cant", "can't", "dont",
        // Arabic
        "هذا", "هذه", "التطبيق", "تطبيق", "اللعبة", "لعبة", "جدا", "جداً", "على", "الى", "إلى", "من", "في", "عن", "مع",
        "لكن", "ولكن", "كان", "يكون", "شيء", "كل", "بعد", "قبل", "حتى", "انا", "أنا", "لا", "ما", "لم", "لن", "هو", "هي",
        "تطبيق", "رائع", "جميل", "ممتاز", "سيء", "حلو", "والله", "الله", "يعطيكم", "العافية", "شكرا", "شكراً",
    )
}
