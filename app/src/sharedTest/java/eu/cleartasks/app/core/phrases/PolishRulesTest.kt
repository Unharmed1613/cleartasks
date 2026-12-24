package eu.cleartasks.app.core.phrases

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.DayOfWeek.FRIDAY
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.SATURDAY
import java.time.DayOfWeek.SUNDAY
import java.time.DayOfWeek.THURSDAY
import java.time.DayOfWeek.TUESDAY
import java.time.DayOfWeek.WEDNESDAY

class PolishRulesTest {
    private val polish = PhraseTester("pl", "Wynieść śmieci")

    @Test
    fun daysNextToToday() {
        for (text in listOf("dziś", "dzisiaj", "Dzis", "DZIŚ")) polish.check(text, "2026-12-23")
        polish.check("jutro", "2026-12-24")
        polish.check("pojutrze", "2026-12-25")
        polish.check("tomorrow", "2026-12-24")
    }

    @Test
    fun aWeekdayIsTheFirstOneAfterToday() {
        for (text in listOf(
            "piątek", "w piątek", "w piatek", "w następny piątek", "następny piątek", "w przyszły piątek",
            "w najbliższy piątek", "w ten piątek", "W PIĄTEK",
        )) polish.check(text, "2026-12-25")
        for (text in listOf("środa", "w środę", "we środę", "w srode", "w przyszłą środę", "następna środa")) {
            polish.check(text, "2026-12-30")
        }
        polish.check("w poniedziałek", "2026-12-28")
        polish.check("we wtorek", "2026-12-29")
        polish.check("w czwartek", "2026-12-24")
        polish.check("w sobotę", "2026-12-26")
        polish.check("w niedzielę", "2026-12-27")
        polish.check("w niedziele", "2026-12-27")
    }

    @Test
    fun distancesFromToday() {
        polish.check("za 3 dni", "2026-12-26")
        polish.check("za 1 dzień", "2026-12-24")
        polish.check("za dzień", "2026-12-24")
        polish.check("za tydzień", "2026-12-30")
        polish.check("za jeden tydzień", "2026-12-30")
        polish.check("za 2 tygodnie", "2027-01-06")
        polish.check("za 5 tygodni", "2027-01-27")
        polish.check("za miesiąc", "2027-01-23")
        polish.check("za miesiac", "2027-01-23")
        polish.check("za 2 miesiące", "2027-02-23")
        polish.check("za 5 miesięcy", "2027-05-23")
        polish.check("za rok", "2027-12-23")
        polish.check("za 2 lata", "2028-12-23")
        polish.check("za 5 lat", "2031-12-23")
    }

    @Test
    fun writtenDates() {
        for (text in listOf(
            "24.12.", "24.12.2026", "24.12.26", "24.12.2026 r.", "24/12/2026", "24-12-2026", "24 grudnia",
            "24 grudnia 2026", "24 grudnia 2026 r.", "24 grudnia 2026 roku", "24-go grudnia", "dnia 24.12",
            "dnia 24 grudnia", "w czwartek 24.12", "w czwartek, 24 grudnia", "czwartek 24/12", "2026-12-24",
        )) polish.check(text, "2026-12-24")
        polish.check("3 października", "2027-10-03")
        polish.check("3 pazdziernika", "2027-10-03")
        polish.check("1 września", "2027-09-01")
        polish.check("22.12.", "2027-12-22")
        polish.check("29.02.", "2028-02-29")
    }

    @Test
    fun timesOfDay() {
        for (text in listOf(
            "18:30", "o 18:30", "o 18.30", "o godz. 18:30", "o godzinie 18.30", "na 18:30", "na godz. 18:30",
            "o 6:30 wieczorem", "6:30 wieczorem", "wieczorem o 6:30",
        )) polish.check(text, "2026-12-23", "18:30")
        for (text in listOf("o 18", "o godz. 18", "o godzinie 18", "godz. 18", "o 6 wieczorem", "wieczorem o 6")) {
            polish.check(text, "2026-12-23", "18:00")
        }
        polish.check("jutro o 18", "2026-12-24", "18:00")
        polish.check("o 18 w piątek", "2026-12-25", "18:00")
        polish.check("jutro o 6 rano", "2026-12-24", "06:00")
        polish.check("jutro rano o 6", "2026-12-24", "06:00")
        polish.check("jutro o 3 po południu", "2026-12-24", "15:00")
        polish.check("jutro o 3 po poludniu", "2026-12-24", "15:00")
        polish.check("w piątek o 12 w południe", "2026-12-25", "12:00")
        polish.check("jutro o 11 w nocy", "2026-12-24", "23:00")
        polish.check("jutro o 2 w nocy", "2026-12-24", "02:00")
        polish.check("jutro o 8:15", "2026-12-24", "08:15")
        PhraseTester("pl", "Spotkanie z Anną").check("o 20", "2026-12-23", "20:00")
    }

    @Test
    fun wordsBehindAnHour() {
        fun titleOf(typed: String) = findDatePhrase(typed, "pl", now)?.titleWithout(typed)
        assertEquals("Spotkanie z Anną", titleOf("Spotkanie o 18 z Anną"))
        assertEquals("zadzwonić do mamy", titleOf("jutro o 18 zadzwonić do mamy"))
    }

    @Test
    fun recurrences() {
        for (text in listOf("codziennie", "co dzień", "każdego dnia")) polish.check(text, "2026-12-23", repeat = daily())
        for (text in listOf("co tydzień", "co tydzien", "cotygodniowo")) {
            polish.check(text, "2026-12-23", repeat = weekly(WEDNESDAY))
        }
        for (text in listOf("co miesiąc", "comiesięcznie", "każdego miesiąca")) {
            polish.check(text, "2026-12-23", repeat = monthly())
        }
        for (text in listOf("co rok", "co roku", "corocznie", "każdego roku")) {
            polish.check(text, "2026-12-23", repeat = yearly())
        }
        polish.check("co 3 dni", "2026-12-23", repeat = daily(3))
        polish.check("co 2 tygodnie", "2026-12-23", repeat = weekly(WEDNESDAY, interval = 2))
        polish.check("co 5 tygodni", "2026-12-23", repeat = weekly(WEDNESDAY, interval = 5))
        polish.check("co 6 miesięcy", "2026-12-23", repeat = monthly(6))
        polish.check("co 2 lata", "2026-12-23", repeat = yearly(2))
        polish.check("co miesiąc 31.12.", "2026-12-31", repeat = monthly())
    }

    @Test
    fun recurrencesOnWeekdays() {
        for (text in listOf("w każdy poniedziałek", "każdy poniedziałek", "co poniedziałek", "w poniedziałki")) {
            polish.check(text, "2026-12-28", repeat = weekly(MONDAY))
        }
        for (text in listOf("w każdą środę", "co środę", "co środa", "w środy")) {
            polish.check(text, "2026-12-23", repeat = weekly(WEDNESDAY))
        }
        for (text in listOf(
            "w każdy poniedziałek i piątek", "w poniedziałki i piątki", "w każdy poniedziałek i w każdy piątek",
        )) polish.check(text, "2026-12-25", repeat = weekly(MONDAY, FRIDAY))
        polish.check("w każdy poniedziałek, środę i piątek", "2026-12-23", repeat = weekly(MONDAY, WEDNESDAY, FRIDAY))
        polish.check("w soboty i niedziele", "2026-12-26", repeat = weekly(SATURDAY, SUNDAY))
        polish.check("w każdy piątek o 18", "2026-12-25", "18:00", weekly(FRIDAY))
    }

    @Test
    fun partsOfTheDayWithoutAnHour() = polish.checkNone(
        "Śmieci jutro rano", "Śmieci jutro wieczorem", "Śmieci dziś po południu", "Śmieci w piątek w nocy",
        "Śmieci jutro wcześnie rano", "Śmieci jutro w południe", "Dzień dobry powiedzieć", "Tabletki co rano",
    )

    @Test
    fun aDayThatSomethingIsForIsNoDueDate() = polish.checkNone(
        "Bilety na piątek", "Stolik na jutro na 18:00", "Raport do piątku", "Raport do piątku do 18:00",
        "Urlop do 24 grudnia", "Urlop od 24.12.", "Zastępstwo za środę", "Zadzwonić przed 18:00", "Być po 18:00",
        "Sklep czynny do 18:00", "Chleb na jutro",
    )

    @Test
    fun spans() = polish.checkNone(
        "Urlop od poniedziałku do piątku", "Dyżur 10:00 do 12:00", "Dyżur 10:00-12:00", "Dyżur 10:00 – 12:00",
        "Dyżur od 10:00 do 12:00", "Dyżur o 18 do 20", "Targi 24 do 26 grudnia", "Targi 24-26 grudnia",
        "Targi 24.12.–26.12.", "Kurier między 10:00 a 12:00", "Kurier pomiędzy 16 a 18", "Targi 24 i 25 grudnia",
        "Kino w piątek lub sobotę", "Basen w piątek i w sobotę",
    )

    @Test
    fun whatOnlyLooksLikeADateStays() = polish.checkNone(
        "jutro",
        "Artykuł o 18 osobach",
        "Obniżka o 20%",
        "Podwyżka o 15.50 zł",
        "Tabletki 2 rano i 1 wieczorem",
        "Spotkanie o 6",
        "Autobus o wpół do 8",
        "Autobus kwadrans po 8 rano",
        "Paczka ul. 3 Maja 15",
        "Paczka 3 Maja 15",
        "Referat 11 listopada 1918",
        "Zapłacić za 3 dni",
        "Czynsz za miesiąc",
        "Faktura za prąd za rok",
        "PIT za rok 2025",
        "Pensja za miesiąc maj",
        "Pojechać do Środy Wielkopolskiej",
        "Środa Wielkopolska wycieczka",
        "Schować do środka",
        "Zakupy na Czarny Piątek",
        "Czarny piątek promocje",
        "Notatki zeszły piątek",
        "Zebranie co drugi piątek",
        "Zebranie w ostatni piątek miesiąca o 18:00",
        "Zebranie w piątek za tydzień",
        "Zebranie w przyszłym tygodniu w piątek",
        "Czynsz 5. dnia każdego miesiąca",
        "Piątkowa zmiana",
        "Wczorajsze zdjęcia",
        "Obejrzeć Piątek trzynastego",
        "Pan Piątek oddzwonić",
        "Leki co 8 godzin",
        "Składka 50 zł miesięcznie",
        "Wersja 24.12 test",
        "Zdjęcie 16:9",
        "Mąka 1/2 kg",
        "Śmieci 31.02.",
        "Śmieci 24.12.2025",
        "Śmieci w piątek 24.12.",
        "Śmieci o 25",
        "Śmieci o 25:00",
        "Śmieci za 1000 dni",
        "Śmieci co 100 dni",
        "Śmieci za 2 godziny",
        "Majówka maj plan",
        "Spotkanie pn 10",
    )

    /** Titles as people type them, with the title, date, time and recurrence that are to come of them. */
    @Test
    fun titlesAsTyped() {
        fun check(typed: String, title: String, date: String, time: String? = null, repeat: PhraseRepeat? = null) {
            val phrase = findDatePhrase(typed, "pl", now)
            val found = phrase?.run { listOf(titleWithout(typed), "$date", time?.toString(), this.repeat) }
            assertEquals(typed, listOf(title, date, time, repeat), found)
        }
        check("zadzwonic do mamy jutro", "zadzwonic do mamy", "2026-12-24")
        check("lekarz w piatek o 15:30", "lekarz", "2026-12-25", "15:30")
        check("w przyszly poniedzialek oddac ksiazki", "oddac ksiazki", "2026-12-28")
        check("fryzjer pojutrze 17:00", "fryzjer", "2026-12-25", "17:00")
        check("odebrac paczke dzis do 20:00", "odebrac paczke do 20:00", "2026-12-23")
        check("czynsz 1250 zł co miesiac", "czynsz 1250 zł", "2026-12-23", repeat = monthly())
        check("basen w kazdy wtorek i czwartek o 18", "basen", "2026-12-24", "18:00", weekly(TUESDAY, THURSDAY))
        check("wyniesc smieci co 2 tygodnie", "wyniesc smieci", "2026-12-23", repeat = weekly(WEDNESDAY, interval = 2))
        check("spotkanie z Tomkiem 15.01.2027 o 9:00", "spotkanie z Tomkiem", "2027-01-15", "09:00")
        check("dentysta 3 stycznia o 8 rano", "dentysta", "2027-01-03", "08:00")
        check("za 3 dni oddac auto", "oddac auto", "2026-12-26")
        check("silownia co wtorek i czwartek o 18:30", "silownia", "2026-12-24", "18:30", weekly(TUESDAY, THURSDAY))
        check("w niedziele i środy o 18:00 basen", "basen", "2026-12-23", "18:00", weekly(SUNDAY, WEDNESDAY))
        check("przeglad auta za tydzien", "przeglad auta", "2026-12-30")
        check("mecz w sobote o 20.45", "mecz", "2026-12-26", "20:45")
        check("sprzatanie w kazda sobote", "sprzatanie", "2026-12-26", repeat = weekly(SATURDAY))
        check("obiad u babci w niedziele o 2 po poludniu", "obiad u babci", "2026-12-27", "14:00")
        check("urodziny Kasi 5 maja", "urodziny Kasi", "2027-05-05")
        check("wymienic filtr co 3 miesiace", "wymienic filtr", "2026-12-23", repeat = monthly(3))
        check("kolacja we wtorek o 7 wieczorem", "kolacja", "2026-12-29", "19:00")
        check("kino w tą sobotę", "kino", "2026-12-26")
        check("przegląd w nast. piątek", "przegląd", "2026-12-25")
        check("zebranie w dniu 15 stycznia", "zebranie", "2027-01-15")
        check("okulista 5 stycznia we wtorek o 10:00", "okulista", "2027-01-05", "10:00")
        check("okulista 15.01 (piątek) 9:00", "okulista", "2027-01-15", "09:00")
        check("okulista dnia 15.01 o 9:00", "okulista", "2027-01-15", "09:00")
        check("paczka ul. 3 Maja w piątek", "paczka ul. 3 Maja", "2026-12-25")
    }

    @Test
    fun titlesAsTypedWithoutADate() = polish.checkNone(
        "mleko 1/2 litra", "bilet za 20 zł", "hydraulik 600 123 456", "pl. 3 Maja 7 odbiór", "Legia Lech 2:1",
        "jogurt 3,2%", "zadzwonić jutro rano", "sprzątanie od poniedzialku do piatku", "pączki na tłusty czwartek",
        "post w środę popielcową", "lany poniedziałek jajka", "odpowiedź za 3 dni robocze",
        "tabletki 3 razy dziennie", "basen raz w tygodniu", "podlewać co drugi dzien", "pociąg za kwadrans 8",
        "faktura z 5 stycznia", "okulista 15.01 o 9:00", "okulista o 9:00 15.01", "okulista na 5 stycznia we wtorek",
        "okulista 5 stycznia w piątek", "sushi w czwartek 31-go", "schudnąć o 15 kg",
    )
}
