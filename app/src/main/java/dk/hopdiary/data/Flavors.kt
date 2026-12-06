package dk.hopdiary.data

/** The fixed flavor words. A tasting stores their keys comma-separated ("citrus,coffee"), never the translated word. Same as web/js/core/flavors.js. */
object Flavors {
    val KEYS = listOf("citrus", "tropical", "pine", "bitter", "caramel", "roast", "chocolate", "coffee",
        "vanilla", "sour", "berry", "spicy", "floral", "bready", "dry", "creamy")

    fun parse(s: String): List<String> = s.split(',').map { it.trim() }.filter { it.isNotEmpty() }

    /** On or off; keys this version does not know (from a newer one) are kept as they are. */
    fun toggle(s: String, key: String): String {
        val tags = parse(s)
        return (if (key in tags) tags - key else tags + key).joinToString(",")
    }
}

/** One tasting as the flavor stats see it. [buyAgain] null: not answered. */
data class Taste(val tags: String, val buyAgain: Boolean?, val rating: Double)
data class TagStat(val key: String, val count: Int, val avg: Double?)
data class FlavorStats(val tags: List<TagStat>, val yes: Int, val answers: Int)

/**
 * The [top] most used flavor words with how many tastings have them and their average rating (rated tastings only, else null),
 * and "would buy again": yes out of those who answered. Keys this version does not know are not counted.
 */
fun flavorStats(tastes: List<Taste>, top: Int = 8): FlavorStats {
    val tags = Flavors.KEYS.mapNotNull { key ->
        val with = tastes.filter { key in Flavors.parse(it.tags) }
        if (with.isEmpty()) return@mapNotNull null
        val rated = with.filter { it.rating > 0 }
        TagStat(key, with.size, if (rated.isEmpty()) null else rated.sumOf { it.rating } / rated.size)
    }.sortedWith(compareByDescending<TagStat> { it.count }.thenByDescending { it.avg ?: -1.0 }.thenBy { Flavors.KEYS.indexOf(it.key) })
    val answered = tastes.mapNotNull { it.buyAgain }
    return FlavorStats(tags.take(top), answered.count { it }, answered.size)
}
