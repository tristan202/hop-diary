package dk.hopdiary.data

/** The main list's filter. Style and country ignore case and spaces; empty parts (and null [buyAgain]) match everything. */
data class ListFilter(val style: String = "", val country: String = "", val flavor: String = "", val buyAgain: Boolean? = null,
    val occasion: String = "") {
    val active get() = this != ListFilter()

    fun matches(b: Beer) = same(b.style, style) && same(b.country, country) &&
        (flavor.isEmpty() || flavor in Flavors.parse(b.tags)) && (buyAgain == null || b.buyAgain == buyAgain) &&
        (occasion.isEmpty() || b.occasion == occasion)

    data class Options(val styles: List<String>, val countries: List<String>, val flavors: List<String>)

    companion object {
        private fun same(v: String, want: String) = want.isEmpty() || v.trim().equals(want.trim(), ignoreCase = true)

        /** What the list holds, for the filter menus: each style once (first spelling), countries, used flavors in [Flavors.KEYS] order. */
        fun options(list: List<Beer>): Options {
            fun distinct(f: (Beer) -> String) = list.map { f(it).trim() }.filter { it.isNotEmpty() }
                .distinctBy { it.lowercase() }.sortedBy { it.lowercase() }
            val used = list.flatMap { Flavors.parse(it.tags) }.toSet()
            return Options(distinct { it.style }, distinct { it.country }, Flavors.KEYS.filter { it in used })
        }
    }
}
