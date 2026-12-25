package eu.cleartasks.app.core.phrases

import org.junit.Test

/** Beside a day that is named but not understood a time must not count for today. */
class LostDayTest {
    @Test
    fun theTimeStaysInTheTitle() {
        for ((language, title) in listOf(
            "es" to "Cine mañana por la tarde con Ana 19:30",
            "fr" to "Cinéma demain soir avec Anna 19:30",
            "nl" to "Bioscoop morgen avond met Anna 19:30",
            "pl" to "Kino jutro wieczorem z Anną 19:30",
            "ru" to "Кино завтра вечером с Анной 19:30",
            "uk" to "Кіно завтра ввечері з Анною 19:30",
        )) PhraseTester(language, title).checkNone(title)
    }

    @Test
    fun aTimeAloneStillCounts() {
        PhraseTester("fr", "Cinéma avec Anna").check("19:30", "2026-12-23", "19:30")
        PhraseTester("ru", "Кино с Анной").check("19:30", "2026-12-23", "19:30")
    }

    @Test
    fun aDayThatIsUnderstoodElsewhereCounts() {
        PhraseTester("ru", "Кино завтра вечером и").check("в пятницу в 19:30", "2026-12-25", "19:30")
    }

    @Test
    fun germanAndEnglishLeaveTheTimeToo() {
        PhraseTester("de", "Kino").checkNone(
            "Kino morgen Abend mit Anna 19:30",
            "Essen am 24. um 18 Uhr",
            "Essen am 24.12 um 18 Uhr",
            "Essen am 1. Advent 15 Uhr",
            "Essen 31.02. 18 Uhr",
        )
        PhraseTester("en", "Cinema").checkNone(
            "Cinema tomorrow evening with Anna 19:30",
            "Dinner on the 24th at 6 pm",
            "Dinner February 31 6 pm",
        )
    }

    @Test
    fun todayIsNotLost() {
        PhraseTester("de", "Kino heute Abend mit Anna").check("19:30", "2026-12-23", "19:30")
        PhraseTester("en", "Cinema today evening with Anna").check("19:30", "2026-12-23", "19:30")
    }

    /** Here "Morgen" is the morning and names no day. */
    @Test
    fun theMorningIsNoDay() {
        PhraseTester("de", "Tabletten jeden Morgen").check("8 Uhr", "2026-12-24", "08:00")
        PhraseTester("de", "Am Morgen lüften").check("8 Uhr", "2026-12-24", "08:00")
    }
}
