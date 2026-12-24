package eu.cleartasks.app.core.phrases

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.DayOfWeek.FRIDAY
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.SATURDAY
import java.time.DayOfWeek.SUNDAY
import java.time.DayOfWeek.THURSDAY
import java.time.DayOfWeek.WEDNESDAY
import java.time.LocalDate
import java.time.LocalTime

class ItalianRulesTest {
    private val italian = PhraseTester("it", "Dentista")

    @Test
    fun daysNextToToday() {
        for (text in listOf("oggi", "Oggi", "per oggi", "entro oggi")) italian.check(text, "2026-12-23")
        for (text in listOf("domani", "DOMANI", "per domani", "entro domani")) italian.check(text, "2026-12-24")
        for (text in listOf("dopodomani", "per dopodomani")) italian.check(text, "2026-12-25")
    }

    @Test
    fun aWeekdayIsTheFirstOneAfterToday() {
        for (text in listOf(
            "venerdì", "Venerdì", "venerdi", "venerdi'", "questo venerdì", "prossimo venerdì", "il prossimo venerdì",
            "venerdì prossimo", "per venerdì", "entro venerdì", "entro il prossimo venerdì",
        )) italian.check(text, "2026-12-25")
        italian.check("lunedì", "2026-12-28")
        italian.check("martedì", "2026-12-29")
        italian.check("mercoledì", "2026-12-30")
        italian.check("giovedì", "2026-12-24")
        italian.check("sabato", "2026-12-26")
        italian.check("domenica", "2026-12-27")
        italian.check("la prossima domenica", "2026-12-27")
        italian.check("domenica prossima", "2026-12-27")
    }

    @Test
    fun distancesFromToday() {
        italian.check("tra 3 giorni", "2026-12-26")
        italian.check("fra 3 giorni", "2026-12-26")
        italian.check("tra un giorno", "2026-12-24")
        italian.check("tra 2 settimane", "2027-01-06")
        italian.check("tra una settimana", "2026-12-30")
        italian.check("fra un mese", "2027-01-23")
        italian.check("tra 2 mesi", "2027-02-23")
        italian.check("tra un anno", "2027-12-23")
        italian.check("tra 2 anni", "2028-12-23")
    }

    @Test
    fun writtenDates() {
        for (text in listOf(
            "24 dicembre", "il 24 dicembre", "24 Dicembre 2026", "il 24 dicembre 2026", "24 dicembre del 2026",
            "entro il 24 dicembre", "per il 24 dicembre", "giovedì 24 dicembre", "giovedì, 24 dicembre", "24/12/2026",
            "24/12/26", "24-12-2026", "24.12.2026", "il 24/12", "il 24-12", "il 24.12", "entro il 24/12", "il giorno 24/12",
            "giovedì 24/12", "2026-12-24",
        )) italian.check(text, "2026-12-24")
        for (text in listOf("1 gennaio", "1° gennaio", "1º gennaio", "il 1° gennaio")) italian.check(text, "2027-01-01")
        for (text in listOf("8 marzo", "l’8 marzo", "l'8 marzo", "entro l’8 marzo")) italian.check(text, "2027-03-08")
        italian.check("il prossimo venerdì 8 gennaio", "2027-01-08")
        italian.check("22 dicembre", "2027-12-22")
    }

    @Test
    fun timesWithMinutes() {
        for (text in listOf(
            "18:30", "alle 18:30", "alle 18.30", "alle ore 18:30", "ore 18:30", "ore 18.30", "h 18:30", "per le 18:30",
            "entro le 18:30",
        )) italian.check(text, "2026-12-23", "18:30")
        italian.check("alle 6:30", "2026-12-24", "06:30")
    }

    @Test
    fun fullHours() {
        for (text in listOf("alle 18", "alle ore 18", "ore 18", "h 18", "h18", "per le 18")) {
            italian.check(text, "2026-12-23", "18:00")
        }
        italian.check("domani alle 18", "2026-12-24", "18:00")
        italian.check("venerdì alle 20", "2026-12-25", "20:00")
    }

    @Test
    fun hoursWithAPartOfTheDay() {
        italian.check("alle 6 del pomeriggio", "2026-12-23", "18:00")
        italian.check("alle 8 di sera", "2026-12-23", "20:00")
        italian.check("8 di sera", "2026-12-23", "20:00")
        italian.check("alle 8:30 di sera", "2026-12-23", "20:30")
        italian.check("alle 8.30 della sera", "2026-12-23", "20:30")
        italian.check("domani alle 8 di mattina", "2026-12-24", "08:00")
        italian.check("domani alle 8 del mattino", "2026-12-24", "08:00")
        italian.check("domani alle 2 di notte", "2026-12-24", "02:00")
        italian.check("alle 6 pm", "2026-12-23", "18:00")
        italian.check("domani sera alle 8", "2026-12-24", "20:00")
        italian.check("domani mattina alle 9", "2026-12-24", "09:00")
        italian.check("venerdì pomeriggio alle 15:30", "2026-12-25", "15:30")
        italian.check("domani nel pomeriggio alle 5", "2026-12-24", "17:00")
    }

    @Test
    fun recurrencesWithoutAnInterval() {
        for (text in listOf("giornalmente", "quotidianamente", "ogni giorno", "tutti i giorni")) {
            italian.check(text, "2026-12-23", repeat = daily())
        }
        for (text in listOf("settimanalmente", "ogni settimana", "tutte le settimane")) {
            italian.check(text, "2026-12-23", repeat = weekly(WEDNESDAY))
        }
        for (text in listOf("mensilmente", "ogni mese", "tutti i mesi")) {
            italian.check(text, "2026-12-23", repeat = monthly())
        }
        for (text in listOf("annualmente", "ogni anno", "tutti gli anni")) {
            italian.check(text, "2026-12-23", repeat = yearly())
        }
        italian.check("ogni giorno alle 18", "2026-12-23", "18:00", daily())
    }

    @Test
    fun recurrencesOnWeekdays() {
        for (text in listOf("ogni lunedì", "ogni lunedi", "tutti i lunedì")) {
            italian.check(text, "2026-12-28", repeat = weekly(MONDAY))
        }
        italian.check("tutte le domeniche", "2026-12-27", repeat = weekly(SUNDAY))
        italian.check("tutti i sabati", "2026-12-26", repeat = weekly(SATURDAY))
        for (text in listOf("ogni lunedì e venerdì", "tutti i lunedì e venerdì", "tutti i lunedì e i venerdì")) {
            italian.check(text, "2026-12-25", repeat = weekly(MONDAY, FRIDAY))
        }
        italian.check("ogni lunedì, mercoledì e venerdì", "2026-12-23", repeat = weekly(MONDAY, WEDNESDAY, FRIDAY))
        italian.check("ogni lunedì alle 19", "2026-12-28", "19:00", weekly(MONDAY))
    }

    @Test
    fun recurrencesWithAnInterval() {
        italian.check("ogni 2 settimane", "2026-12-23", repeat = weekly(WEDNESDAY, interval = 2))
        italian.check("ogni 3 giorni", "2026-12-23", repeat = daily(3))
        italian.check("ogni 2 mesi", "2026-12-23", repeat = monthly(2))
        italian.check("ogni 2 anni", "2026-12-23", repeat = yearly(2))
    }

    @Test
    fun aTableForSome() {
        val typed = "Tavolo per 4 alle 20:30"
        assertEquals("Tavolo per 4", findDatePhrase(typed, "it", now)!!.titleWithout(typed))
    }

    @Test
    fun daysThatAreNotMeant() = italian.checkNone(
        "domani",
        "Dentista domani mattina",
        "Dentista domattina",
        "Dentista domani sera",
        "Dentista domani pomeriggio",
        "Dentista domani nel pomeriggio",
        "Dentista domani a pranzo",
        "Dentista oggi pomeriggio",
        "Dentista venerdì sera",
        "Pulire ogni mattina",
        "Preparare la riunione di domani",
        "Preparare la riunione di domani alle 18",
        "Preparare la riunione di lunedì",
        "Leggere il giornale di oggi",
        "Fare la spesa d’oggi",
        "Rimandare a domani",
        "Chiamare oggi o domani",
        "Palestra il lunedì",
        "Palestra il lunedì alle 18",
        "Palestra lunedì e giovedì",
        "Palestra lunedì, mercoledì e venerdì alle 18",
        "Corso da lunedì a venerdì",
        "Corso dal lunedì al venerdì",
        "Corso lunedì-venerdì",
        "Foto di lunedì scorso",
        "Foto lunedì scorso",
        "Processione Venerdì Santo",
        "Pranzo Lunedì di Pasqua",
        "Frittelle martedì grasso",
        "Augurare buona domenica",
        "Mercatino prima domenica del mese",
        "Riunione venerdì della prossima settimana",
        "Visita alle 18 di domani",
        "Dentista venerdì 8 alle 18:30",
        "Dentista il 5 alle 18:30",
    )

    @Test
    fun datesThatAreNotMeant() = italian.checkNone(
        "Comprare 1/2 litro di latte",
        "Comprare il 1/2 litro di latte",
        "Provare la versione 24.12",
        "Pagare 24.12.",
        "Dentista 24/12",
        "Ferie dal 24 al 26 dicembre",
        "Ferie 24-26 dicembre",
        "Festa il 24 e il 25 dicembre",
        "Ferie dal 24 dicembre al 2 gennaio",
        "Ferie dal 24 dicembre all’8 gennaio",
        "Fattura del 24 dicembre",
        "Preparare la festa dell’8 marzo",
        "Pacco in Via 25 Aprile",
        "Vedere casa Piazza 4 Novembre",
        "Dentista 31 febbraio",
        "Dentista 24/12/2025",
        "Organizzare maggio",
        "Leggere il libro in 3 giorni",
        "Risposta tra 5 giorni lavorativi",
        "Dentista tra 1000 giorni",
        "Dentista ogni 100 giorni",
        "Timbrare tutti i giorni feriali",
        "Lavorare tutto il giorno",
        "Rapporto settimanale",
    )

    @Test
    fun timesThatAreNotMeant() = italian.checkNone(
        "Dentista alle 6",
        "Dentista ore 8",
        "Dentista alle 6 e mezza",
        "Dentista alle 18 e mezza",
        "Dentista alle 18 e 30",
        "Dentista alle 8 meno 5 di sera",
        "Negozio dalle 10 alle 18",
        "Negozio dalle 10:00 alle 18:00",
        "Negozio 10:00 alle 18:00",
        "Negozio da 10 alle 18",
        "Negozio ore 18-20",
        "Negozio ore 18 - 20",
        "Negozio alle 18 o 19",
        "Negozio tra le 10 e le 18",
        "Negozio fra le 18:00 e le 20:00",
        "Aperto fino alle 18:30",
        "Aperto fino alle 18",
        "Chiamare dopo le 18:30",
        "Chiamare prima delle 18:30",
        "Arrivare verso le 18:30",
        "Pillola ogni 8 ore",
        "Pillola ogni 8 ore 15 gocce",
        "Scrivere alle 18 persone",
        "Pagare 18.30 €",
        "Foto 16:9",
        "Dentista 25:00",
        "Dentista alle 25",
        "Dentista tra 2 ore",
    )

    /** As typed on a phone: hasty, with names, amounts and places. */
    @Test
    fun asPeopleType() {
        fun check(typed: String, title: String, date: String, time: String? = null, repeat: PhraseRepeat? = null) {
            val phrase = findDatePhrase(typed, "it", now)!!
            assertEquals(typed, title, phrase.titleWithout(typed))
            assertEquals(typed, LocalDate.parse(date), phrase.date)
            assertEquals(typed, time?.let(LocalTime::parse), phrase.time)
            assertEquals(typed, repeat, phrase.repeat)
        }
        check("dentista venerdi alle 17", "dentista", "2026-12-25", "17:00")
        check("dopodomani chiamare mario", "chiamare mario", "2026-12-25")
        check("chiamare mario domani alle 6 di sera", "chiamare mario", "2026-12-24", "18:00")
        check("palestra ogni lunedi e giovedi", "palestra", "2026-12-24", repeat = weekly(MONDAY, THURSDAY))
        check("riunione 15 gennaio 2027 ore 14:30", "riunione", "2027-01-15", "14:30")
        check("bollo il 15/1", "bollo", "2027-01-15")
        check("medicina tutti i giorni alle 21", "medicina", "2026-12-23", "21:00", daily())
        check("lunedi prossimo revisione", "revisione", "2026-12-28")
        check("partita roma-lazio domenica alle 20:45", "partita roma-lazio", "2026-12-27", "20:45")
        check("ore 18.30 cena", "cena", "2026-12-23", "18:30")
        check("ogni 6 mesi tagliando", "tagliando", "2026-12-23", repeat = monthly(6))
        check("consegnare entro il 15 gennaio alle 18", "consegnare", "2027-01-15", "18:00")
        check("sabato cena con anna alle 20:30", "cena con anna", "2026-12-26", "20:30")
        check("domenica pranzo da mamma alle 13", "pranzo da mamma", "2026-12-27", "13:00")
        check("cinema domani sera 20:30", "cinema", "2026-12-24", "20:30")
        check("cena stasera alle 8:30", "cena", "2026-12-23", "20:30")
        check("cena questa sera alle 8", "cena", "2026-12-23", "20:00")
        check("volo il 24/12 alle 18", "volo", "2026-12-24", "18:00")
        check("il sabato prossimo cena alle 20", "cena", "2026-12-26", "20:00")
        check("palestra ogni giorno 30 minuti", "palestra 30 minuti", "2026-12-23", repeat = daily())
    }

    @Test
    fun whatPeopleTypeThatIsNoDate() = italian.checkNone(
        "chiamare 338 18 30 123",
        "juve milan 2-1",
        "pacco p.zza 4 novembre 3",
        "giornale della domenica",
        "mercoledi delle ceneri",
        "alle 20 persone mandare mail",
        "alle ore 18,30 cena",
        "mare 3 - 10 gennaio",
        "spostare riunione da lunedi a martedi",
        "al giorno d’oggi",
        "affitto il 5 di ogni mese",
        "affitto ogni mese il 5",
        "regalo ogni 8 marzo",
        "spazzatura ogni 2 lunedì",
        "correre ogni giorno tranne la domenica",
        "yoga tutti i lunedì tranne il 24 dicembre",
        "dentista la prossima settimana lunedì",
        "dentista venerdì prossima settimana",
        "dentista domattina alle 10:30",
        "dentista ven 18:30",
        "dentista 24 dic. alle 18",
        "volo 24/12 alle 18",
        "pillola 8:00, 14:00 e 20:00",
        "pillola ore 8 e ore 20",
        "sabato a cena da anna alle 20:30",
        "domani mattina dentista alle 9:30",
        "il sabato corso di yoga alle 18",
    )
}
