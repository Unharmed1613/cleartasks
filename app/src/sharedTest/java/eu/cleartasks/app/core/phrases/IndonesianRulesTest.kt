package eu.cleartasks.app.core.phrases

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import java.time.DayOfWeek.FRIDAY
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.SATURDAY
import java.time.DayOfWeek.SUNDAY
import java.time.DayOfWeek.THURSDAY
import java.time.DayOfWeek.WEDNESDAY
import java.time.LocalDate
import java.time.LocalTime

class IndonesianRulesTest {
    private val indonesian = PhraseTester("in", "Rapat")

    @Test
    fun bothCodesOfTheLanguage() = PhraseTester("id", "Rapat").check("besok jam 18", "2026-12-24", "18:00")

    @Test
    fun daysNextToToday() {
        indonesian.check("hari ini", "2026-12-23")
        indonesian.check("besok", "2026-12-24")
        indonesian.check("BESOK", "2026-12-24")
        indonesian.check("esok", "2026-12-24")
        indonesian.check("lusa", "2026-12-25")
    }

    @Test
    fun weekdayIsTheFirstOneAfterToday() {
        for (text in listOf(
            "Jumat", "hari Jumat", "pada hari Jumat", "Jumat depan", "hari Jumat depan", "Jumat ini", "Jum'at", "Jum’at",
        )) indonesian.check(text, "2026-12-25")
        indonesian.check("Rabu", "2026-12-30")
        indonesian.check("Senin", "2026-12-28")
        indonesian.check("hari Minggu", "2026-12-27")
        indonesian.check("Ahad", "2026-12-27")
        indonesian.check("besok Kamis", "2026-12-24")
    }

    @Test
    fun distancesFromToday() {
        indonesian.check("dalam 3 hari", "2026-12-26")
        indonesian.check("3 hari lagi", "2026-12-26")
        indonesian.check("dalam 2 minggu", "2027-01-06")
        indonesian.check("dua minggu lagi", "2027-01-06")
        indonesian.check("dalam seminggu", "2026-12-30")
        indonesian.check("seminggu lagi", "2026-12-30")
        indonesian.check("sebulan lagi", "2027-01-23")
        indonesian.check("dalam satu bulan", "2027-01-23")
        indonesian.check("3 bulan lagi", "2027-03-23")
        indonesian.check("setahun lagi", "2027-12-23")
        indonesian.check("dalam 2 tahun", "2028-12-23")
    }

    @Test
    fun writtenDates() {
        for (text in listOf(
            "24 Desember", "24 Desember 2026", "tanggal 24 Desember", "pada 24 Desember", "tgl. 24 Desember",
            "pada tanggal 24 Desember 2026", "Kamis, 24 Desember 2026", "hari Kamis, 24 Desember",
            "24/12/2026", "24/12/26", "24-12-2026", "24.12.2026", "tanggal 24/12", "tgl 24/12", "tanggal 24.12", "2026-12-24",
        )) indonesian.check(text, "2026-12-24")
        indonesian.check("Minggu, 27 Desember", "2026-12-27")
        indonesian.check("1 Februari", "2027-02-01")
        indonesian.check("22 Desember", "2027-12-22")
        indonesian.check("29 Februari", "2028-02-29")
        indonesian.check("17 Agustus", "2027-08-17")
        indonesian.check("5 Nopember", "2027-11-05")
    }

    @Test
    fun timesOfDay() {
        indonesian.check("18:30", "2026-12-23", "18:30")
        for (text in listOf(
            "jam 18.30", "jam 18:30", "pukul 18.30", "pkl 18.30", "pkl. 18.30", "pukul 18.30 WIB", "18.30 WIB",
            "jam 6.30 sore", "6.30 sore", "6:30 malam",
        )) indonesian.check(text, "2026-12-23", "18:30")
        indonesian.check("besok jam 18", "2026-12-24", "18:00")
        indonesian.check("jam 13", "2026-12-23", "13:00")
        indonesian.check("besok pukul 8.30", "2026-12-24", "08:30")
        PhraseTester("in", "Rapat jam 8").check("besok", "2026-12-24")
        indonesian.check("24 Desember 2026 jam 18", "2026-12-24", "18:00")
    }

    @Test
    fun fullHoursNeedAPartOfTheDay() {
        indonesian.check("besok jam 6 sore", "2026-12-24", "18:00")
        indonesian.check("besok jam 6 pagi", "2026-12-24", "06:00")
        indonesian.check("besok jam 3 dini hari", "2026-12-24", "03:00")
        indonesian.check("jam 12 siang", "2026-12-23", "12:00")
        indonesian.check("jam 1 siang", "2026-12-23", "13:00")
        indonesian.check("jam 7 malam", "2026-12-23", "19:00")
        indonesian.check("jam 7 malam ini", "2026-12-23", "19:00")
        indonesian.checkNone("Rapat jam 6", "Rapat pukul 12", "Rapat jam 12 malam", "Rapat jam 1 malam")
    }

    @Test
    fun partOfTheDayBeforeTheHour() {
        indonesian.check("besok pagi jam 8", "2026-12-24", "08:00")
        indonesian.check("besok malam jam 19.00", "2026-12-24", "19:00")
        indonesian.check("Jumat malam pukul 8", "2026-12-25", "20:00")
        indonesian.check("nanti malam jam 7", "2026-12-23", "19:00")
        indonesian.check("sore ini jam 5", "2026-12-23", "17:00")
        PhraseTester("in", "Makan malam").check("jam 19.00", "2026-12-23", "19:00")
        PhraseTester("in", "Makan malam").check("hari Jumat", "2026-12-25")
    }

    @Test
    fun recurrences() {
        indonesian.check("setiap hari", "2026-12-23", repeat = daily())
        indonesian.check("tiap hari", "2026-12-23", repeat = daily())
        indonesian.check("setiap minggu", "2026-12-23", repeat = weekly(WEDNESDAY))
        indonesian.check("seminggu sekali", "2026-12-23", repeat = weekly(WEDNESDAY))
        indonesian.check("sekali seminggu", "2026-12-23", repeat = weekly(WEDNESDAY))
        indonesian.check("setiap bulan", "2026-12-23", repeat = monthly())
        indonesian.check("sebulan sekali", "2026-12-23", repeat = monthly())
        indonesian.check("setiap tahun", "2026-12-23", repeat = yearly())
        indonesian.check("setahun sekali", "2026-12-23", repeat = yearly())
        indonesian.check("setiap hari jam 18.30", "2026-12-23", "18:30", daily())
        indonesian.check("setiap tahun 24 Desember", "2026-12-24", repeat = yearly())
    }

    @Test
    fun recurrencesOnWeekdays() {
        indonesian.check("setiap Senin", "2026-12-28", repeat = weekly(MONDAY))
        indonesian.check("setiap hari Senin", "2026-12-28", repeat = weekly(MONDAY))
        indonesian.check("tiap Jum'at", "2026-12-25", repeat = weekly(FRIDAY))
        indonesian.check("setiap hari Minggu", "2026-12-27", repeat = weekly(SUNDAY))
        indonesian.check("setiap Senin dan Kamis", "2026-12-24", repeat = weekly(MONDAY, THURSDAY))
        indonesian.check("setiap Senin, Rabu, dan Jumat", "2026-12-23", repeat = weekly(MONDAY, WEDNESDAY, FRIDAY))
        indonesian.check("setiap Sabtu dan Minggu", "2026-12-26", repeat = weekly(SATURDAY, SUNDAY))
        indonesian.check("setiap Rabu jam 8 pagi", "2026-12-30", "08:00", weekly(WEDNESDAY))
    }

    @Test
    fun recurrencesWithAnInterval() {
        indonesian.check("setiap 2 minggu", "2026-12-23", repeat = weekly(WEDNESDAY, interval = 2))
        indonesian.check("setiap dua minggu", "2026-12-23", repeat = weekly(WEDNESDAY, interval = 2))
        indonesian.check("2 minggu sekali", "2026-12-23", repeat = weekly(WEDNESDAY, interval = 2))
        indonesian.check("setiap 3 hari sekali", "2026-12-23", repeat = daily(3))
        indonesian.check("tiap 6 bulan", "2026-12-23", repeat = monthly(6))
        indonesian.check("setiap 2 tahun", "2026-12-23", repeat = yearly(2))
    }

    @Test
    fun wordsWithAnotherMeaningStay() = indonesian.checkNone(
        "besok",
        // Week, Sunday or a place.
        "Belanja minggu depan", "Belanja ke Pasar Minggu", "Laporan minggu ini", "Ke gereja setiap Minggu",
        "Rapat Jumat minggu depan", "Belanja besok minggu",
        // The evening before.
        "Nonton malam Minggu", "Yasinan malam Jumat",
        "Salat Jumat", "Libur Jumat Agung", "Ziarah Jumat Kliwon", "Misa Rabu Abu", "Puasa Senin Kamis",
        "Kirim notulen Senin lalu", "Kumpul setiap Senin pertama", "Kumpul Sabtu Minggu",
        "Beli koran harian", "Bayar uang bulanan", "Ajukan cuti tahunan",
        "Belajar untuk hari esok", "Ketemu besok-besok saja", "Kirim besok lusa",
        "Masuk setiap hari kerja", "Baju untuk setiap hari raya", "Ganti sprei setiap awal bulan",
        "Bayar listrik setiap tanggal 20", "Bayar listrik setiap bulan tanggal 20", "Upacara setiap 17 Agustus",
        "Olahraga 2 kali dalam seminggu", "Rekap penjualan dalam 3 hari terakhir", "Sewa mobil tambah 2 hari lagi",
        "Tagihan dua puluh tiga hari lagi",
    )

    @Test
    fun partsOfTheDayAloneStay() = indonesian.checkNone(
        "Rapat besok pagi", "Rapat besok siang", "Rapat besok sore", "Rapat besok malam", "Rapat Jumat malam",
        "Rapat hari Jumat sore", "Lari setiap pagi", "Telepon Ibu nanti malam", "Ucapkan selamat pagi",
        "Rapat hari ini sore",
    )

    @Test
    fun spansStay() = indonesian.checkNone(
        "Rapat jam 13-15", "Rapat jam 13 - 15", "Rapat jam 13 sampai 15", "Rapat jam 10.00 s/d 12.00",
        "Rapat jam 10.00-12.00 WIB", "Rapat antara jam 13 dan 15", "Buka Senin sampai Jumat", "Buka Senin-Jumat",
        "Buka setiap Senin sampai Jumat", "Cuti 24-26 Desember", "Cuti 24 sampai 26 Desember",
        "Cuti 24 Desember - 2 Januari", "Cuti 24 dan 25 Desember", "Cuti tanggal 24/12 sampai 26/12",
        "Cuti tanggal 1-2", "Tukar jadwal Senin ke Rabu", "Cuti 2-3 hari lagi", "Kirim sebelum Jumat", "Cuti sampai 2 Januari",
    )

    @Test
    fun amountsAndOtherNumbersStay() = indonesian.checkNone(
        "Beli 1/2 kilo gula", "Beli 24/12 butir telur", "Coba versi 24.12", "Coba versi 2.10.27", "Bayar 18.30",
        "Parkir 2 jam 15 menit", "Parkir 2 jam 15 ribu", "Apotek 24 jam", "Beli jam tangan", "Rapat jam setengah 8",
        "Rapat jam 18 kurang 15", "Rapat jam 25", "Rapat 31 Februari", "Rapat 24 Desember 2025", "Rapat 24/12/2025",
        "Rapat Senin, 24 Desember 2026", "Pesan hotel 2 malam", "Rapat setiap 100 hari", "Rapat dalam 1000 hari",
        "Rapat tanggal 24 jam 18.30", "Rapat minggu depan jam 18.30", "Foto kemarin jam 18.30", "Panggil 2 jam lagi",
        "Laporan April 20 halaman",
    )

    /** The whole title as typed, and what is left of it. */
    private fun check(typed: String, title: String, date: String, time: String? = null, repeat: PhraseRepeat? = null) {
        val phrase = findDatePhrase(typed, "in", now)
        assertNotNull(typed, phrase)
        assertEquals(typed, LocalDate.parse(date), phrase!!.date)
        assertEquals(typed, time?.let(LocalTime::parse), phrase.time)
        assertEquals(typed, repeat, phrase.repeat)
        assertEquals(typed, title, phrase.titleWithout(typed))
    }

    @Test
    fun titlesAsTyped() {
        check("besok bayar listrik 350rb", "bayar listrik 350rb", "2026-12-24")
        check("bayar arisan 200.000 lusa", "bayar arisan 200.000", "2026-12-25")
        check("meeting sama budi hari senin jam 09.30", "meeting sama budi", "2026-12-28", "09:30")
        check("bayar kos tgl 1 januari", "bayar kos", "2027-01-01")
        check("telepon bank besok pagi jam 9", "telepon bank", "2026-12-24", "09:00")
        check("servis motor 2 minggu lagi", "servis motor", "2027-01-06")
        check("nonton bola hari minggu jam 8 malam", "nonton bola", "2026-12-27", "20:00")
        check("besok jam 5 subuh ke bandara", "ke bandara", "2026-12-24", "05:00")
        check("jam 3 sore ketemu pak andi", "ketemu pak andi", "2026-12-23", "15:00")
        check("ke dokter hari kamis tgl 24 desember jam 10.15", "ke dokter", "2026-12-24", "10:15")
        check("servis ac minggu tgl 27 desember", "servis ac", "2026-12-27")
        check("pesan meja jam 7 malam untuk 4 orang", "pesan meja untuk 4 orang", "2026-12-23", "19:00")
        check("nanti sore jam 4 jemput adik", "jemput adik", "2026-12-23", "16:00")
        check("nanti jam 4 sore jemput adik", "jemput adik", "2026-12-23", "16:00")
        check("makan siang sama ani besok", "makan siang sama ani", "2026-12-24")
        check("kontrol gigi 15/1/2027", "kontrol gigi", "2027-01-15")
        check("minum obat setiap hari jam 20.00", "minum obat", "2026-12-23", "20:00", daily())
        check("vitamin 2 hari sekali", "vitamin", "2026-12-23", repeat = daily(2))
        check("tiap jumat malam jam 7 ngaji", "ngaji", "2026-12-25", "19:00", weekly(FRIDAY))
        check("setiap senin dan kamis jam 16.00 futsal", "futsal", "2026-12-24", "16:00", weekly(MONDAY, THURSDAY))
        check(
            "setiap hari senin, rabu, jumat jam 7 malam les", "les", "2026-12-23", "19:00",
            weekly(MONDAY, WEDNESDAY, FRIDAY),
        )
    }

    @Test
    fun titlesAsTypedWithoutADate() = indonesian.checkNone(
        "kemarin lusa ketemu tono", "kirim ke jl. 17 agustus no 5", "antar barang ke jalan 17 agustus 45",
        "dalam sehari minum 2 liter", "cek dalam 3 hari kerja", "hari ini atau besok telepon", "rapat besok atau jumat",
        "potong rambut minggu jam 10.00", "minggu pagi jam 8 gereja", "rapat sabtu dan minggu jam 10.00",
        "setiap minggu dan senin jam 10.00 rapat", "beli 1/2 kg gula", "timnas menang 3-1", "harga bensin 12.500",
        "telp 0812-3456-7890", "minum obat 3 kali sehari", "jam 7 kurang 15 berangkat", "3 hari lalu kirim barang",
        "kumpul malam jumat jam 8 malam", "gajian tanggal 25 bulan ini", "sewa 2 hari 1 malam", "baju sehari-hari",
    )
}
