package at.wortgitter.core

import java.time.LocalDate
import java.time.ZoneId
import kotlin.random.Random
import kotlin.test.*

class SaveTest {
    private val slot = GameSlot("Brot", 0, 0, true, 1, ClueStage.TRANSLATION)
    @Test fun examGridStaysReadableForOlderVersions() {
        val g = game("1", 5).copy(exam = ExamArea.WORK)
        val text = SaveJson.encodeToString(Game.serializer(), g)
        assertEquals(g, SaveJson.decodeFromString(Game.serializer(), text))
        assertTrue("\"topic\":\"MIXED\"" in text)
        assertEquals(null, SaveJson.decodeFromString(Game.serializer(), text.replace("\"WORK\"", "\"LATER\"")).exam)  // an area of a future version
    }

    @Test fun jobGridStaysReadable() {
        val g = game("1", 5).copy(job = JobArea.CARE); val text = SaveJson.encodeToString(Game.serializer(), g)
        assertEquals(g, SaveJson.decodeFromString(Game.serializer(), text))
        assertEquals(null, SaveJson.decodeFromString(Game.serializer(), text.replace("\"CARE\"", "\"LATER\"")).job)
    }

    private fun game(id: String, at: Long, vararg s: GameSlot) = Game(id, at, at, Level.A1, Topic.MIXED, s.toList())

    @Test fun mergingIsOrderIndependentAndRepeatable() {
        val r = Random(1)
        repeat(500) {
            fun p() = Profile(AppLanguage.entries.random(r), ClueLanguage.entries.random(r), Level.entries.random(r), "ab${r.nextInt(2)}", r.nextLong(3),
                listOf("a", "b", "c").filter { r.nextBoolean() }.associateWith { Progress(r.nextInt(3), r.nextLong(3), r.nextInt(3), r.nextInt(3)) }, List(r.nextInt(3)) { r.nextLong(4) }.toSet(),
                listOf("x", "y").filter { r.nextBoolean() }.associateWith { Progress(r.nextInt(3), r.nextLong(3), r.nextInt(3)) },
                listOf("a", "b").filter { r.nextBoolean() }.associateWith { r.nextLong(-3, 4) },
                rounds = listOf(1L, 2L).filter { r.nextBoolean() }.associateWith { "QUICK ${r.nextInt(3)}/3" })
            val (a, b, c) = List(3) { p() }
            assertEquals(Profile.merge(a, b), Profile.merge(b, a))
            assertEquals(Profile.merge(a, Profile.merge(b, c)), Profile.merge(Profile.merge(a, b), c))
            val m = Profile.merge(a, b); assertEquals(m, Profile.merge(m, b))
            fun g() = game("x", 1, slot).copy(updatedAt = r.nextLong(3), finishedAt = 5L.takeIf { r.nextBoolean() }, letters = "${r.nextInt(2)}")
            val (x, y) = List(2) { g() }
            assertEquals(Game.merge(x, y), Game.merge(y, x))
        }
    }

    @Test fun dataFromANewerVersionStillLoads() = assertEquals(Profile(level = Level.B1),
        SaveJson.decodeFromString("""{"app":"XX","language":"YY","level":"B1","future":1}"""))

    @Test fun streakForgivesOneDay() {
        val t = LocalDate.of(2027, 1, 10)
        fun s(vararg back: Long) = Stats.streak(back.map { t.minusDays(it) }.toSet(), t)
        assertEquals(0, s()); assertEquals(1, s(0)); assertEquals(3, s(0, 1, 2)); assertEquals(2, s(1, 2)); assertEquals(3, s(0, 2, 3)); assertEquals(1, s(0, 3)); assertEquals(0, s(3))
    }

    @Test fun pointsAndWeeks() {
        val g = game("a", 1798243200000, slot.copy(solved = true), slot.copy(solved = true, hints = 2), slot.copy(solved = true, hints = 5),
            slot.copy(solved = true, revealed = true), slot)
        assertEquals(18, g.points)
        assertEquals("2026-W52", Stats.week(1798243200000))
        assertEquals("2026-W53", Stats.week(1798761600000 + 86400000))  // 2 January 2027 still belongs to 2026
        assertEquals(18, Stats.weekPoints(listOf(g, g.copy(startedAt = 0)), 1798243200000))
        assertEquals(1, Stats.activeDays(listOf(g, g.copy(finishedAt = 1798243200000)), ZoneId.of("Europe/Vienna")).size)
        assertEquals(g, SaveJson.decodeFromString(SaveJson.encodeToString(g)))
    }

    @Test fun roundsOfTwoDevicesAddUp() {
        val a = Profile().withRound("QUICK", listOf(true, false, true), 1000, 5); val b = Profile().withRound("GRAMMAR", listOf(true), 2000, 5)
        val m = Profile.merge(a, b)
        assertEquals(mapOf(1000L to "QUICK 2/3", 2000L to "GRAMMAR 1/1"), m.rounds); assertEquals(setOf(5L), m.roundDays)
        assertEquals(m, SaveJson.decodeFromString<Profile>(SaveJson.encodeToString(m)))
        assertEquals(emptyMap(), SaveJson.decodeFromString<Profile>("""{"roundDays":[5]}""").rounds)  // saved by an older version
    }

    @Test fun allWeeks() {
        assertEquals(listOf("2026-W52"), Stats.allWeeks(1797811200000)); assertEquals(listOf("2026-W52", "2026-W53", "2027-W01"), Stats.allWeeks(1799193600000))
    }

    @Test fun nicknames() {
        listOf("Ana", "Jörg 7", "ليلى", "a.b-c_d").forEach { assertTrue(Nickname.isValid(it), it) }
        listOf("ab", " Ana", "Ana ", "<b>x</b>", "a\nb", "x".repeat(21)).forEach { assertFalse(Nickname.isValid(it), it) }
    }
}
