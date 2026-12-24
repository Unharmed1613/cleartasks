package eu.cleartasks.app.core.phrases

import java.time.DayOfWeek.FRIDAY
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.SATURDAY
import java.time.DayOfWeek.SUNDAY
import java.time.DayOfWeek.THURSDAY
import java.time.DayOfWeek.TUESDAY
import java.time.DayOfWeek.WEDNESDAY
import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Test

class SpanishRulesTest {
    private val spanish = PhraseTester("es", "Dentista")

    @Test
    fun daysNextToToday() {
        for (text in listOf("hoy", "Hoy", "para hoy", "hoy mismo")) spanish.check(text, "2026-12-23")
        for (text in listOf("mañana", "MAÑANA", "manana", "para mañana", "mañana mismo")) spanish.check(text, "2026-12-24")
        for (text in listOf("pasado mañana", "pasado manana", "para pasado mañana")) spanish.check(text, "2026-12-25")
    }

    @Test
    fun aWeekdayIsTheFirstOneAfterToday() {
        for (text in listOf(
            "viernes", "Viernes", "el viernes", "este viernes", "próximo viernes", "el próximo viernes",
            "el proximo viernes", "el viernes que viene", "el viernes próximo", "para el viernes",
        )) spanish.check(text, "2026-12-25")
        spanish.check("miércoles", "2026-12-30")
        spanish.check("miercoles", "2026-12-30")
        spanish.check("el sábado", "2026-12-26")
        spanish.check("sabado", "2026-12-26")
        spanish.check("domingo", "2026-12-27")
        spanish.check("lunes", "2026-12-28")
        spanish.check("el martes", "2026-12-29")
        spanish.check("jueves", "2026-12-24")
    }

    @Test
    fun distancesFromToday() {
        spanish.check("en 3 días", "2026-12-26")
        spanish.check("en 3 dias", "2026-12-26")
        spanish.check("en 1 día", "2026-12-24")
        spanish.check("dentro de 2 semanas", "2027-01-06")
        spanish.check("en una semana", "2026-12-30")
        spanish.check("en un mes", "2027-01-23")
        spanish.check("en 2 meses", "2027-02-23")
        spanish.check("dentro de un año", "2027-12-23")
        spanish.check("en 2 años", "2028-12-23")
    }

    @Test
    fun writtenDates() {
        for (text in listOf(
            "24 de diciembre", "24 diciembre", "el 24 de diciembre", "el día 24 de diciembre", "24 de Diciembre de 2026",
            "24 de diciembre del 2026", "24 de diciembre 2026", "para el 24 de diciembre", "jueves 24 de diciembre",
            "el jueves, 24 de diciembre", "24/12/2026", "24/12/26", "24-12-2026", "24-12-26", "24.12.2026",
            "el 24/12", "el 24-12", "el 24.12", "el día 24/12", "día 24/12", "el 24/12/2026", "jueves 24/12",
            "2026-12-24",
        )) spanish.check(text, "2026-12-24")
        spanish.check("el próximo viernes 8 de enero", "2027-01-08")
        spanish.check("1 de enero", "2027-01-01")
        spanish.check("1º de enero", "2027-01-01")
        spanish.check("3 de marzo", "2027-03-03")
        spanish.check("5 de setiembre", "2027-09-05")
        spanish.check("22 de diciembre", "2027-12-22")
        spanish.check("el 29/2", "2028-02-29")
    }

    @Test
    fun timesWithMinutes() {
        for (text in listOf(
            "18:30", "a las 18:30", "18:30 h", "18:30h", "18:30 horas", "a las 18:30 h", "a las 18.30", "18.30 h",
            "18h30", "a las 18h30", "para las 18:30",
        )) spanish.check(text, "2026-12-23", "18:30")
        spanish.check("a las 6:30", "2026-12-24", "06:30")
        spanish.check("mañana a la 1:30", "2026-12-24", "01:30")
    }

    @Test
    fun fullHours() {
        for (text in listOf("a las 18", "a las 18 h", "a las 18h", "a las 18 horas", "18 h", "18h", "18 hrs")) {
            spanish.check(text, "2026-12-23", "18:00")
        }
        spanish.check("mañana a las 18", "2026-12-24", "18:00")
        spanish.check("el viernes a las 20", "2026-12-25", "20:00")
    }

    @Test
    fun hoursWithAPartOfTheDay() {
        spanish.check("a las 6 de la tarde", "2026-12-23", "18:00")
        spanish.check("6 de la tarde", "2026-12-23", "18:00")
        spanish.check("a las 6:30 de la tarde", "2026-12-23", "18:30")
        spanish.check("mañana a las 8 de la mañana", "2026-12-24", "08:00")
        spanish.check("a las 9 de la noche", "2026-12-23", "21:00")
        spanish.check("mañana a las 5 de la madrugada", "2026-12-24", "05:00")
        spanish.check("a las 12 del mediodía", "2026-12-23", "12:00")
        spanish.check("a la 1 de la tarde", "2026-12-23", "13:00")
        spanish.check("el viernes 8 de la mañana", "2026-12-25", "08:00")
        for (text in listOf("a las 6 pm", "a las 6pm", "6 pm", "a las 6 p. m.", "a las 6 p.m.")) {
            spanish.check(text, "2026-12-23", "18:00")
        }
        spanish.check("mañana por la tarde a las 6", "2026-12-24", "18:00")
        spanish.check("el viernes por la noche a las 21:30", "2026-12-25", "21:30")
        spanish.check("mañana por la mañana a las 9", "2026-12-24", "09:00")
    }

    @Test
    fun recurrencesWithoutAnInterval() {
        for (text in listOf("diariamente", "a diario", "cada día", "cada dia", "todos los días")) {
            spanish.check(text, "2026-12-23", repeat = daily())
        }
        for (text in listOf("semanalmente", "cada semana", "todas las semanas")) {
            spanish.check(text, "2026-12-23", repeat = weekly(WEDNESDAY))
        }
        for (text in listOf("mensualmente", "cada mes", "todos los meses")) {
            spanish.check(text, "2026-12-23", repeat = monthly())
        }
        for (text in listOf("anualmente", "cada año", "todos los años")) {
            spanish.check(text, "2026-12-23", repeat = yearly())
        }
        spanish.check("todos los días a las 18:00", "2026-12-23", "18:00", daily())
        spanish.check("cada día 8 de la mañana", "2026-12-24", "08:00", daily())
    }

    @Test
    fun recurrencesOnWeekdays() {
        for (text in listOf("cada lunes", "todos los lunes", "los lunes")) {
            spanish.check(text, "2026-12-28", repeat = weekly(MONDAY))
        }
        spanish.check("todos los sábados", "2026-12-26", repeat = weekly(SATURDAY))
        for (text in listOf("cada lunes y viernes", "todos los lunes y viernes", "los lunes y los viernes")) {
            spanish.check(text, "2026-12-25", repeat = weekly(MONDAY, FRIDAY))
        }
        spanish.check("cada lunes, miércoles y viernes", "2026-12-23", repeat = weekly(MONDAY, WEDNESDAY, FRIDAY))
        spanish.check("los sábados y domingos", "2026-12-26", repeat = weekly(SATURDAY, SUNDAY))
        spanish.check("los jueves a las 19 h", "2026-12-24", "19:00", weekly(THURSDAY))
    }

    @Test
    fun recurrencesWithAnInterval() {
        spanish.check("cada 2 semanas", "2026-12-23", repeat = weekly(WEDNESDAY, interval = 2))
        spanish.check("cada 3 días", "2026-12-23", repeat = daily(3))
        spanish.check("cada 2 meses", "2026-12-23", repeat = monthly(2))
        spanish.check("cada 2 años", "2026-12-23", repeat = yearly(2))
    }

    @Test
    fun aNumberBesideARecurrenceCountsSomethingElse() {
        val phrase = findDatePhrase("Meditar cada día 10 minutos", "es", now)!!
        assertEquals("Meditar 10 minutos", phrase.titleWithout("Meditar cada día 10 minutos"))
    }

    @Test
    fun aTableForSome() {
        val typed = "Mesa para 6 a las 21:00"
        assertEquals("Mesa para 6", findDatePhrase(typed, "es", now)!!.titleWithout(typed))
    }

    @Test
    fun theMorningIsNotTomorrow() = spanish.checkNone(
        "mañana",
        "Correr por la mañana",
        "Pastillas de la mañana",
        "Yoga esta mañana",
        "Café cada mañana",
        "Pastilla mañana y noche",
        "Pastilla mañana, tarde y noche",
        "Turno de mañana",
        "Turno de tarde o mañana",
        "Una mañana de compras",
        "Mañana de limpieza",
        "Decir hasta mañana",
        "Preparar la reunión de mañana",
        "Preparar la reunión de mañana a las 18:00",
        "Dentista mañana por la mañana",
        "Dentista mañana por la tarde",
        "Dentista mañana temprano",
        "Dentista mañana a mediodía",
        "Dentista el viernes por la noche",
        "Dentista viernes tarde",
        "Dentista hoy por la tarde",
        "Leer sobre la vida hoy en día",
        "Llamar hoy o mañana",
    )

    @Test
    fun weekdaysThatAreNotMeant() = spanish.checkNone(
        "Preparar la reunión del lunes",
        "Preparar la reunión del lunes a las 18:00",
        "Cena del viernes",
        "Vacaciones de lunes a viernes",
        "Curso de lunes a viernes a las 18:00",
        "Curso del lunes al viernes",
        "Curso lunes-viernes",
        "Gimnasio lunes y jueves",
        "Gimnasio lunes, miércoles y viernes",
        "Notas de los lunes",
        "Fotos del lunes pasado",
        "Fotos lunes pasado",
        "Procesión Viernes Santo",
        "Compras Viernes Negro",
        "Reunión primer lunes del mes",
        "Vuelo a Santo Domingo",
        "Llamar a Domingo",
        "Cita a las 18:00 del viernes",
        "Cita a las 18:00 de mañana",
        "Informe el viernes de la semana que viene",
        "Dentista viernes 8 a las 18:30",
        "Dentista el 5 a las 18:30",
        "Dentista viernes 26/12/2026",
    )

    @Test
    fun datesThatAreNotMeant() = spanish.checkNone(
        "Comprar 1/2 kilo de queso",
        "Comprar el 1/2 kilo de queso",
        "Mirar página 3/4",
        "Probar versión 24.12",
        "Probar versión 1.2.30",
        "Pagar 24.12.",
        "Dentista 24-12",
        "Vacaciones del 24 al 26 de diciembre",
        "Vacaciones 24-26 de diciembre",
        "Fiesta el 24 y el 25 de diciembre",
        "Vacaciones del 24 de diciembre al 2 de enero",
        "Vacaciones desde el 24/12/2026",
        "Factura del 24 de diciembre",
        "Paquete a calle 2 de Mayo",
        "Mirar piso Avenida 9 de Julio 12",
        "Dentista 31 de febrero",
        "Dentista 24/12/2025",
        "Dentista 24 dic",
        "Planear mayo",
        "Respuesta en 5 días hábiles",
        "Dentista en 1000 días",
        "Dentista cada 100 días",
        "Pagar alquiler cada día 5",
        "Fichar todos los días laborables",
        "Nadar 3 veces cada semana",
        "Informe semanal",
        "Escribir diario",
    )

    @Test
    fun timesThatAreNotMeant() = spanish.checkNone(
        "Dentista a las 6",
        "Dentista a las 6 y media",
        "Dentista a las 18 y media",
        "Dentista a las 8 menos 5 de la tarde",
        "Dentista cuarto para las 8 de la noche",
        "Tienda de 10:00 a 12:00",
        "Tienda de 10 a 18 h",
        "Tienda de 10 a las 18",
        "Tienda de las 10 a las 18",
        "Tienda 10:00 a las 18:00",
        "Tienda a las 18 o 19",
        "Tienda entre las 10 y las 18",
        "Tienda entre las 18:00 y las 20:00",
        "Abierto hasta las 18:00",
        "Llegar sobre las 18:30",
        "Pastilla cada 8 horas",
        "Gotas cada 18 h",
        "Ayuno de 16 h",
        "Escribir a las 18 empresas",
        "Pagar 18.30 €",
        "Trabajar 7.50 h",
        "Foto 16:9",
        "Dentista 25:00",
        "Dentista a las 25",
        "Dentista en 2 horas",
    )

    /** As typed on a phone: hasty, with names, amounts and places. */
    @Test
    fun asPeopleType() {
        fun check(typed: String, title: String, date: String, time: String? = null, repeat: PhraseRepeat? = null) {
            val phrase = findDatePhrase(typed, "es", now)!!
            assertEquals(typed, title, phrase.titleWithout(typed))
            assertEquals(typed, LocalDate.parse(date), phrase.date)
            assertEquals(typed, time?.let(LocalTime::parse), phrase.time)
            assertEquals(typed, repeat, phrase.repeat)
        }
        check("cita medico el viernes a las 17", "cita medico", "2026-12-25", "17:00")
        check("llamar a marta pasado mañana a las 10:30", "llamar a marta", "2026-12-25", "10:30")
        check("el lunes dentista", "dentista", "2026-12-28")
        check("renovar DNI el 15 de enero de 2027", "renovar DNI", "2027-01-15")
        check("reunion mañana a las 6 de la tarde con ana", "reunion con ana", "2026-12-24", "18:00")
        check("regar plantas cada 3 dias", "regar plantas", "2026-12-23", repeat = daily(3))
        check("yoga todos los martes y jueves", "yoga", "2026-12-24", repeat = weekly(TUESDAY, THURSDAY))
        check("tomar pastilla todos los dias a las 9 de la noche", "tomar pastilla", "2026-12-23", "21:00", daily())
        check("itv dentro de 2 semanas", "itv", "2027-01-06")
        check("cena con pepe el sabado a las 21h", "cena con pepe", "2026-12-26", "21:00")
        check("examen el martes que viene a las 9 de la mañana", "examen", "2026-12-29", "09:00")
        check("comprar 2 kg de patatas el sabado", "comprar 2 kg de patatas", "2026-12-26")
        check("madrid 2 - barça 1 domingo", "madrid 2 - barça 1", "2026-12-27")
        check("fiesta el 31 de diciembre a las 12 de la noche", "fiesta a las 12 de la noche", "2026-12-31")
        check("mañana, 18:00, dentista", "dentista", "2026-12-24", "18:00")
        check("cena mañana por la noche 21:00", "cena", "2026-12-24", "21:00")
        check("cena el viernes noche a las 9", "cena", "2026-12-25", "21:00")
        check("cena esta noche a las 9:30 con ana", "cena con ana", "2026-12-23", "21:30")
        check("vuelo el 24/12 a las 18:00", "vuelo", "2026-12-24", "18:00")
        check("llegar tarde 18:00", "llegar tarde", "2026-12-23", "18:00")
        check("cada día 10 flexiones", "10 flexiones", "2026-12-23", repeat = daily())
    }

    @Test
    fun whatPeopleTypeThatIsNoDate() = spanish.checkNone(
        "llamar al 91 234 18 30",
        "resultado 3-1 del madrid",
        "piso c/ 2 de mayo 15",
        "leer el periodico del domingo",
        "domingo de ramos con abuela",
        "a las 20 personas invitadas mandar correo",
        "vacaciones del 3 al 10 de enero",
        "pagar alquiler el 1 de cada mes",
        "pagar alquiler cada mes el día 5",
        "cada día 5 pagar la luz",
        "el primer lunes de cada mes",
        "regalo cada 6 de enero",
        "basura cada 2 lunes",
        "correr todos los dias menos el domingo",
        "yoga cada lunes excepto el 28 de diciembre",
        "dentista la semana que viene lunes",
        "dentista viernes proxima semana a las 18:00",
        "cambiar cita del lunes para el jueves",
        "vuelo 24/12 a las 18:00",
        "hotel 24/12 a las 18:00",
        "dentista vie 18:30",
        "dentista 24 dic 18:30",
        "pastilla 8:00, 14:00 y 20:00",
        "medico mañana temprano 8:00",
        "mañana por la tarde dentista a las 18:00",
        "cena mañana noche 6 personas",
    )
}
