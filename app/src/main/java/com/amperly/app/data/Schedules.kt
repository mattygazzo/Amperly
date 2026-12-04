package com.amperly.app.data

import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.temporal.TemporalAdjusters

/** A weekly charge program in local time: same start/duration on each selected day. */
data class ChargeProgram(
    val id: Int,
    val activated: Boolean = false,
    val days: Set<DayOfWeek> = emptySet(),
    val start: LocalTime = LocalTime.of(23, 0),
    val durationMin: Int = 420,
    /** True when the car had different times on different days (editing unifies them). */
    val mixed: Boolean = false,
) {
    val end: LocalTime get() = start.plusMinutes(durationMin.toLong())
}

/** A weekly pre-conditioning program in local time ("ready at"). */
data class HvacProgram(
    val id: Int,
    val activated: Boolean = false,
    val days: Set<DayOfWeek> = emptySet(),
    val readyAt: LocalTime = LocalTime.of(7, 30),
    val mixed: Boolean = false,
)

/**
 * Kamereon stores schedule times in UTC ("T22:30Z") per weekday. A local time near midnight
 * can fall on the previous/next weekday in UTC, so the day is shifted together with the time.
 */
object Schedules {
    private val API_DAYS = listOf("monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday")

    private fun refDate(day: DayOfWeek): LocalDate =
        LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).plusDays(day.ordinal.toLong())

    private fun convert(day: DayOfWeek, time: LocalTime, from: ZoneId, to: ZoneId): Pair<DayOfWeek, LocalTime> {
        val z = ZonedDateTime.of(refDate(day), time, from).withZoneSameInstant(to)
        return z.dayOfWeek to z.toLocalTime()
    }

    private fun parseApiTime(s: String?): LocalTime? {
        if (s == null) return null
        val m = Regex("T?(\\d{1,2}):(\\d{2})").find(s) ?: return null
        return LocalTime.of(m.groupValues[1].toInt() % 24, m.groupValues[2].toInt())
    }

    private fun apiTime(t: LocalTime) = "T%02d:%02dZ".format(t.hour, t.minute)

    private fun daySpecs(p: ApiProgram): Map<DayOfWeek, DaySpec> = listOfNotNull(
        p.monday?.let { DayOfWeek.MONDAY to it }, p.tuesday?.let { DayOfWeek.TUESDAY to it },
        p.wednesday?.let { DayOfWeek.WEDNESDAY to it }, p.thursday?.let { DayOfWeek.THURSDAY to it },
        p.friday?.let { DayOfWeek.FRIDAY to it }, p.saturday?.let { DayOfWeek.SATURDAY to it },
        p.sunday?.let { DayOfWeek.SUNDAY to it },
    ).toMap()

    fun chargeFromApi(p: ApiProgram, zone: ZoneId = ZoneId.systemDefault()): ChargeProgram {
        val local = daySpecs(p).mapNotNull { (d, spec) ->
            val t = parseApiTime(spec.startTime) ?: return@mapNotNull null
            val (ld, lt) = convert(d, t, ZoneOffset.UTC, zone)
            ld to (lt to (spec.duration ?: 0))
        }.toMap()
        val first = local.entries.minByOrNull { it.key.ordinal }?.value
        return ChargeProgram(
            id = p.id, activated = p.activated, days = local.keys,
            start = first?.first ?: LocalTime.of(23, 0),
            durationMin = first?.second?.takeIf { it > 0 } ?: 420,
            mixed = local.values.toSet().size > 1,
        )
    }

    fun hvacFromApi(p: ApiProgram, zone: ZoneId = ZoneId.systemDefault()): HvacProgram {
        val local = daySpecs(p).mapNotNull { (d, spec) ->
            val t = parseApiTime(spec.readyAtTime) ?: return@mapNotNull null
            convert(d, t, ZoneOffset.UTC, zone)
        }.toMap()
        val first = local.entries.minByOrNull { it.key.ordinal }?.value
        return HvacProgram(
            id = p.id, activated = p.activated, days = local.keys,
            readyAt = first ?: LocalTime.of(7, 30), mixed = local.values.toSet().size > 1,
        )
    }

    fun chargeToJson(programs: List<ChargeProgram>, zone: ZoneId = ZoneId.systemDefault()): JsonObject = buildJsonObject {
        put("data", buildJsonObject {
            put("type", "ChargeSchedule")
            put("attributes", buildJsonObject {
                put("schedules", buildJsonArray {
                    programs.forEach { p ->
                        val utc = p.days.associate { d -> convert(d, p.start, zone, ZoneOffset.UTC) }
                        add(buildJsonObject {
                            put("id", p.id)
                            put("activated", p.activated)
                            DayOfWeek.entries.forEach { d ->
                                val t = utc[d]
                                if (t == null) put(API_DAYS[d.ordinal], JsonNull)
                                else put(API_DAYS[d.ordinal], buildJsonObject {
                                    put("startTime", apiTime(t)); put("duration", p.durationMin)
                                })
                            }
                        })
                    }
                })
            })
        })
    }

    fun hvacToJson(programs: List<HvacProgram>, zone: ZoneId = ZoneId.systemDefault()): JsonObject = buildJsonObject {
        put("data", buildJsonObject {
            put("type", "HvacSchedule")
            put("attributes", buildJsonObject {
                put("schedules", buildJsonArray {
                    programs.forEach { p ->
                        val utc = p.days.associate { d -> convert(d, p.readyAt, zone, ZoneOffset.UTC) }
                        add(buildJsonObject {
                            put("id", p.id)
                            put("activated", p.activated)
                            DayOfWeek.entries.forEach { d ->
                                val t = utc[d]
                                if (t == null) put(API_DAYS[d.ordinal], JsonNull)
                                else put(API_DAYS[d.ordinal], buildJsonObject { put("readyAtTime", apiTime(t)) })
                            }
                        })
                    }
                })
            })
        })
    }

    /** Pads to [count] programs (ids 1..count) so the user always has slots to fill. */
    fun <T> padded(list: List<T>, count: Int, id: (T) -> Int, empty: (Int) -> T): List<T> {
        val byId = list.associateBy(id)
        val ids = (1..maxOf(count, list.maxOfOrNull(id) ?: 0)).toList()
        return ids.map { byId[it] ?: empty(it) }
    }
}
