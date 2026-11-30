package com.racepocket.app.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.Year

/**
 * Everything the app downloads is kept on the phone (HTTP disk cache + saved track maps),
 * and is used whenever there is no internet. This downloads a whole season in one go,
 * so it is available offline even for screens that were never opened.
 */
object Offline {
    sealed interface State {
        data object Idle : State
        data class Running(val done: Int, val total: Int) : State
        /** [failed] lists what could not be saved (e.g. "Results · Qatar Grand Prix"), for the screen and the log. */
        data class Done(val saved: Int, val failed: List<String>) : State
    }

    /** One thing to save, with a name for the failure list. */
    private class Step(val label: String, val run: suspend () -> Unit)

    val state = MutableStateFlow<State>(State.Idle)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null

    fun downloadSeason(year: Int = Year.now().value) {
        if (job?.isActive == true) return
        job = scope.launch {
            state.value = State.Running(0, 1)
            val now = Instant.now()
            val races = runCatching { Jolpica.calendar(year) }.getOrDefault(emptyList())
            val finished = races.filter { it.isFinished(now) }
            val steps = ArrayList<Step>()
            steps.add(Step("Driver standings") { Jolpica.driverStandings(year) })
            steps.add(Step("Constructor standings") { Jolpica.constructorStandings(year) })
            steps.add(Step("Season leaders") { Jolpica.seasonLeaders(year) })
            steps.add(Step("Calendar ${year + 1}") { Jolpica.calendar(year + 1) })
            steps.add(Step("Records") { Jolpica.records() })
            steps.add(Step("Circuits") { Jolpica.allCircuits() })
            for (r in finished) {
                steps.add(Step("Results · ${r.name}") { Jolpica.raceResults(r.season, r.round) })
                steps.add(Step("Qualifying · ${r.name}") { Jolpica.qualifying(r.season, r.round) })
                steps.add(Step("Pit stops · ${r.name}") { Jolpica.pitStops(r.season, r.round) })
                if (r.isSprint) steps.add(Step("Sprint · ${r.name}") { Jolpica.sprintResults(r.season, r.round) })
            }
            for (r in races) {
                steps.add(Step("Circuit history · ${r.name}") { Jolpica.circuitHistory(r.circuitId) })
                steps.add(Step("Map · ${r.name}") { Tracks.get(r.name, minOf(r.season, Year.now().value)) })
            }
            val failed = ArrayList<Step>()
            steps.forEachIndexed { i, step ->
                state.value = State.Running(i, steps.size)
                if (runCatching { step.run() }.isFailure) failed += step
            }
            // a second, slower try for what failed: usually the API's request limit (HTTP 429) in a long download
            val still = ArrayList<String>()
            for (step in failed) {
                delay(3000)
                if (runCatching { step.run() }.isFailure) still += step.label
            }
            still.forEach { android.util.Log.w("RacePocket", "Offline download failed: $it") }
            state.value = State.Done(steps.size - still.size, still)
        }
    }
}
