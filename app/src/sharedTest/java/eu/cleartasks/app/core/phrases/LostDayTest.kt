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
    fun germanAndEnglishAreAsTheyWere() {
        PhraseTester("de", "Kino morgen Abend mit Anna").check("19:30", "2026-12-23", "19:30")
        PhraseTester("en", "Cinema tomorrow evening with Anna").check("19:30", "2026-12-23", "19:30")
    }
}
