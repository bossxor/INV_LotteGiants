package com.bossxor.lottegiants.data

import com.bossxor.lottegiants.domain.GameStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/** 라이브/상세/라인업이 같은 원본 요청과 이닝 캐시를 사용한다. */
internal data class RelayCoverage(val data: TextRelayData, val complete: Boolean, val verifiedInnings: Set<Int>)

internal class RelaySource(private val fetch: suspend (String, Int?) -> RelayResponse) {
    constructor(api: NaverSportsApi) : this(api::getRelay)
    private data class Key(val game: String, val inning: Int?, val generation: Long)
    private val flight = SingleFlight<Key, TextRelayData?>()
    private val generation = AtomicLong()
    private val innings = ConcurrentHashMap<String, ConcurrentHashMap<Int, List<TextRelayDto>>>()
    private val lastUsed = ConcurrentHashMap<String, Long>()
    private val cacheLock = Any()

    fun clear() = synchronized(cacheLock) { generation.incrementAndGet(); innings.clear(); lastUsed.clear() }

    suspend fun current(gameId: String): TextRelayData? = query(gameId, null, generation.get())

    private suspend fun query(game: String, inning: Int?, epoch: Long): TextRelayData? =
        flight.run(Key(game, inning, epoch)) { fetch(game, inning).result?.textRelayData }

    fun hasLineup(relay: TextRelayData): Boolean = listOfNotNull(relay.homeLineup, relay.awayLineup)
        .any { dto -> dto.batter.any { it.name.isNotBlank() } }

    suspend fun live(game: String, recoverFrom: Int? = null): TextRelayData? = collect(game, false, recoverFrom)?.data
    suspend fun full(game: String): TextRelayData? = fullWithCoverage(game)?.data
    suspend fun fullWithCoverage(game: String): RelayCoverage? = collect(game, true, null)
    suspend fun poll(game: String, status: GameStatus, lineupAnnounced: Boolean): TextRelayData? {
        if (status == GameStatus.BEFORE && lineupAnnounced) {
            current(game)?.takeIf { hasLineup(it) }?.let { return it }
        }
        return live(game)
    }

    private suspend fun collect(game: String, full: Boolean, recoverFrom: Int?): RelayCoverage? {
        val epoch = generation.get()
        val base = query(game, null, epoch) ?: return null
        val cache = synchronized(cacheLock) {
            if (epoch != generation.get()) throw CancellationException("중계 대상 변경")
            lastUsed[game] = System.nanoTime()
            while (lastUsed.size > 12) {
                val oldest = lastUsed.minByOrNull { it.value }?.key ?: break
                lastUsed.remove(oldest); innings.remove(oldest)
            }
            innings.getOrPut(game) { ConcurrentHashMap() }
        }
        // Some current responses contain only prior-inning items. Index by the actual inning
        // rather than duplicating that history under the current inning.
        base.textRelays.filter { it.inn in 0..base.inn }.groupBy { it.inn }.forEach { (inning, rows) ->
            if (inning == base.inn || inning == 0) cache[inning] = rows
            else cache.putIfAbsent(inning, rows)
        }
        val from = if (full) 1 else recoverFrom?.coerceIn(1, base.inn.coerceAtLeast(1)) ?: (base.inn - 1).coerceAtLeast(1)
        val checkedInnings = coroutineScope {
            val limit = Semaphore(3)
            (from until base.inn).filter { full || cache[it].isNullOrEmpty() }.map { inning -> async {
                limit.withPermit {
                    try {
                        val rows = query(game, inning, epoch)?.textRelays.orEmpty().filter { it.inn == inning }
                        if (rows.isNotEmpty()) { cache[inning] = rows; inning } else null
                    } catch (e: CancellationException) { throw e }
                    catch (_: Exception) { null } // historical unavailability can't suppress the current score
                }
            } }.awaitAll()
        }
        if (epoch != generation.get()) throw CancellationException("중계 대상 변경")
        val merged = cache.entries.filter { it.key in 0..base.inn }.sortedBy { it.key }.flatMap { it.value }
        val currentMissing = base.inn > 0 && cache[base.inn].isNullOrEmpty()
        return RelayCoverage(base.copy(textRelays = merged), complete = checkedInnings.none { it == null } && !currentMissing,
            verifiedInnings = checkedInnings.filterNotNull().toSet())
    }
}
