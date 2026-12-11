package app.whiteruby.wruby.recommendation

import app.whiteruby.wruby.data.CatalogSource
import app.whiteruby.wruby.data.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MixEngineTest {
    private fun track(id: String, artistId: String = "artist-$id") = Track(
        id = id,
        title = "Track $id",
        artist = "Artist $id",
        source = CatalogSource.OTHER,
        artistId = artistId,
        genres = setOf("electronic"),
        tags = setOf("energetic")
    )

    @Test
    fun emptyCandidatesReturnEmptyMix() {
        assertTrue(MixEngine().buildMix(emptyList(), emptyList(), emptySet()).isEmpty())
    }

    @Test
    fun mixDoesNotContainDuplicateTrackIds() {
        val candidates = listOf(track("a"), track("a"), track("b"))
        val result = MixEngine().buildMix(candidates, emptyList(), emptySet(), seed = 7)
        assertEquals(2, result.map { it.id }.distinct().size)
    }

    @Test
    fun mixRespectsRequestedLimit() {
        val candidates = (1..10).map { track(it.toString()) }
        val result = MixEngine().buildMix(candidates, emptyList(), emptySet(), limit = 3, seed = 1)
        assertEquals(3, result.size)
    }

    @Test
    fun favoriteTracksReceiveStableRankingBonus() {
        val candidates = listOf(track("a"), track("b"))
        val engine = MixEngine()
        val result = engine.buildMix(candidates, emptyList(), setOf("b"), seed = 10)
        assertEquals("b", result.first().id)
    }
    @Test
    fun sameSeedProducesSameOrder() {
        val candidates = (1..8).map { track(it.toString()) }
        val engine = MixEngine()
        val first = engine.buildMix(candidates, emptyList(), emptySet(), limit = 8, seed = 91)
        val second = engine.buildMix(candidates, emptyList(), emptySet(), limit = 8, seed = 91)
        assertEquals(first.map { it.id }, second.map { it.id })
    }

}
