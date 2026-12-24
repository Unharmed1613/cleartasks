package eu.cleartasks.app.core.phrases

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import java.time.DayOfWeek.FRIDAY
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.SUNDAY
import java.time.DayOfWeek.THURSDAY
import java.time.DayOfWeek.TUESDAY
import java.time.DayOfWeek.WEDNESDAY
import java.time.LocalDate
import java.time.LocalTime

class TurkishRulesTest {
    private val turkish = PhraseTester("tr", "Çöp")

    private fun all(date: String, vararg texts: String, time: String? = null, repeat: PhraseRepeat? = null) =
        texts.forEach { turkish.check(it, date, time, repeat) }

    @Test
    fun daysNextToToday() {
        all("2026-12-23", "bugün", "BUGÜN", "bugun", "bu gün")
        all("2026-12-24", "yarın", "YARIN", "yarin")
        all("2026-12-25", "öbür gün", "obur gun", "öbürsü gün", "yarın değil öbür gün", "yarından sonraki gün")
    }

    @Test
    fun aWeekdayIsTheFirstOneAfterToday() {
        all(
            "2026-12-25", "Cuma", "cuma günü", "gelecek Cuma", "önümüzdeki cuma", "bu cuma",
            "gelecek cuma günü", "CUMA GÜNÜ",
        )
        all("2026-12-29", "Salı", "salı günü", "SALI", "sali gunu")
        all("2026-12-30", "Çarşamba", "carsamba", "çarsamba günü")
        all("2026-12-24", "Perşembe", "persembe")
        all("2026-12-26", "cumartesi")
        all("2026-12-28", "pazartesi", "Pazartesi günü")
    }

    @Test
    fun sundayNeedsMoreThanItsName() {
        all("2026-12-27", "pazar günü", "bu pazar", "gelecek pazar", "önümüzdeki pazar günü")
        all("2026-12-27", "Pazar 10:00", "pazar saat 10:00", "pazar sabahı 10'da", time = "10:00")
        turkish.checkNone("Çöp pazar", "Pazar alışverişi yap", "Pazar arabasını tamir et", "Bu pazar yeri nerede", "Pazara git")
    }

    @Test
    fun theWeekdayOfNextWeek() {
        all("2027-01-01", "haftaya cuma", "gelecek hafta cuma günü", "önümüzdeki hafta cuma")
        all("2026-12-28", "haftaya pazartesi")
        all("2026-12-30", "haftaya bugün")
    }

    @Test
    fun distancesFromToday() {
        all("2026-12-26", "3 gün sonra", "üç gün sonra", "uc gun sonra")
        all("2027-01-06", "2 hafta sonra", "iki hafta sonra")
        all("2026-12-30", "bir hafta sonra", "1 hafta sonra")
        all("2027-01-23", "bir ay sonra")
        all("2027-12-23", "bir yıl sonra", "1 yil sonra")
        all("2027-01-03", "on bir gün sonra")
        all("2029-09-17", "999 gün sonra")
    }

    @Test
    fun writtenDates() {
        all(
            "2026-12-24", "24.12.", "24.12.2026", "24.12.26", "24/12/2026", "24/12/26", "24-12-2026", "24 Aralık",
            "24 ARALIK", "24 aralik", "24 Aralık 2026", "24 Aralık'ta", "24 Aralıkta", "24 Aralık 2026'da",
            "24 Aralık günü", "24/12 tarihinde", "24.12.2026 tarihinde", "24 Aralık Perşembe",
            "24 Aralık 2026 Perşembe günü", "Perşembe, 24 Aralık", "24.12.2026 Perşembe",
        )
        all("2027-02-03", "3 Şubat", "3 subat", "3 Şubat'ta")
        all("2027-08-30", "30 Ağustos", "30 agustos")
        all("2027-12-22", "22 Aralık")
        all("2026-12-23", "23.12.")
        all("2028-02-29", "29 Şubat")
    }

    @Test
    fun timesOfDay() {
        all(
            "2026-12-23", "18:30", "18:30'da", "18:30’da", "18:30da", "saat 18:30", "saat 18.30", "saat 18:30'da",
            "Saat 18.30’da", "SAAT 18:30", "saat 18:30 gibi", time = "18:30",
        )
        all("2026-12-23", "saat 18", "saat 18'de", "saat 18 civarında", time = "18:00")
        all("2026-12-24", "yarın 18:00", "yarın saat 18'de", "yarın 18:00'de", "24 Aralık saat 18'de", time = "18:00")
        all("2026-12-24", "saat 9.30", "09:30'da", time = "09:30")
        all("2026-12-25", "Cuma günü saat 15:05'te", time = "15:05")
    }

    @Test
    fun aPartOfTheDayWithAnHour() {
        all(
            "2026-12-24", "yarın akşam 8'de", "yarın akşam saat 8'de", "yarın akşam 8", "yarın saat akşam 8'de",
            "yarın akşam 20:00", "yarın gece 8'de", time = "20:00",
        )
        all("2026-12-24", "yarın sabah 9'da", "yarın sabah 9:00", "yarın sabah saat 9", "sabah 9'da", time = "09:00")
        all("2026-12-24", "yarın öğleden sonra 3'te", "yarın ogleden sonra saat 3", time = "15:00")
        all("2026-12-24", "yarın öğlen 1'de", time = "13:00")
        all("2026-12-25", "cuma akşamı 8'de", "Cuma akşamı saat 20:00", time = "20:00")
        all("2026-12-23", "bu akşam 8'de", "bu akşam 20:00", "bu gece 8'de", time = "20:00")
    }

    @Test
    fun recurrences() {
        all("2026-12-23", "her gün", "hergün", "günlük olarak", repeat = daily())
        all("2026-12-23", "her hafta", "haftada bir", "haftada bir kez", "haftalık olarak", repeat = weekly(WEDNESDAY))
        all("2026-12-23", "her ay", "ayda bir", "aylık olarak", repeat = monthly())
        all("2026-12-23", "her yıl", "her sene", "yılda bir", "yıllık olarak", repeat = yearly())
        turkish.check("her gün 20:00", "2026-12-23", "20:00", daily())
        turkish.check("her akşam 8'de", "2026-12-23", "20:00", daily())
        turkish.check("her yıl 24 Aralık", "2026-12-24", repeat = yearly())
    }

    @Test
    fun recurrencesOnWeekdays() {
        all("2026-12-28", "her Pazartesi", "her pazartesi günü", "pazartesi günleri", repeat = weekly(MONDAY))
        all("2026-12-29", "her salı", "SALI günleri", repeat = weekly(TUESDAY))
        all("2026-12-27", "her pazar", "pazar günleri", repeat = weekly(SUNDAY))
        all(
            "2026-12-25", "her Pazartesi ve Cuma", "her pazartesi, cuma", "pazartesi ve cuma günleri",
            repeat = weekly(MONDAY, FRIDAY),
        )
        all(
            "2026-12-23", "her pazartesi, çarşamba ve cuma", "her pazartesi, carsamba ve cuma günü",
            repeat = weekly(MONDAY, WEDNESDAY, FRIDAY),
        )
        turkish.check("her cuma akşamı 8'de", "2026-12-25", "20:00", weekly(FRIDAY))
    }

    @Test
    fun recurrencesWithAnInterval() {
        all(
            "2026-12-23", "2 haftada bir", "iki haftada bir", "her 2 haftada bir", "her iki haftada bir", "her 2 hafta",
            repeat = weekly(WEDNESDAY, interval = 2),
        )
        all("2026-12-23", "3 günde bir", "üç günde bir", "her 3 gün", repeat = daily(3))
        all("2026-12-23", "gün aşırı", repeat = daily(2))
        all("2026-12-23", "6 ayda bir", "altı ayda bir", repeat = monthly(6))
        all("2026-12-23", "2 yılda bir", repeat = yearly(2))
    }

    @Test
    fun partsOfTheDayAloneStay() = turkish.checkNone(
        "Çöp yarın akşam", "Çöp yarın sabah", "Çöp yarın öğleden sonra", "Çöp yarın öğlen", "Cuma akşamı sinema",
        "Pazar sabahı kahvaltı", "Bu akşam sinema", "Bu gece erken yat", "Her sabah ilaç", "Cuma akşamları spor",
        "Yarın akşam 6 kişi geliyor", "Çöp saat 6", "Çöp saat 6'da", "Yarın akşam 8'den sonra ara", "Yarın sabah 8-9 arası ara",
    )

    @Test
    fun spansStay() = turkish.checkNone(
        "Toplantı 10-12", "Toplantı 10:00-12:00", "Toplantı 10:00 - 12:00", "Toplantı 10:00 ile 12:00 arası",
        "Toplantı 10 ile 12 arasında", "Toplantı saat 13 - 15", "Toplantı 10:00'dan 12:00'ye kadar",
        "Tatil 24-26 Aralık", "Tatil 24.12. - 26.12.", "Tatil 24 Aralık - 3 Ocak", "Pazartesiden cumaya izin",
        "Pazartesi - Cuma izin", "Pazartesi ve cuma izin", "Tatil 24 ile 26 Aralık", "2-3 gün sonra ara",
        "İki üç gün sonra ara", "Bugün yarın ararım",
    )

    @Test
    fun whatOnlyLooksLikeADateStays() = turkish.checkNone(
        "yarın",
        "Yarınki toplantıyı hazırla",
        "Bugünkü notları oku",
        "Cuma günkü sunumu bitir",
        "Pazartesi'nin planını yaz",
        "Cuma'ya kadar bitir",
        "Yarına kadar bitir",
        "Yarın için sunum hazırla",
        "Cuma namazına git",
        "Salı pazarına uğra",
        "Efsane Cuma indirimlerine bak",
        "Geçen cuma ne oldu yaz",
        "Kışlık şalı yıka",
        "Günlük yaz",
        "Haftalık rapor",
        "Yıllık izin formu",
        "3 aylık abonelik al",
        "Günde bir elma ye",
        "Sınavdan 3 gün sonra ara",
        "Yirmi iki gün sonra ara",
        "2 saat 15 dakika çalış",
        "Fırın saat 20 dakika",
        "Filme saat 18 buçukta git",
        "Akşam 8 buçukta ara",
        "Sürüm 24.12 testi",
        "Sürüm 18.30'da hata",
        "1/2 kilo kıyma",
        "24-12 numaralı daire",
        "3.50 lira öde",
        "Oda 18'de toplantı",
        "Her hafta sonu temizlik",
        "Her ay sonu fatura",
        "Hafta içi her gün spor",
        "Cuma hariç her gün spor",
        "19 Mayıs Mahallesi muhtarını ara",
        "24.12.2025 tarihli fatura",
        "24.12.2026 tarihli fatura",
        "24 Aralık öncesi hediye al",
        "Çöpü at 18:00",
        "Mart planı",
        "Ocak temizliği",
        "Çöp 31.02.",
        "Çöp 25:00",
        "Çöp 24 Aralık Pazartesi",
        "Çöp 1000 gün sonra",
        "Çöp 100 günde bir",
        "Yarım saat yürü",
    )

    @Test
    fun wordsAroundThePhraseStay() {
        val typed = "Yarın 18:00'de Ayşe'yi ara"
        val phrase = findDatePhrase(typed, "tr", now)!!
        assertEquals("Ayşe'yi ara", phrase.titleWithout(typed))
    }

    /** What is left of a whole title, wherever the phrase stands. */
    private fun leaves(typed: String, title: String, date: String, time: String? = null, repeat: PhraseRepeat? = null) {
        val phrase = findDatePhrase(typed, "tr", now)
        assertNotNull(typed, phrase)
        assertEquals(
            typed, listOf(title, LocalDate.parse(date), time?.let(LocalTime::parse), repeat),
            listOf(phrase!!.titleWithout(typed), phrase.date, phrase.time, phrase.repeat),
        )
    }

    @Test
    fun titlesAsTyped() {
        leaves("yarın annemi ara", "annemi ara", "2026-12-24")
        leaves("yarin saat 15te disci", "disci", "2026-12-24", "15:00")
        leaves("saat 14 te dişçi", "dişçi", "2026-12-23", "14:00")
        leaves("cuma günü ayşeyle kahve", "ayşeyle kahve", "2026-12-25")
        leaves("salı günü saat 14:30 da toplantı", "toplantı", "2026-12-29", "14:30")
        leaves("YARIN IŞIĞI KAPAT", "IŞIĞI KAPAT", "2026-12-24")
        leaves("3 gün sonra kargoyu iade et", "kargoyu iade et", "2026-12-26")
        leaves("5 ocak 2027 vize randevusu", "vize randevusu", "2027-01-05")
        leaves("5 mart hastane randevusu", "hastane randevusu", "2027-03-05")
        leaves("5 mart mahkeme", "mahkeme", "2027-03-05")
        leaves("15/01/2027 pasaport yenile", "pasaport yenile", "2027-01-15")
        leaves("akşam 8 de maç izle", "maç izle", "2026-12-23", "20:00")
        leaves("sabah 9 da toplantı", "toplantı", "2026-12-24", "09:00")
        leaves("haftaya salı ahmet beyi ara", "ahmet beyi ara", "2026-12-29")
        leaves("yarın 3 ekmek al", "3 ekmek al", "2026-12-24")
        leaves("0532 123 45 67 yi ara yarın", "0532 123 45 67 yi ara", "2026-12-24")
        leaves("her gün ilaç iç", "ilaç iç", "2026-12-23", repeat = daily())
        leaves("her sabah 8 de ilaç", "ilaç", "2026-12-24", "08:00", repeat = daily())
        leaves("her pazartesi ve perşembe spor", "spor", "2026-12-24", repeat = weekly(MONDAY, THURSDAY))
        leaves("2 haftada bir çarşafları değiştir", "çarşafları değiştir", "2026-12-23", repeat = weekly(WEDNESDAY, interval = 2))
    }

    @Test
    fun titlesAsTypedWithoutADate() = turkish.checkNone(
        "cuma gününe kadar raporu bitir",
        "pazartesi gününün planı",
        "24 aralık gününe kadar öde",
        "cuma ya kadar bitir",
        "24 aralık a kadar öde",
        "saat 18 den sonra ara",
        "18:00 den sonra ara",
        "saat 18 e kadar bekle",
        "akşam 8 e kadar bitir",
        "her akşam 10 sayfa oku",
        "her sabah 2 bardak su",
        "bu akşam 10 sayfa oku",
        "sabah 5 km koş",
        "akşam 6 yumurta haşla",
        "sabah 2.50 lira ver",
        "saat 18.30 tl",
        "duvar saati 20 lira",
        "8:30 akşam yemeği",
        "1:30 saat çalış",
        "cumartesi pazar temizlik",
        "her cumartesi pazar koşu",
        "haftada bir gün spor",
        "3 4 gün sonra ara",
        "cuma abiyi ara",
        "15 temmuz şehitler köprüsü",
        "5 mart mah. 12",
        "saat 15 dakika geri al",
        "fenerbahçe 3-2",
        "atatürk cad. 24/12",
        "pazardan domates al",
        "kasım beyi ara",
        "mart kedisi",
        "2 hafta sonu izin",
        "yarım kilo kıyma",
    )
}
