package com.racepocket.app.data

import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

/** One race of a driver's season: how they finished, the points (race + sprint) and their championship place after it. */
data class DriverRaceLine(
    val race: Race,
    /** Race result: 1, 2… or null when not classified / did not take part (see [status]). */
    val position: Int?,
    /** "DNF", "DSQ", "DNS", "NC" when not classified; "" otherwise. Blank with null position = did not take part. */
    val status: String,
    val sprintPosition: Int?,
    val points: Double,
    val champPosition: Int?
)

/** One race of a team's season: both drivers' results, the team's points there and its place after it. */
data class TeamRaceLine(
    val race: Race,
    /** Driver code to result ("P3", "DNF"…), in finishing order. */
    val drivers: List<Pair<String, String>>,
    val points: Double,
    val champPosition: Int?
)

/**
 * Race-by-race view of a season, built from every race and sprint result (Jolpica).
 * The championship place after each round is worked out here from the points so far,
 * ties broken by number of wins, then 2nd places, and so on (the FIA rule).
 */
class SeasonProgress private constructor(
    private val races: List<Race>,
    private val results: Map<Int, List<ResultRow>>,
    private val sprints: Map<Int, List<ResultRow>>
) {
    private fun pts(r: ResultRow) = r.points.toDoubleOrNull() ?: 0.0

    /** Places after each round, keyed by round, for drivers ([team] false) or teams. */
    private fun places(team: Boolean): Map<Int, Map<String, Int>> {
        val total = HashMap<String, Double>()
        val finishes = HashMap<String, IntArray>() // finishes[id][p-1] = times finished in place p
        val out = HashMap<Int, Map<String, Int>>()
        for (race in races) {
            val rs = results[race.round].orEmpty()
            val ss = sprints[race.round].orEmpty()
            if (rs.isEmpty() && ss.isEmpty()) continue
            for (r in rs + ss) {
                val id = if (team) r.team.id else r.driver.id
                total[id] = (total[id] ?: 0.0) + pts(r)
            }
            for (r in rs) {
                val id = if (team) r.team.id else r.driver.id
                val p = r.position ?: continue
                val arr = finishes.getOrPut(id) { IntArray(30) }
                if (p in 1..30) arr[p - 1]++
            }
            val byFinishes = Comparator<String> { a, b ->
                val x = finishes[a] ?: IntArray(30)
                val y = finishes[b] ?: IntArray(30)
                (0 until 30).firstOrNull { x[it] != y[it] }?.let { y[it].compareTo(x[it]) } ?: 0
            }
            val order = total.keys.sortedWith(compareByDescending<String> { total[it] ?: 0.0 }.then(byFinishes))
            out[race.round] = order.withIndex().associate { (i, id) -> id to i + 1 }
        }
        return out
    }

    private val driverPlaces by lazy { places(team = false) }
    private val teamPlaces by lazy { places(team = true) }

    /** Rounds already raced (with a result), in order. */
    private val done get() = races.filter { results[it.round].orEmpty().isNotEmpty() || sprints[it.round].orEmpty().isNotEmpty() }

    fun driver(id: String): List<DriverRaceLine> = done.map { race ->
        val r = results[race.round].orEmpty().firstOrNull { it.driver.id == id }
        val s = sprints[race.round].orEmpty().firstOrNull { it.driver.id == id }
        DriverRaceLine(
            race = race,
            position = r?.takeIf { it.classified }?.position,
            status = r?.let { statusOf(it) } ?: "",
            sprintPosition = s?.takeIf { it.classified }?.position,
            points = (r?.let { pts(it) } ?: 0.0) + (s?.let { pts(it) } ?: 0.0),
            champPosition = driverPlaces[race.round]?.get(id)
        )
    }

    fun team(id: String): List<TeamRaceLine> = done.map { race ->
        val rs = results[race.round].orEmpty().filter { it.team.id == id }
        val ss = sprints[race.round].orEmpty().filter { it.team.id == id }
        TeamRaceLine(
            race = race,
            drivers = rs.sortedBy { it.position ?: 99 }.map { r -> r.driver.code to (r.takeIf { it.classified }?.position?.let { "P$it" } ?: statusOf(r)) },
            points = (rs + ss).sumOf { pts(it) },
            champPosition = teamPlaces[race.round]?.get(id)
        )
    }

    companion object {
        /** Short code for a result that is not a classified finish. */
        fun statusOf(r: ResultRow): String = when {
            r.classified -> ""
            r.posText == "D" || r.status.contains("disq", true) -> "DSQ"
            r.posText == "W" || r.status.contains("start", true) || r.status.contains("withdrew", true) -> "DNS"
            r.posText == "N" -> "NC"
            else -> "DNF"
        }

        suspend fun load(year: Int): SeasonProgress = coroutineScope {
            val res = async { Jolpica.seasonResults(year) }
            val spr = async { runCatching { Jolpica.seasonSprints(year) }.getOrDefault(emptyList()) }
            val cal = async { runCatching { Jolpica.calendar(year) }.getOrDefault(emptyList()) }
            val r = res.await()
            val s = spr.await()
            val races = (cal.await().ifEmpty { r.map { it.first } }).sortedBy { it.round }
            SeasonProgress(
                races,
                r.associate { it.first.round to it.second },
                s.associate { it.first.round to it.second }
            )
        }
    }
}
