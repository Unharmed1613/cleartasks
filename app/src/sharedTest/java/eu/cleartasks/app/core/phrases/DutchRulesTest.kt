package eu.cleartasks.app.core.phrases

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.DayOfWeek.FRIDAY
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.THURSDAY
import java.time.DayOfWeek.TUESDAY
import java.time.DayOfWeek.WEDNESDAY
import java.time.LocalDate
import java.time.LocalTime

class DutchRulesTest {
    private val dutch = PhraseTester("nl", "Afval")

    @Test
    fun daysNextToToday() {
        dutch.check("vandaag", "2026-12-23")
        dutch.check("Morgen", "2026-12-24")
        dutch.check("overmorgen", "2026-12-25")
    }

    @Test
    fun aWeekdayIsTheFirstOneAfterToday() {
        for (text in listOf(
            "vrijdag", "op vrijdag", "Vrijdag", "volgende vrijdag", "komende vrijdag", "aanstaande vrijdag",
            "deze vrijdag", "op volgende vrijdag",
        )) dutch.check(text, "2026-12-25")
        dutch.check("woensdag", "2026-12-30")
    }

    @Test
    fun distancesFromToday() {
        dutch.check("over 1 dag", "2026-12-24")
        dutch.check("over 3 dagen", "2026-12-26")
        dutch.check("over een week", "2026-12-30")
        dutch.check("over één week", "2026-12-30")
        dutch.check("over 2 weken", "2027-01-06")
        dutch.check("over een maand", "2027-01-23")
        dutch.check("over 2 maanden", "2027-02-23")
        dutch.check("over een jaar", "2027-12-23")
        dutch.check("over 2 jaar", "2028-12-23")
        dutch.check("over 2 jaren", "2028-12-23")
    }

    @Test
    fun writtenDates() {
        for (text in listOf(
            "24-12-2026", "24-12-26", "op 24-12", "op 24-12-2026", "24/12/2026", "op 24/12", "24.12.2026",
            "24 december", "op 24 december", "24 december 2026", "donderdag 24 december", "op donderdag 24 december",
            "donderdag 24-12", "2026-12-24",
        )) dutch.check(text, "2026-12-24")
        dutch.check("1 maart", "2027-03-01")
        dutch.check("22 december", "2027-12-22")
    }

    @Test
    fun timesOfDay() {
        for (text in listOf(
            "18:30", "om 18:30", "18.30 uur", "18:30 uur", "om 18.30 uur", "om 18.30", "18u30", "om 18u30", "18 uur 30",
        )) dutch.check(text, "2026-12-23", "18:30")
        for (text in listOf("18 uur", "om 18 uur", "18u", "om 18u")) dutch.check(text, "2026-12-23", "18:00")
        dutch.check("8.30 uur", "2026-12-24", "08:30")
        dutch.check("morgen om 18 uur", "2026-12-24", "18:00")
        dutch.check("morgen 18:30", "2026-12-24", "18:30")
        dutch.check("om 18 uur morgen", "2026-12-24", "18:00")
        dutch.check("vrijdag 18 uur", "2026-12-25", "18:00")
        dutch.check("vrijdag 8.30 uur", "2026-12-25", "08:30")
        dutch.check("maandag 28 december om 18 uur", "2026-12-28", "18:00")
        dutch.check("op 24-12 om 18 uur", "2026-12-24", "18:00")
    }

    @Test
    fun partsOfTheDayWithAnHour() {
        for (text in listOf(
            "om 8 uur 's avonds", "8 uur ’s avonds", "'s avonds om 8 uur", "vanavond om 8 uur", "vanavond 20:00",
        )) dutch.check(text, "2026-12-23", "20:00")
        dutch.check("om 8 uur 's ochtends", "2026-12-24", "08:00")
        dutch.check("om 8 uur in de ochtend", "2026-12-24", "08:00")
        dutch.check("om 3 uur 's middags", "2026-12-23", "15:00")
        dutch.check("om 2 uur 's nachts", "2026-12-24", "02:00")
        for (text in listOf(
            "morgenavond om 8 uur", "morgen avond om 8 uur", "morgenavond 20:00", "morgenavond om 20 uur",
            "morgen 's avonds om 8 uur", "morgen om 8 uur 's avonds",
        )) dutch.check(text, "2026-12-24", "20:00")
        dutch.check("morgenochtend om 8 uur", "2026-12-24", "08:00")
        dutch.check("morgenmiddag 3 uur", "2026-12-24", "15:00")
        dutch.check("vrijdagavond om 8 uur", "2026-12-25", "20:00")
        dutch.check("vrijdagmiddag 15:30", "2026-12-25", "15:30")
        dutch.check("vrijdag morgen om 9 uur", "2026-12-25", "09:00")
    }

    @Test
    fun recurrences() {
        for (text in listOf("dagelijks", "elke dag", "iedere dag")) dutch.check(text, "2026-12-23", repeat = daily())
        for (text in listOf("wekelijks", "elke week", "iedere week")) {
            dutch.check(text, "2026-12-23", repeat = weekly(WEDNESDAY))
        }
        for (text in listOf("maandelijks", "elke maand")) dutch.check(text, "2026-12-23", repeat = monthly())
        for (text in listOf("jaarlijks", "elk jaar", "ieder jaar")) dutch.check(text, "2026-12-23", repeat = yearly())
        dutch.check("elke dag om 18 uur", "2026-12-23", "18:00", daily())
    }

    @Test
    fun recurrencesOnWeekdays() {
        for (text in listOf("elke maandag", "iedere maandag")) dutch.check(text, "2026-12-28", repeat = weekly(MONDAY))
        dutch.check("elke maandag en vrijdag", "2026-12-25", repeat = weekly(MONDAY, FRIDAY))
        dutch.check("elke maandag, woensdag en vrijdag", "2026-12-23", repeat = weekly(MONDAY, WEDNESDAY, FRIDAY))
        dutch.check("elke maandag en vrijdag om 18.30 uur", "2026-12-25", "18:30", weekly(MONDAY, FRIDAY))
        dutch.check("elke maandagavond om 8 uur", "2026-12-28", "20:00", weekly(MONDAY))
    }

    @Test
    fun recurrencesWithAnInterval() {
        for (text in listOf("elke 2 weken", "om de 2 weken", "iedere 2 weken", "om de week")) {
            dutch.check(text, "2026-12-23", repeat = weekly(WEDNESDAY, interval = 2))
        }
        dutch.check("om de dag", "2026-12-23", repeat = daily(2))
        dutch.check("elke 3 dagen", "2026-12-23", repeat = daily(3))
        dutch.check("elke 6 maanden", "2026-12-23", repeat = monthly(6))
        dutch.check("elke 2 jaar", "2026-12-23", repeat = yearly(2))
    }

    @Test
    fun morgenCanBeTheMorning() = dutch.checkNone(
        "Goede morgen zeggen", "Goedemorgen zeggen", "Elke morgen pillen", "Pillen elke morgen om 8 uur",
        "In de morgen luchten", "De Morgen lezen", "Pillen 's morgens", "Bellen vanmorgen 8:30",
    )

    @Test
    fun partsOfTheDayAloneStay() = dutch.checkNone(
        "Sporten morgenavond", "Sporten morgen avond", "Sporten morgen vroeg", "Sporten morgenochtend",
        "Sporten vrijdagavond", "Sporten vrijdag middag", "Sporten morgen in de ochtend", "Sporten vanavond",
        "Vrijdagavond eten bij Jan 18:30", "Eten 18:30 vrijdagavond", "Pillen elke avond om 8 uur",
        "Feest vrijdagnacht 2 uur",
    )

    @Test
    fun spansStay() = dutch.checkNone(
        "Vakantie maandag t/m vrijdag", "Vakantie van maandag tot vrijdag", "Vakantie maandag tot en met vrijdag",
        "Vakantie 24 t/m 26 december", "Vakantie 24-12-2026 t/m 26-12-2026", "Vakantie van 24 tot 26 december",
        "Overleg 10-12 uur", "Overleg 10 tot 12 uur", "Overleg tussen 10 en 12 uur", "Overleg 10:00-12:00",
        "Overleg van 13 tot 15 uur", "Langskomen maandag of dinsdag",
    )

    @Test
    fun whatOnlyLooksLikeADateStays() = dutch.checkNone(
        "Vrij op Goede Vrijdag",
        "Verslag van maandag",
        "Verslag van maandag 18 uur",
        "Betalen voor vrijdag",
        "Betalen voor 24 december",
        "Bellen voor 18 uur",
        "Zwemmen de maandag",
        "Club eerste maandag van de maand",
        "Vrijdag volgende week bellen",
        "Volgende week vrijdag bellen",
        "Morgen over een week bellen",
        "Maandag over 2 weken bellen",
        "Concert vrijdag 13",
        "Concert op 24 om 18 uur",
        "Concert vrijdag 24 december",
        "Bellen om 8 uur",
        "Bellen om half 8",
        "Bellen om half 8 uur",
        "Bellen kwart voor 18 uur",
        "Bellen om kwart over 8 uur 's avonds",
        "Bellen om 10 voor 18 uur",
        "Slapen 8 uur",
        "Leveren binnen 24 uur",
        "Pillen om de 18 uur",
        "Uitslag 3-2 noteren",
        "Halve liter 1/2 melk",
        "Versie 24.12 testen",
        "Betaal 18.30 euro",
        "Betaal 3.50 aan Jan",
        "Boeken 18 uur 30 personen",
        "Pillen 2x dagelijks",
        "Pillen 3 keer per dag",
        "Dagelijks bestuur mailen",
        "Dagelijkse rapportage",
        "Reis over een jaar of twee",
        "Boek over de oorlog",
        "Maandagochtendgym regelen",
        "Zondagse kleren wassen",
        "Mei plannen",
        "Afval 31-02-2027",
        "Afval 24-12-2025",
        "Afval 25 uur",
        "Afval elke 100 dagen",
        "Afval elke dag behalve zondag",
        "Afval vr",
        "Yoga maandag, woensdag en vrijdag",
        "Open maandag t/m vrijdag 18 uur",
        "Resto 24-12 om 20:00",
        "Praten over morgen",
        "Betalen op de 1e van elke maand",
        "Morgen",
    )

    private fun read(typed: String, title: String, date: String, time: String? = null, repeat: PhraseRepeat? = null) {
        val phrase = findDatePhrase(typed, "nl", now)
        assertEquals(typed, title, phrase?.titleWithout(typed))
        assertEquals(typed, LocalDate.parse(date), phrase!!.date)
        assertEquals(typed, time?.let(LocalTime::parse), phrase.time)
        assertEquals(typed, repeat, phrase.repeat)
    }

    @Test
    fun titlesAsTypedOnAPhone() {
        read("mama bellen morgen om 18u", "mama bellen", "2026-12-24", "18:00")
        read("tandarts dinsdag 14.30 uur", "tandarts", "2026-12-29", "14:30")
        read("huur betalen 1 januari", "huur betalen", "2027-01-01")
        read("vuilnis buiten elke maandag", "vuilnis buiten", "2026-12-28", repeat = weekly(MONDAY))
        read("overmorgen boeken terugbrengen", "boeken terugbrengen", "2026-12-25")
        read("kapper vrijdag om 9:15 bij Kim", "kapper bij Kim", "2026-12-25", "09:15")
        read("verjaardag oma op 3 augustus", "verjaardag oma", "2027-08-03")
        read("apk over 6 maanden", "apk", "2027-06-23")
        read("planten water geven om de 3 dagen", "planten water geven", "2026-12-23", repeat = daily(3))
        read("paspoort vernieuwen over een jaar", "paspoort vernieuwen", "2027-12-23")
        read(
            "elke dinsdag en donderdag zwemmen 17:00", "zwemmen", "2026-12-24", "17:00", repeat = weekly(TUESDAY, THURSDAY),
        )
        read("pakketje ophalen vandaag", "pakketje ophalen", "2026-12-23")
        read("avondeten 19 uur", "avondeten", "2026-12-23", "19:00")
        read("film zaterdag 20.15 uur", "film", "2026-12-26", "20:15")
        read("film zaterdag 20:15", "film", "2026-12-26", "20:15")
        read("cadeaus kopen op 24-12", "cadeaus kopen", "2026-12-24")
        read("actie loopt af 24-12-2026", "actie loopt af", "2026-12-24")
        read("eten met jan vanavond 19:30", "eten met jan", "2026-12-23", "19:30")
        read("pil 8 uur 's avonds", "pil", "2026-12-23", "20:00")
        read("oven 18 uur", "oven", "2026-12-23", "18:00")
        read("bevrijdingsdag 5 mei", "bevrijdingsdag", "2027-05-05")
        read("vergadering vrijdagmiddag 3 uur", "vergadering", "2026-12-25", "15:00")
        read("dokter ma 28 december", "dokter ma", "2026-12-28")
        read("dokter maandag 28 december 10.20 uur", "dokter", "2026-12-28", "10:20")
        read("dokter maandag 28/12 10u20", "dokter", "2026-12-28", "10:20")
        read("hoofdstuk 3 en 4 morgen", "hoofdstuk 3 en 4", "2026-12-24")
        read("morgen 3 broden kopen", "3 broden kopen", "2026-12-24")
        read("morgen brood, melk en kaas", "brood, melk en kaas", "2026-12-24")
        read("elke dag 10 minuten lezen", "10 minuten lezen", "2026-12-23", repeat = daily())
        read("elke maand 1e huur", "1e huur", "2026-12-23", repeat = monthly())
        read("om de dag scheren", "scheren", "2026-12-23", repeat = daily(2))
        read("trein 18:47 spoor 5b", "trein spoor 5b", "2026-12-23", "18:47")
        read("zondag om 14.00 voetbal", "voetbal", "2026-12-27", "14:00")
        read("1 april grap", "grap", "2027-04-01")
        read("over 14 dagen terugbellen", "terugbellen", "2027-01-06")
        read("morgen, bellen met jan", "bellen met jan", "2026-12-24")
        read("tafel voor 4 om 19:00", "tafel voor 4", "2026-12-23", "19:00")
        read("tafel 4 personen vrijdag 19 uur", "tafel 4 personen", "2026-12-25", "19:00")
        read("station 8 oktober 14 uur", "station", "2027-10-08", "14:00")
        read("lezen het leven is vurrukkulluk vrijdag", "lezen het leven is vurrukkulluk", "2026-12-25")
        read("vanavond laat 23:00", "vanavond laat", "2026-12-23", "23:00")
        read("afspraak om 14.30 bij gemeente", "afspraak bij gemeente", "2026-12-23", "14:30")
        read("feest 25 december 5 broden", "feest 5 broden", "2026-12-25")
        read("feest op 25 december 17 uur", "feest", "2026-12-25", "17:00")
        read("oppas donderdag tegen 18.30", "oppas", "2026-12-24", "18:30")
        read("bel jan 14 uur 06 12345678", "bel jan 06 12345678", "2026-12-23", "14:00")
        read("kapper zaterdagochtend 10.15", "kapper", "2026-12-26", "10:15")
        read("kapper zaterdag ochtend 10 uur", "kapper", "2026-12-26", "10:00")
        read("training elke dinsdag 19.30 uur", "training", "2026-12-29", "19:30", repeat = weekly(TUESDAY))
        read("tandarts dinsdag 5 januari 8u15", "tandarts", "2027-01-05", "08:15")
        read("apk 03/04/27", "apk", "2027-04-03")
        read("vergadering di 14:00", "vergadering di", "2026-12-23", "14:00")
        read("morgen tussen 9 en 12 monteur", "tussen 9 en 12 monteur", "2026-12-24")
        read("dag van de arbeid 1 mei", "dag van de arbeid", "2027-05-01")
        read("de markt op zaterdag", "de markt", "2026-12-26")
        read("morgen is er weer een dag", "is er weer een dag", "2026-12-24")
        read("kamer 14 uur", "kamer", "2026-12-23", "14:00")
        read("over 10 dagen tandarts", "tandarts", "2027-01-02")
        read("elke week op dinsdag zwemmen", "zwemmen", "2026-12-29", repeat = weekly(TUESDAY))
        read("kapper vrijdag 14 uur 3 kinderen", "kapper 3 kinderen", "2026-12-25", "14:00")
        read("kapper vrijdag 14 uur 30", "kapper", "2026-12-25", "14:30")
        read("kapper vrijdag tegen 14 uur", "kapper", "2026-12-25", "14:00")
        read("ajax tegen psv 20:00", "ajax tegen psv", "2026-12-23", "20:00")
        read("wedstrijd tegen 18.30", "wedstrijd", "2026-12-23", "18:30")
        read("oppas donderdag rond 18 uur", "oppas", "2026-12-24", "18:00")
    }

    @Test
    fun titlesAsTypedOnAPhoneWithoutADate() = dutch.checkNone(
        "film zaterdag 20.15", "vrijdag de 13e film kijken", "belasting voor 1 mei", "sporten morgenavond",
        "sporten morgen ochtend", "pillen elke ochtend", "bus half 8", "bus kwart voor 8", "goede morgen app sturen",
        "2 uur sporten", "parkeren 24 uur", "werken ma t/m vr", "werken maandag t/m vrijdag", "winkel 10 tot 12 uur",
        "belafspraak tussen 10 en 12", "verslag week 52", "1/2 brood", "bel 0612241830", "bel 06-12241830",
        "bel 06 12 24 18 30", "ajax-psv 3-2", "maandagochtend marktplaats", "zaterdagse markt", "was over 2 uur",
        "bellen over een paar dagen", "goede vrijdag", "witte donderdag", "betaal €18.30", "betaal 18,30",
        "week na maandag", "vergadering volgende week maandag 14 uur", "vergadering maandag volgende week 14 uur",
        "volgende week vrijdag", "vrijdag volgende week", "vergadering morgenmiddag", "dokter 28 dec",
        "huiswerk voor morgen", "krant van vandaag", "elke werkdag wandelen", "elke eerste maandag van de maand",
        "elke laatste vrijdag borrel", "eens per week stofzuigen", "om de andere dag scheren", "om de maandag",
        "trein 18.47 spoor 5", "zondag 14.00 voetbal", "in mei naar oma", "maart 2027 verbouwing",
        "binnen 14 dagen retour", "over twee weken bellen", "nog 3 dagen", "donderdag en vrijdag vrij",
        "donderdag of vrijdag bellen", "de dag van morgen", "straat van 8 oktober", "om 8:00", "elke dag van de week",
        "24 uurs deo", "24-uurs deo", "morgen vroeg 7:00 opstaan", "feest 1 april 20 personen",
        "oppas vrijdagavond rond 8 uur", "eten rond 6 uur", "vrijdag vroeg 7:00 opstaan", "zaterdag de 26e markt",
        "dinsdag 5 januari", "tandarts woensdag 5 januari", "3 maart 2020 garantie", "elke 1e van de maand",
        "elk weekend", "elk kwartaal btw", "elke vrijdagmiddag borrel", "iedere 2e dinsdag", "voor 17:00 bellen",
        "vanaf 9:00 open", "volgende maand vakantie", "volgende week maandag", "zondag 27", "om 7 uur op",
        "boete 100 euro binnen 2 weken", "over 2 weken of 3 bellen", "over 1,5 uur", "werkt 10.15 1 kamer",
        "kerstdiner 25 december 17 uur bij ma",
    )
}
