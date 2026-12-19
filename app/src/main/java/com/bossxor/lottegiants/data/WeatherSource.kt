package com.bossxor.lottegiants.data

import com.bossxor.lottegiants.domain.*
import java.util.concurrent.ConcurrentHashMap

internal class WeatherSource(private val fetch: suspend (Double, Double) -> OpenMeteoResponse) {
    constructor(weatherApi: WeatherApi) : this({ lat, lon -> weatherApi.current(lat, lon) })
    private val flight = SingleFlight<String, StadiumWeather>()
    private val cache = ConcurrentHashMap<String, Pair<Long, StadiumWeather>>()
    suspend fun get(
        stadium: String,
        fallbackTeamCode: String = LOTTE_TEAM_CODE,
    ): StadiumWeather {
        val coord = resolveStadiumCoord(stadium, teamHomeStadiumName(fallbackTeamCode))
        val cached = cache[coord.name]
        if (cached != null && System.nanoTime() - cached.first in 0 until 900_000_000_000L) return cached.second
        return flight.run(coord.name) {
            val res = fetch(coord.lat, coord.lon)
            val cur = checkNotNull(res.current) { "현재 구장 날씨가 없습니다." }
            val temperature = checkNotNull(cur.temperature_2m?.takeIf(Double::isFinite)) { "기온이 없습니다." }
            val code = checkNotNull(cur.weather_code) { "날씨 상태가 없습니다." }
            StadiumWeather(
                stadium = coord.name,
                temperatureC = temperature,
                weatherCode = code,
                precipProbability = cur.precipitation_probability,
                summary = weatherSummaryKo(code),
                updatedAt = cur.time.orEmpty(),
                fetchedAtMillis = System.currentTimeMillis(),
            ).also { cache[coord.name] = System.nanoTime() to it }
        }
    }

}
