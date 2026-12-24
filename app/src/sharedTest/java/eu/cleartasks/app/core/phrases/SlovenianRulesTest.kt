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
import java.time.LocalDate
import java.time.LocalTime

class SlovenianRulesTest {
    private val slovenian = PhraseTester("sl", "Smeti")

    @Test
    fun daysNextToToday() {
        slovenian.check("danes", "2026-12-23")
        slovenian.check("Jutri", "2026-12-24")
        slovenian.check("pojutrišnjem", "2026-12-25")
        slovenian.check("pojutrisnjem", "2026-12-25")
    }

    @Test
    fun aWeekdayIsTheFirstOneAfterToday() {
        for (text in listOf("petek", "v petek", "Petek", "naslednji petek", "v naslednji petek", "prihodnji petek")) {
            slovenian.check(text, "2026-12-25")
        }
        for (text in listOf("sreda", "v sredo", "naslednjo sredo")) slovenian.check(text, "2026-12-30")
        for (text in listOf("četrtek", "v četrtek", "v cetrtek", "V ČETRTEK")) slovenian.check(text, "2026-12-24")
        slovenian.check("v soboto", "2026-12-26")
        slovenian.check("v nedeljo", "2026-12-27")
        slovenian.check("v ponedeljek", "2026-12-28")
        slovenian.check("v torek", "2026-12-29")
    }

    @Test
    fun distancesFromToday() {
        slovenian.check("čez 1 dan", "2026-12-24")
        slovenian.check("čez 3 dni", "2026-12-26")
        slovenian.check("cez 3 dni", "2026-12-26")
        slovenian.check("čez en teden", "2026-12-30")
        slovenian.check("čez 2 tedna", "2027-01-06")
        slovenian.check("čez 3 tedne", "2027-01-13")
        slovenian.check("čez 5 tednov", "2027-01-27")
        slovenian.check("čez en mesec", "2027-01-23")
        slovenian.check("čez mesec dni", "2027-01-23")
        slovenian.check("čez 2 meseca", "2027-02-23")
        slovenian.check("čez 3 mesece", "2027-03-23")
        slovenian.check("čez 5 mesecev", "2027-05-23")
        slovenian.check("čez eno leto", "2027-12-23")
        slovenian.check("čez 2 leti", "2028-12-23")
        slovenian.check("čez 3 leta", "2029-12-23")
        slovenian.check("čez 5 let", "2031-12-23")
    }

    @Test
    fun writtenDates() {
        for (text in listOf(
            "24.12.", "24. 12.", "24.12.2026", "24. 12. 2026", "24.12.26", "dne 24.12.", "dne 24. 12. 2026", "dne 24.12",
            "24. december", "24. decembra", "24. decembra 2026", "dne 24. decembra", "24/12/2026", "24-12-2026",
            "v četrtek, 24. 12.", "četrtek, 24. decembra", "v četrtek 24.12.", "2026-12-24",
        )) slovenian.check(text, "2026-12-24")
        slovenian.check("1. marca", "2027-03-01")
        slovenian.check("1. marec", "2027-03-01")
        slovenian.check("1. maja", "2027-05-01")
        slovenian.check("15. avgusta", "2027-08-15")
        slovenian.check("22. 12.", "2027-12-22")
    }

    @Test
    fun timesOfDay() {
        for (text in listOf("18:30", "ob 18:30", "ob 18.30", "18.30 h", "ob 18.30 uri")) {
            slovenian.check(text, "2026-12-23", "18:30")
        }
        for (text in listOf("ob 18h", "ob 18. uri", "ob 18 uri", "18h", "18 h", "ob 18")) {
            slovenian.check(text, "2026-12-23", "18:00")
        }
        slovenian.check("ob 8h", "2026-12-24", "08:00")
        slovenian.check("jutri ob 18. uri", "2026-12-24", "18:00")
        slovenian.check("jutri ob 18", "2026-12-24", "18:00")
        slovenian.check("ob 18h jutri", "2026-12-24", "18:00")
        slovenian.check("v petek 18:30", "2026-12-25", "18:30")
        slovenian.check("v petek 18h", "2026-12-25", "18:00")
        slovenian.check("24. 12. ob 18h", "2026-12-24", "18:00")
        slovenian.check("24.12. 18:30", "2026-12-24", "18:30")
        slovenian.check("v četrtek, 24. decembra ob 18h", "2026-12-24", "18:00")
    }

    @Test
    fun partsOfTheDayWithAnHour() {
        for (text in listOf("ob 8. uri zvečer", "ob 8h zvečer", "ob 8. zvecer", "ob 8 zvečer", "8h zvečer")) {
            slovenian.check(text, "2026-12-23", "20:00")
        }
        slovenian.check("ob 8. uri zjutraj", "2026-12-24", "08:00")
        slovenian.check("ob 3. uri popoldne", "2026-12-23", "15:00")
        slovenian.check("ob 2. uri ponoči", "2026-12-24", "02:00")
        for (text in listOf(
            "jutri zvečer ob 8h", "jutri zvečer ob 8. uri", "jutri zvečer ob 20. uri", "jutri zvečer ob 20",
            "jutri zvečer 20:00", "jutri ob 8. uri zvečer",
        )) slovenian.check(text, "2026-12-24", "20:00")
        slovenian.check("v petek popoldne ob 15.30", "2026-12-25", "15:30")
        slovenian.check("jutri zjutraj ob 7h", "2026-12-24", "07:00")
    }

    @Test
    fun recurrences() {
        for (text in listOf("vsak dan", "dnevno")) slovenian.check(text, "2026-12-23", repeat = daily())
        for (text in listOf("vsak teden", "tedensko")) {
            slovenian.check(text, "2026-12-23", repeat = weekly(WEDNESDAY))
        }
        for (text in listOf("vsak mesec", "mesečno", "mesecno")) slovenian.check(text, "2026-12-23", repeat = monthly())
        for (text in listOf("vsako leto", "letno")) slovenian.check(text, "2026-12-23", repeat = yearly())
        slovenian.check("vsak dan ob 18h", "2026-12-23", "18:00", daily())
    }

    @Test
    fun recurrencesOnWeekdays() {
        slovenian.check("vsak ponedeljek", "2026-12-28", repeat = weekly(MONDAY))
        slovenian.check("vsako sredo", "2026-12-23", repeat = weekly(WEDNESDAY))
        slovenian.check("vsak ponedeljek in petek", "2026-12-25", repeat = weekly(MONDAY, FRIDAY))
        slovenian.check("vsak ponedeljek, sredo in soboto", "2026-12-23", repeat = weekly(MONDAY, WEDNESDAY, SATURDAY))
        slovenian.check("vsak ponedeljek in petek ob 18. uri", "2026-12-25", "18:00", weekly(MONDAY, FRIDAY))
        slovenian.check("ob ponedeljkih", "2026-12-28", repeat = weekly(MONDAY))
        slovenian.check("ob ponedeljkih in petkih", "2026-12-25", repeat = weekly(MONDAY, FRIDAY))
    }

    @Test
    fun recurrencesWithAnInterval() {
        slovenian.check("vsake 3 dni", "2026-12-23", repeat = daily(3))
        slovenian.check("vsaka 2 tedna", "2026-12-23", repeat = weekly(WEDNESDAY, interval = 2))
        slovenian.check("vsakih 6 mesecev", "2026-12-23", repeat = monthly(6))
        slovenian.check("vsaki 2 leti", "2026-12-23", repeat = yearly(2))
    }

    @Test
    fun partsOfTheDayAloneStay() = slovenian.checkNone(
        "Trening jutri zjutraj", "Trening jutri zvečer", "Trening jutri popoldne", "Trening danes zvecer",
        "Trening v petek dopoldne", "Zdravila vsak večer", "Zdravila vsako jutro ob 8h", "Reči dobro jutro",
        "Jutri zvečer večerja pri Ani 20:00", "Večerja 20:00 jutri zvečer",
    )

    @Test
    fun spansStay() = slovenian.checkNone(
        "Dopust od ponedeljka do petka", "Dopust ponedeljek do petek", "Dopust ponedeljek–petek",
        "Dopust od 24. 12. do 26. 12.", "Dopust 24. do 26. december", "Dopust od 24. do 26. decembra",
        "Dopust 24.12.–26.12.", "Sestanek 10-12h", "Sestanek od 10h do 12h", "Sestanek od 10. do 12. ure",
        "Sestanek med 10h in 12h", "Sestanek od 13.00 do 15.00", "Sestanek 13:00–15:00", "Obisk v soboto ali nedeljo",
    )

    @Test
    fun whatOnlyLooksLikeADateStays() = slovenian.checkNone(
        "Opraviti čez dan",
        "Pospraviti čez teden",
        "Prihraniti čez leto",
        "Izlet v Mursko Soboto",
        "Razstava Murska Sobota",
        "Prosto velikonočni ponedeljek",
        "Procesija na veliki petek",
        "Zapisnik od srede",
        "Naloga za petek",
        "Naloga za jutri",
        "Plačati do 24. 12.",
        "Plačati do 24. decembra",
        "Račun z dne 24. 12. 2026",
        "Klicati do 18h",
        "Klicati pred 18. uro",
        "Klicati ob 8. uri",
        "Klicati ob 8",
        "Klicati ob pol 8h",
        "Klicati ob pol 18. uri",
        "Klicati ob četrt na 18h",
        "Darilo ob 18. obletnici",
        "Darilo ob 18. rojstnem dnevu",
        "Spati 8h",
        "Koncert v petek 13.",
        "Koncert 24. ob 18h",
        "Koncert v petek, 24. 12.",
        "V petek naslednji teden klicati",
        "Naslednji teden v petek klicati",
        "Klub prvi ponedeljek v mesecu",
        "Klub vsak drugi petek",
        "Letno poročilo oddati",
        "Iti na letno kopališče",
        "Zdravila 2x dnevno",
        "Pregled dvakrat letno",
        "Pogodbo podaljšati na 2 leti",
        "Vrniti čez 2 leti in pol",
        "Različica 24.12 preveriti",
        "Plačati 18.30 evra",
        "Dodati 1/2 limone",
        "Rezultat 3-2 zapisati",
        "Praznovati na trgu 1. maja",
        "Maja poklicati",
        "Poiskati sredino",
        "Smeti 31. 2.",
        "Smeti 24. 12. 2025",
        "Smeti ob 25h",
        "Smeti vsakih 100 dni",
        "Smeti vsak dan razen nedelje",
        "Smeti pet.",
        "Jutrišnji sestanek pripraviti",
        "Joga ponedeljek, sreda in petek",
        "Odprto ponedeljek do petek 18h",
        "Večerja 24.12 ob 20h",
        "Večerja 24/12 20:00",
        "Jutri",
    )

    private fun read(typed: String, title: String, date: String, time: String? = null, repeat: PhraseRepeat? = null) {
        val phrase = findDatePhrase(typed, "sl", now)
        assertEquals(typed, title, phrase?.titleWithout(typed))
        assertEquals(typed, LocalDate.parse(date), phrase!!.date)
        assertEquals(typed, time?.let(LocalTime::parse), phrase.time)
        assertEquals(typed, repeat, phrase.repeat)
    }

    @Test
    fun titlesAsTypedOnAPhone() {
        read("pokliči mamo jutri ob 18h", "pokliči mamo", "2026-12-24", "18:00")
        read("zobar v torek ob 14.30", "zobar", "2026-12-29", "14:30")
        read("plačaj najemnino 1. januarja", "plačaj najemnino", "2027-01-01")
        read("smeti vsak ponedeljek", "smeti", "2026-12-28", repeat = weekly(MONDAY))
        read("pojutrisnjem vrni knjige", "vrni knjige", "2026-12-25")
        read("frizer petek ob 9:15 pri Ani", "frizer pri Ani", "2026-12-25", "09:15")
        read("rojstni dan babice 3. avgusta", "rojstni dan babice", "2027-08-03")
        read("tehnični čez 6 mesecev", "tehnični", "2027-06-23")
        read("zalij rože vsake 3 dni", "zalij rože", "2026-12-23", repeat = daily(3))
        read("potni list čez eno leto", "potni list", "2027-12-23")
        read(
            "vsak torek in cetrtek plavanje ob 17h", "plavanje", "2026-12-24", "17:00", repeat = weekly(TUESDAY, THURSDAY),
        )
        read("sestanek naslednji ponedeljek 14h", "sestanek", "2026-12-28", "14:00")
        read("danes prevzemi paket", "prevzemi paket", "2026-12-23")
        read("vecerja ob 19. uri", "vecerja", "2026-12-23", "19:00")
        read("24. 12. kupi darila", "kupi darila", "2026-12-24")
        read("film v soboto ob 20.15", "film", "2026-12-26", "20:15")
        read("zdravila ob 8h zjutraj", "zdravila", "2026-12-24", "08:00")
        read("klic čez teden dni", "klic", "2026-12-30")
        read("klic čez 14 dni", "klic", "2027-01-06")
        read("kosilo pri mami v nedeljo ob 12h", "kosilo pri mami", "2026-12-27", "12:00")
        read("kosilo pri mami v nedeljo ob 13. uri", "kosilo pri mami", "2026-12-27", "13:00")
        read("nakup kruh, mleko jutri", "nakup kruh, mleko", "2026-12-24")
        read("jutri kupi 3 kruhe", "kupi 3 kruhe", "2026-12-24")
        read("jutri, pokliči Ano", "pokliči Ano", "2026-12-24")
        read("v sredo 30.12. zdravnik ob 10:20", "zdravnik", "2026-12-30", "10:20")
        read("v sredo 30. decembra zdravnik", "zdravnik", "2026-12-30")
        read("zdravnik sreda 30. 12. 2026 ob 10.20", "zdravnik", "2026-12-30", "10:20")
        read("vsako leto servis", "servis", "2026-12-23", repeat = yearly())
        read("ob sobotah trznica", "trznica", "2026-12-26", repeat = weekly(SATURDAY))
        read("ob sobotah in nedeljah počitek", "počitek", "2026-12-26", repeat = weekly(SATURDAY, SUNDAY))
        read("miza za 4 ob 19h", "miza za 4", "2026-12-23", "19:00")
        read("miza za 4 v petek ob 19.30", "miza za 4", "2026-12-25", "19:30")
        read("vlak 18:47 peron 3", "vlak peron 3", "2026-12-23", "18:47")
        read("poglavje 2.3.", "poglavje", "2027-03-02")
        read("silvestrovanje 31. decembra ob 20h pri Marku", "silvestrovanje pri Marku", "2026-12-31", "20:00")
        read("trening vsak dan ob 6h", "trening", "2026-12-24", "06:00", repeat = daily())
        read("ob 20h nogomet", "nogomet", "2026-12-23", "20:00")
        read("nogomet nocoj ob 20h", "nogomet nocoj", "2026-12-23", "20:00")
        read("nogomet drevi ob 20.45", "nogomet drevi", "2026-12-23", "20:45")
        read("v soboto zjutraj ob 9h tržnica", "tržnica", "2026-12-26", "09:00")
        read("v soboto ob 9h zjutraj tržnica", "tržnica", "2026-12-26", "09:00")
        read("sobota zame", "zame", "2026-12-26")
        read("seja 5. maj 2027", "seja", "2027-05-05")
        read("5. razred roditeljski v torek ob 17.00", "5. razred roditeljski", "2026-12-29", "17:00")
        read("danes zvečer ob 8h film", "film", "2026-12-23", "20:00")
        read("ob dnevu žena 8. marca rože", "ob dnevu žena rože", "2027-03-08")
        read("večerja 25. decembra 17h", "večerja", "2026-12-25", "17:00")
        read("v petek ob 7:00 zgodaj vstati", "zgodaj vstati", "2026-12-25", "07:00")
        read("v torek ob 8.15 zobar", "zobar", "2026-12-29", "08:15")
        read("piknik 5. 6. ob 14h", "piknik", "2027-06-05", "14:00")
        read("piknik 5.6. pri jezeru", "piknik pri jezeru", "2027-06-05")
        read("kviz 1. 1. 2027", "kviz", "2027-01-01")
        read("v ponedeljek zjutraj ob 8:00 dežurstvo", "dežurstvo", "2026-12-28", "08:00")
        read("naslednjo soboto poroka", "poroka", "2026-12-26")
        read(
            "tržnica vsako soboto in nedeljo ob 10:00", "tržnica", "2026-12-26", "10:00", repeat = weekly(SATURDAY, SUNDAY),
        )
        read("vsakih 14 dni zalij", "zalij", "2026-12-23", repeat = daily(14))
        read("kosilo v četrtek 24. december ob 18.00", "kosilo", "2026-12-24", "18:00")
        read("rok 15. januar", "rok", "2027-01-15")
        read("dne 5.1.2027 pregled", "pregled", "2027-01-05")
        read("pregled 5.1.27 ob 7.40", "pregled", "2027-01-05", "07:40")
        read("pregled 5.1. ob 7.40", "pregled", "2027-01-05", "07:40")
        read("bus 6 ob 14:20", "bus 6", "2026-12-23", "14:20")
        read("plačilo mesečno", "plačilo", "2026-12-23", repeat = monthly())
        read("čez 3 dni dopust", "dopust", "2026-12-26")
        read("ob 13. uri kosilo", "kosilo", "2026-12-23", "13:00")
        read("rok 3. februar 2027", "rok", "2027-02-03")
        read("rok 15. januarja 12:30", "rok", "2027-01-15", "12:30")
        read("vsak teden ob torkih tek", "vsak teden tek", "2026-12-29", repeat = weekly(TUESDAY))
        read("vsak teden v torek tek", "tek", "2026-12-29", repeat = weekly(TUESDAY))
        read("seja 5. aprila 14 h", "seja", "2027-04-05", "14:00")
        read("večerja 25. december 17 h", "večerja", "2026-12-25", "17:00")
        read("kolo vsak petek ob 18h", "kolo", "2026-12-25", "18:00", repeat = weekly(FRIDAY))
        read("piknik v soboto 5. 6.", "piknik", "2027-06-05")
        read("tek v torek proti 18h", "tek proti 18h", "2026-12-29")
    }

    @Test
    fun titlesAsTypedOnAPhoneWithoutADate() = slovenian.checkNone(
        "reci dobro jutro", "kava vsako jutro", "telovadba jutri zjutraj", "telovadba jutri popoldan",
        "bozic sredi decembra", "kino v nedeljo zvecer", "služba od ponedeljka do petka", "služba od 8h do 16h",
        "klic med 10. in 12. uro", "1/2 kg moke", "verzija 24.12", "3. nadstropje", "klici 041 224 182",
        "klici 041/224-182", "olimpija maribor 3:2", "olimpija maribor 3-2", "petkova vaja", "danes teden zdravnik",
        "bus ob pol 8", "bus ob pol osmih", "bus cetrt na 8", "bus petnajst do osmih", "veliki petek",
        "crni petek nakupi", "ulica 1. maja 5", "cesta 27. aprila 31", "parkiranje čez 2 uri", "posodi 18,30 evra",
        "petek naslednji teden zobar", "zobar v petek čez teden dni", "zobar v petek čez 14 dni", "sestanek do petka",
        "sestanek pred petkom", "rok do jutri", "naloga za ponedeljek", "sveto leto", "vsake pol leta zobar",
        "vsak drugi dan zalivaj", "vsak drugi teden smeti", "vsak delovni dan", "vsak prvi petek v mesecu",
        "ob sobotah zjutraj trznica", "kurz 1.25", "poglavje 3. 4. in 5.", "dopust 1. do 5. januarja",
        "dopust od 28. 12. naprej", "kolo vsak petek popoldne", "kuhaj 2 h", "spanje 8 ur", "delo 24 ur",
        "cez en dan", "sreda", "zlata sredina", "maj 2027 dopust", "5. razred roditeljski v torek 17.00",
        "računi do konca meseca", "elektrika 45,90 € do 15. 1.", "dvakrat na teden tek",
        "jutri zgodaj ob 7:00 vstati", "v petek pozno ob 22h film", "torek 8.15 zobar", "rojen 5. 6. 1980",
        "rojstni dan Luka 12. 3. 2015", "v ponedeljek popoldne dežurstvo ob 15h", "v soboto naslednji teden poroka",
        "vsako drugo soboto", "vsako soboto in nedeljo ob 10:00", "vsake 2 uri kapljice", "po petku",
        "konec tedna izlet", "sobota, nedelja prosto", "v sredo popoldne", "v sredi tedna", "na sredo mize",
        "na sredo mize položi prt", "sestanek na sredo prestavljen", "prestavi na petek",
        "v četrtek 24. december ob 18.00", "rok do 15. januarja", "pregled 5.1 ob 7.40", "bus 6 do 14:20",
        "zdravilo 3 dni", "zdravilo na 8 ur", "letna karta", "letno", "mesečno plačilo", "od jutri dieta",
        "seja 5. april 14 h",
    )
}
