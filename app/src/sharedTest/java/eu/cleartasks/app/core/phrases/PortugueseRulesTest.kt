package eu.cleartasks.app.core.phrases

import java.time.DayOfWeek.FRIDAY
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.SATURDAY
import java.time.DayOfWeek.THURSDAY
import java.time.DayOfWeek.TUESDAY
import java.time.DayOfWeek.WEDNESDAY
import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Test

class PortugueseRulesTest {
    private val portuguese = PhraseTester("pt", "Dentista")

    @Test
    fun daysNextToToday() {
        for (text in listOf("hoje", "Hoje", "para hoje", "hoje mesmo")) portuguese.check(text, "2026-12-23")
        for (text in listOf("amanhã", "AMANHÃ", "amanha", "para amanhã", "pra amanhã")) portuguese.check(text, "2026-12-24")
        for (text in listOf("depois de amanhã", "depois de amanha")) portuguese.check(text, "2026-12-25")
        portuguese.check("depois de amanhã às 18h", "2026-12-25", "18:00")
    }

    @Test
    fun aWeekdayIsTheFirstOneAfterToday() {
        for (text in listOf(
            "sexta-feira", "Sexta-feira", "sexta feira", "na sexta-feira", "nesta sexta-feira", "próxima sexta-feira",
            "na próxima sexta-feira", "na proxima sexta-feira", "sexta-feira que vem", "para sexta-feira",
            "para a sexta-feira", "na sexta", "na próxima sexta", "próxima sexta", "sexta que vem", "para sexta",
        )) portuguese.check(text, "2026-12-25")
        portuguese.check("segunda-feira", "2026-12-28")
        portuguese.check("na segunda", "2026-12-28")
        portuguese.check("na terça", "2026-12-29")
        portuguese.check("terca-feira", "2026-12-29")
        portuguese.check("quarta-feira", "2026-12-30")
        portuguese.check("quinta-feira", "2026-12-24")
        portuguese.check("sábado", "2026-12-26")
        portuguese.check("no sabado", "2026-12-26")
        portuguese.check("no próximo domingo", "2026-12-27")
    }

    @Test
    fun anOrdinalWithATimeIsAWeekday() {
        portuguese.check("segunda às 18h", "2026-12-28", "18:00")
        portuguese.check("na segunda às 18h", "2026-12-28", "18:00")
        portuguese.check("quarta 8h", "2026-12-30", "08:00")
        portuguese.check("sexta 20:30", "2026-12-25", "20:30")
        val typed = "Na sexta comprar pão"
        assertEquals("comprar pão", findDatePhrase(typed, "pt", now)!!.titleWithout(typed))
    }

    @Test
    fun distancesFromToday() {
        portuguese.check("em 3 dias", "2026-12-26")
        portuguese.check("em 1 dia", "2026-12-24")
        portuguese.check("daqui a 2 semanas", "2027-01-06")
        portuguese.check("dentro de 2 semanas", "2027-01-06")
        portuguese.check("em uma semana", "2026-12-30")
        portuguese.check("em um mês", "2027-01-23")
        portuguese.check("em 1 mes", "2027-01-23")
        portuguese.check("em 2 meses", "2027-02-23")
        portuguese.check("daqui a um ano", "2027-12-23")
        portuguese.check("em 2 anos", "2028-12-23")
    }

    @Test
    fun writtenDates() {
        for (text in listOf(
            "24 de dezembro", "24 dezembro", "24 de Dezembro de 2026", "24 de dezembro 2026", "dia 24 de dezembro",
            "no dia 24 de dezembro", "em 24 de dezembro", "para o dia 24 de dezembro", "quinta-feira, 24 de dezembro",
            "quinta, 24 de dezembro", "24/12/2026", "24/12/26", "24-12-2026", "24.12.2026", "dia 24/12", "no dia 24/12",
            "dia 24-12", "dia 24.12", "quinta 24/12", "2026-12-24",
        )) portuguese.check(text, "2026-12-24")
        portuguese.check("na próxima sexta-feira, 8 de janeiro", "2027-01-08")
        portuguese.check("1º de janeiro", "2027-01-01")
        portuguese.check("1 de janeiro", "2027-01-01")
        portuguese.check("3 de março", "2027-03-03")
        portuguese.check("3 de marco", "2027-03-03")
        portuguese.check("22 de dezembro", "2027-12-22")
    }

    @Test
    fun timesWithMinutes() {
        for (text in listOf(
            "18:30", "às 18:30", "as 18:30", "18:30h", "às 18.30", "18h30", "às 18h30", "as 18h30", "18h30min", "18H30",
            "para as 18h30",
        )) portuguese.check(text, "2026-12-23", "18:30")
        portuguese.check("6h30", "2026-12-24", "06:30")
        portuguese.check("às 2h30", "2026-12-24", "02:30")
    }

    @Test
    fun fullHours() {
        for (text in listOf("às 18", "às 18h", "as 18h", "18h", "18 h", "às 18 horas", "as 18 horas", "ÀS 18H")) {
            portuguese.check(text, "2026-12-23", "18:00")
        }
        portuguese.check("6h", "2026-12-24", "06:00")
        portuguese.check("amanhã 8h", "2026-12-24", "08:00")
        portuguese.check("amanhã às 2h", "2026-12-24", "02:00")
    }

    @Test
    fun hoursWithAPartOfTheDay() {
        portuguese.check("às 6 da tarde", "2026-12-23", "18:00")
        portuguese.check("6 da tarde", "2026-12-23", "18:00")
        portuguese.check("às 6h da tarde", "2026-12-23", "18:00")
        portuguese.check("às 6h30 da tarde", "2026-12-23", "18:30")
        portuguese.check("às 6:30 da tarde", "2026-12-23", "18:30")
        portuguese.check("amanhã às 8 da manhã", "2026-12-24", "08:00")
        portuguese.check("às 8 horas da noite", "2026-12-23", "20:00")
        portuguese.check("amanhã às 5 da madrugada", "2026-12-24", "05:00")
        portuguese.check("às 6 pm", "2026-12-23", "18:00")
        portuguese.check("amanhã à noite às 8", "2026-12-24", "20:00")
        portuguese.check("amanhã de manhã às 9h", "2026-12-24", "09:00")
        portuguese.check("sexta-feira à tarde às 15h", "2026-12-25", "15:00")
    }

    @Test
    fun recurrencesWithoutAnInterval() {
        for (text in listOf("diariamente", "todo dia", "todos os dias", "cada dia", "a cada dia")) {
            portuguese.check(text, "2026-12-23", repeat = daily())
        }
        for (text in listOf("semanalmente", "toda semana", "todas as semanas")) {
            portuguese.check(text, "2026-12-23", repeat = weekly(WEDNESDAY))
        }
        for (text in listOf("mensalmente", "todo mês", "todo mes", "todos os meses")) {
            portuguese.check(text, "2026-12-23", repeat = monthly())
        }
        for (text in listOf("anualmente", "todo ano", "todos os anos")) {
            portuguese.check(text, "2026-12-23", repeat = yearly())
        }
        portuguese.check("todo dia às 18h", "2026-12-23", "18:00", daily())
        portuguese.check("todo dia 8h", "2026-12-24", "08:00", daily())
    }

    @Test
    fun recurrencesOnWeekdays() {
        for (text in listOf(
            "toda segunda-feira", "toda segunda", "cada segunda-feira", "todas as segundas", "todas as segundas-feiras",
            "às segundas", "às segundas-feiras",
        )) portuguese.check(text, "2026-12-28", repeat = weekly(MONDAY))
        for (text in listOf("todo sábado", "todos os sábados", "aos sábados")) {
            portuguese.check(text, "2026-12-26", repeat = weekly(SATURDAY))
        }
        for (text in listOf(
            "toda segunda e sexta", "toda segunda-feira e sexta-feira", "todas as segundas e sextas", "às segundas e sextas",
        )) portuguese.check(text, "2026-12-25", repeat = weekly(MONDAY, FRIDAY))
        portuguese.check("toda segunda, quarta e sexta", "2026-12-23", repeat = weekly(MONDAY, WEDNESDAY, FRIDAY))
        portuguese.check("toda segunda às 19h", "2026-12-28", "19:00", weekly(MONDAY))
    }

    @Test
    fun recurrencesWithAnInterval() {
        portuguese.check("a cada 2 semanas", "2026-12-23", repeat = weekly(WEDNESDAY, interval = 2))
        portuguese.check("cada 3 dias", "2026-12-23", repeat = daily(3))
        portuguese.check("a cada 2 meses", "2026-12-23", repeat = monthly(2))
        portuguese.check("a cada 2 anos", "2026-12-23", repeat = yearly(2))
    }

    @Test
    fun aNumberBesideAPhraseCountsSomethingElse() {
        val table = "Mesa para 4 às 20h"
        assertEquals("Mesa para 4", findDatePhrase(table, "pt", now)!!.titleWithout(table))
        val minutes = "Meditar todo dia 10 minutos"
        assertEquals("Meditar 10 minutos", findDatePhrase(minutes, "pt", now)!!.titleWithout(minutes))
    }

    @Test
    fun ordinalsAreNoWeekdays() = portuguese.checkNone(
        "Imprimir segunda via da conta",
        "Marcar segunda consulta",
        "Comprar tinta na segunda loja",
        "Passar na quinta do João",
        "Tomar a segunda dose",
        "Estudar para a quarta prova",
        "Revisar terça parte",
        "Toda segunda semana do mês ligar",
        "Dentista segunda",
        "Ligar sexta",
        "Ler a quinta edição",
    )

    @Test
    fun daysThatAreNotMeant() = portuguese.checkNone(
        "amanhã",
        "Correr de manhã",
        "Dentista amanhã de manhã",
        "Dentista amanhã cedo",
        "Dentista amanhã à tarde",
        "Dentista hoje à noite",
        "Dentista sexta-feira à noite",
        "Dentista amanhã ao meio-dia",
        "Ler sobre a vida hoje em dia",
        "Preparar reunião de amanhã",
        "Preparar reunião de amanhã às 18h",
        "Preparar reunião de segunda-feira",
        "Preparar reunião de segunda às 18h",
        "Dizer até amanhã",
        "Férias até sexta-feira",
        "Curso de segunda a sexta",
        "Curso de segunda a sexta-feira",
        "Curso de segunda a sexta às 18h",
        "Curso segunda-sexta",
        "Academia segunda-feira e quinta-feira",
        "Academia na segunda e na quarta",
        "Ligar hoje ou amanhã",
        "Fotos de sábado",
        "Fotos sábado passado",
        "Procissão Sexta-feira Santa",
        "Almoço Domingo de Páscoa",
        "Missa Quarta-feira de Cinzas",
        "Consulta às 18h de amanhã",
        "Dentista dia 5 às 18h",
        "Dentista às 18h sexta",
        "Dentista sexta 8 às 18h",
        "Reunião na sexta-feira da semana que vem",
    )

    @Test
    fun datesThatAreNotMeant() = portuguese.checkNone(
        "Comprar 1/2 quilo de queijo",
        "Dividir em 1/2",
        "Testar versão 24.12",
        "Pagar 24.12.",
        "Dentista 24/12",
        "Viagem de 24 a 26 de dezembro",
        "Viagem 24-26 de dezembro",
        "Festa 24 e 25 de dezembro",
        "Viagem de 24 de dezembro a 2 de janeiro",
        "Férias a partir de 24/12/2026",
        "Compras na Rua 25 de Março",
        "Ver apartamento Avenida 9 de Julho",
        "Dentista 31 de fevereiro",
        "Dentista 24/12/2025",
        "Planejar maio",
        "Resposta em 5 dias úteis",
        "Dentista em 1000 dias",
        "Dentista a cada 100 dias",
        "Pagar aluguel todo dia 5",
        "Bater ponto todos os dias úteis",
        "Trabalhar todo o dia",
        "Nadar 3 vezes a cada semana",
        "Relatório semanal",
    )

    @Test
    fun timesThatAreNotMeant() = portuguese.checkNone(
        "Dentista às 6",
        "Dentista às 6 e meia",
        "Dentista às 18 e meia",
        "Dentista quinze para as 8 da noite",
        "Loja das 10h às 18h",
        "Loja das 10 às 18h",
        "Loja das 10 às 18",
        "Loja 10h às 18h",
        "Loja 10h - 18h",
        "Loja 10h-18h",
        "Loja 10:00 às 18:00",
        "Loja entre 10h e 18h",
        "Loja entre as 10 e as 18h",
        "Loja às 18h ou 19h",
        "Aberto até as 18h",
        "Aberto até às 18h",
        "Aberto até 18h",
        "Ligar depois das 18h",
        "Chegar antes das 18:30",
        "Remédio a cada 8h",
        "Remédio de 8 em 8h",
        "Remédio 8/8h",
        "Estudar 2h",
        "Filme de 2h30",
        "Garantir 8h de sono",
        "Dormir 8h por dia",
        "Escrever às 18 pessoas",
        "Comprar as 18 cadeiras",
        "Pagar 18.30 reais",
        "Foto 16:9",
        "Dentista 25h",
        "Dentista em 2 horas",
    )

    /** As typed on a phone: hasty, with names, amounts and places. */
    @Test
    fun asPeopleType() {
        fun check(typed: String, title: String, date: String, time: String? = null, repeat: PhraseRepeat? = null) {
            val phrase = findDatePhrase(typed, "pt", now)!!
            assertEquals(typed, title, phrase.titleWithout(typed))
            assertEquals(typed, LocalDate.parse(date), phrase.date)
            assertEquals(typed, time?.let(LocalTime::parse), phrase.time)
            assertEquals(typed, repeat, phrase.repeat)
        }
        check("dentista na sexta às 14h30", "dentista", "2026-12-25", "14:30")
        check("reuniao segunda as 9h", "reuniao", "2026-12-28", "09:00")
        check("pagar boleto no dia 15 de janeiro", "pagar boleto", "2027-01-15")
        check("depois de amanha ligar pro joao", "ligar pro joao", "2026-12-25")
        check("academia todas as tercas e quintas", "academia", "2026-12-24", repeat = weekly(TUESDAY, THURSDAY))
        check("remedio todo dia as 8 da noite", "remedio", "2026-12-23", "20:00", daily())
        check("consulta daqui a 2 semanas", "consulta", "2027-01-06")
        check("jantar domingo as 7 da noite", "jantar", "2026-12-27", "19:00")
        check("sexta que vem cinema", "cinema", "2026-12-25")
        check("sexta-feira, 18h: reunião", "reunião", "2026-12-25", "18:00")
        check("buscar as 3 criancas as 17h30", "buscar as 3 criancas", "2026-12-23", "17:30")
        check("flamengo 2x1 domingo", "flamengo 2x1", "2026-12-27")
        check("onibus 18h10 pra santos", "onibus pra santos", "2026-12-23", "18:10")
        check("toda sexta comprar pizza", "comprar pizza", "2026-12-25", repeat = weekly(FRIDAY))
        check("todo dia 10 minutos de leitura", "10 minutos de leitura", "2026-12-23", repeat = daily())
        check("jantar amanhã à noite 20h", "jantar", "2026-12-24", "20:00")
        check("jantar na sexta à noite às 8", "jantar", "2026-12-25", "20:00")
        check("jantar sexta à noite 20h", "jantar", "2026-12-25", "20:00")
        check("na segunda comprar pão às 18h", "comprar pão", "2026-12-28", "18:00")
        check("reuniao 14h com cliente na sexta", "reuniao com cliente", "2026-12-25", "14:00")
        check("treino toda segunda, quarta e sexta na academia às 7h", "treino na academia", "2026-12-25", "07:00", weekly(MONDAY, WEDNESDAY, FRIDAY))
    }

    @Test
    fun whatPeopleTypeThatIsNoDate() = portuguese.checkNone(
        "ligar 11 98765-4321",
        "comprar tecido na 25 de março",
        "r. 25 de março comprar tecido",
        "sexta-feira 13",
        "falar com a segunda mulher",
        "feira de domingo",
        "às 7 e meia da noite pizza",
        "viagem do dia 3 ao dia 10 de janeiro",
        "todo dia 10 pagar luz",
        "todo dia 5 aluguel",
        "aluguel dia 5 de cada mês",
        "aluguel todo mês dia 5",
        "todo dia primeiro pagar aluguel",
        "festa todo dia 24 de dezembro",
        "correr todo dia menos domingo",
        "trocar reuniao de terça para quinta",
        "trocar reuniao das 14h para as 16h",
        "mudar consulta de amanhã para sexta-feira",
        "voo 25/12 às 18h",
        "dentista sex 18:30",
        "dentista 24 dez 18h30",
        "dentista sexta semana que vem",
        "dentista na semana que vem às 18h",
        "remédio 8h, 14h e 20h",
        "médico amanhã cedo às 7h",
        "amanhã à tarde dentista às 18h",
        "jantar sexta com ana às 20h",
        "reuniao 14h com cliente sexta",
    )
}
