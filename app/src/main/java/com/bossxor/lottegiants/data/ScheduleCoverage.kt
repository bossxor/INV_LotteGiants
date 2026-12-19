package com.bossxor.lottegiants.data

import com.bossxor.lottegiants.domain.MiniGame
import kotlinx.coroutines.CancellationException
import java.time.LocalDate

data class ScheduleCoverage(val games: List<MiniGame>, val unverifiedDates: Set<LocalDate>)

internal data class DaySchedule<T>(val date: LocalDate, val games: List<T>, val verified: Boolean)

/** A healthy empty official day is authoritative. Only consecutive failed dates hit backup. */
internal suspend fun <T> reconcileSchedule(
    official: List<DaySchedule<T>>,
    backup: suspend (LocalDate, LocalDate) -> Map<LocalDate, List<T>>,
): List<DaySchedule<T>> {
    val reconciled = official.toMutableList()
    var index = 0
    while (index < official.size) {
        if (official[index].verified) {
            index++
            continue
        }
        var last = index
        while (last + 1 < official.size && !official[last + 1].verified &&
            official[last + 1].date == official[last].date.plusDays(1)
        ) last++
        val covered = try {
            backup(official[index].date, official[last].date)
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            null
        }
        if (covered != null) for (slot in index..last) {
            val date = official[slot].date
            reconciled[slot] = DaySchedule(date, covered[date].orEmpty(), verified = true)
        }
        index = last + 1
    }
    return reconciled
}
