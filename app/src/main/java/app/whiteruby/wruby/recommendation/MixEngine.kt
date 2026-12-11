package app.whiteruby.wruby.recommendation

import app.whiteruby.wruby.data.Track
import kotlin.math.ln
import kotlin.random.Random

data class ListeningSignal(
    val trackId: String,
    val plays: Int = 0,
    val skips: Int = 0,
    val completedPlays: Int = 0,
    val lastPlayedAt: Long? = null
)

/**
 * A local, explainable ranking engine. It ranks online catalog metadata; it does not
 * search for, download, cache, or play local audio files.
 */
class MixEngine {
    fun buildMix(
        candidates: List<Track>,
        signals: List<ListeningSignal>,
        favoriteIds: Set<String>,
        limit: Int = 30,
        nowMs: Long = System.currentTimeMillis(),
        seed: Int = 0
    ): List<Track> {
        if (candidates.isEmpty() || limit <= 0) return emptyList()

        val signalByTrack = signals.associateBy { it.trackId }
        val artistCounts = signals.groupingBy { it.trackId }.eachCount()
        val affinityGenres = mutableMapOf<String, Double>()
        val affinityTags = mutableMapOf<String, Double>()
        val artistAffinity = mutableMapOf<String, Double>()

        signals.forEach { signal ->
            val track = candidates.firstOrNull { it.id == signal.trackId } ?: return@forEach
            val engagement = (signal.completedPlays * 1.0 + signal.plays * 0.35 - signal.skips * 0.8)
                .coerceAtLeast(0.0)
            track.genres.forEach { affinityGenres[it] = (affinityGenres[it] ?: 0.0) + engagement }
            track.tags.forEach { affinityTags[it] = (affinityTags[it] ?: 0.0) + engagement }
            track.artistId?.let { artistAffinity[it] = (artistAffinity[it] ?: 0.0) + engagement }
        }

        val maxAffinity = (affinityGenres.values + affinityTags.values + artistAffinity.values)
            .maxOrNull()?.coerceAtLeast(1.0) ?: 1.0
        val random = Random(seed)
        val ranked = candidates.distinctBy { it.id }.map { track ->
            val signal = signalByTrack[track.id]
            val completionRate = signal?.let {
                it.completedPlays.toDouble() / it.plays.coerceAtLeast(1)
            } ?: 0.0
            val skipRate = signal?.let {
                it.skips.toDouble() / (it.plays + it.skips).coerceAtLeast(1)
            } ?: 0.0
            val recencyHours = signal?.lastPlayedAt?.let {
                ((nowMs - it).coerceAtLeast(0L) / 3_600_000.0)
            }
            val recencyPenalty = recencyHours?.let { 1.0 / (1.0 + ln(1.0 + it)) } ?: 0.0
            val genreScore = track.genres.sumOf { affinityGenres[it] ?: 0.0 } / maxAffinity
            val tagScore = track.tags.sumOf { affinityTags[it] ?: 0.0 } / maxAffinity
            val artistScore = track.artistId?.let { (artistAffinity[it] ?: 0.0) / maxAffinity } ?: 0.0
            val favoriteBonus = if (track.id in favoriteIds) 0.28 else 0.0
            val historyPenalty = if (signal != null) 0.22 + recencyPenalty * 0.55 else 0.0
            val skipPenalty = skipRate * 0.65
            val exploration = random.nextDouble(0.0, 0.16)

            val score = (genreScore * 0.30) +
                (tagScore * 0.18) +
                (artistScore * 0.22) +
                (completionRate * 0.20) +
                favoriteBonus +
                exploration -
                historyPenalty -
                skipPenalty

            track to score
        }.sortedByDescending { it.second }

        val result = mutableListOf<Track>()
        val selectedArtistCounts = mutableMapOf<String, Int>()
        val remaining = ranked.toMutableList()

        while (remaining.isNotEmpty() && result.size < limit) {
            val next = remaining.maxByOrNull { (track, score) ->
                val artistCount = track.artistId?.let { selectedArtistCounts[it] ?: 0 } ?: 0
                score - artistCount * 0.24
            } ?: break
            remaining.remove(next)
            result += next.first
            next.first.artistId?.let { selectedArtistCounts[it] = (selectedArtistCounts[it] ?: 0) + 1 }
        }
        return result
    }
}
