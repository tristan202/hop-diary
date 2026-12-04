package dk.hopdiary.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CollectionStatsTest {
    private val beers = listOf(
        Beer(name = "A", brewery = "Mikkeller", country = "Danmark", date = "2019-05-01", rating = 4.5, abv = 4.6, count = 2),
        Beer(name = "B", brewery = "mikkeller", country = "Danmark", date = "2021-01-02", rating = 3.0, abv = 10.0),
        Beer(name = "C", brewery = "Orval", country = "Belgien", date = "2021-07-07", abv = 6.2, style = "Trappist"),
        Beer(name = "D", date = ""),
    )

    @Test fun totals() {
        val s = collectionStats(beers)
        assertEquals(4, s.beers)
        assertEquals(5, s.tastings)
        assertEquals(2, s.countries)
        assertEquals(2, s.breweries)
        assertEquals(3.75, s.avgRating!!, 1e-9)
    }

    @Test fun yearsHaveNoGaps() =
        assertEquals(listOf(Bar("2019", 1), Bar("2020", 0), Bar("2021", 2)), collectionStats(beers).perYear)

    @Test fun ratingsAndAbvBuckets() {
        val s = collectionStats(beers)
        assertEquals(listOf("½", "1", "1½", "2", "2½", "3", "3½", "4", "4½", "5"), s.ratings.map { it.label })
        assertEquals(listOf(0, 0, 0, 0, 0, 1, 0, 0, 1, 0), s.ratings.map { it.value })
        assertEquals(listOf(0, 1, 0, 1, 0, 0, 1), s.abv.map { it.value })
    }

    @Test fun topListsMergeCaseAndSortByCount() {
        val s = collectionStats(beers)
        assertEquals(listOf(Bar("Mikkeller", 2), Bar("Orval", 1)), s.topBreweries)
        assertEquals(listOf(Bar("Danmark", 2), Bar("Belgien", 1)), s.topCountries)
    }

    @Test fun empty() {
        val s = collectionStats(emptyList())
        assertEquals(0, s.beers)
        assertNull(s.avgRating)
        assertEquals(emptyList<Bar>(), s.perYear)
    }
}
