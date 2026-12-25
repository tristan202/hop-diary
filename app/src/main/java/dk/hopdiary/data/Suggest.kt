package dk.hopdiary.data

/** Earlier entries offered while typing in the editor's text fields. */
object Suggest {
    /** Each value once (first spelling), sorted; empty ones left out. */
    fun distinct(values: List<String>) = values.map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }.sortedBy { it.lowercase() }

    /** Those of [known] that contain [typed], the ones starting with it first; none before typing or when it is already written. */
    fun match(known: List<String>, typed: String, max: Int = 6): List<String> {
        val q = typed.trim()
        if (q.isEmpty() || known.any { it.equals(q, ignoreCase = true) }) return emptyList()
        return known.filter { it.contains(q, ignoreCase = true) }.sortedBy { !it.startsWith(q, ignoreCase = true) }.take(max)
    }
}
