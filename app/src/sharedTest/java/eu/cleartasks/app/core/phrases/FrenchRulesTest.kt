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

class FrenchRulesTest {
    private val french = PhraseTester("fr", "Poubelle")

    @Test
    fun daysNextToToday() {
        for (text in listOf("aujourd'hui", "Aujourd’hui", "aujourdhui")) french.check(text, "2026-12-23")
        french.check("demain", "2026-12-24")
        for (text in listOf("après-demain", "apres-demain", "après demain", "APRÈS-DEMAIN")) {
            french.check(text, "2026-12-25")
        }
    }

    @Test
    fun aWeekdayIsTheFirstOneAfterToday() {
        for (text in listOf("vendredi", "Vendredi", "ce vendredi", "vendredi prochain")) french.check(text, "2026-12-25")
        french.check("mercredi", "2026-12-30")
        french.check("dimanche", "2026-12-27")
    }

    @Test
    fun distancesFromToday() {
        french.check("dans 1 jour", "2026-12-24")
        french.check("dans 3 jours", "2026-12-26")
        french.check("dans une semaine", "2026-12-30")
        french.check("dans 2 semaines", "2027-01-06")
        french.check("dans un mois", "2027-01-23")
        french.check("dans 2 mois", "2027-02-23")
        french.check("dans un an", "2027-12-23")
        french.check("dans 2 ans", "2028-12-23")
        french.check("dans une année", "2027-12-23")
        french.check("dans 2 annees", "2028-12-23")
    }

    @Test
    fun writtenDates() {
        for (text in listOf(
            "24/12/2026", "24/12/26", "le 24/12", "le 24/12/2026", "24-12-2026", "le 24-12", "24.12.2026",
            "24 décembre", "24 decembre", "le 24 décembre", "24 décembre 2026", "jeudi 24 décembre", "jeudi 24/12",
            "le jeudi 24 décembre 2026", "jeudi, le 24 décembre", "2026-12-24",
        )) french.check(text, "2026-12-24")
        french.check("1er janvier", "2027-01-01")
        french.check("le 1er février", "2027-02-01")
        french.check("15 août", "2027-08-15")
        french.check("15 aout", "2027-08-15")
        french.check("22 décembre", "2027-12-22")
    }

    @Test
    fun timesOfDay() {
        for (text in listOf(
            "18h30", "18 h 30", "18H30", "à 18h30", "a 18h30", "18:30", "à 18:30", "vers 18h30", "à 18 heures 30",
        )) french.check(text, "2026-12-23", "18:30")
        for (text in listOf("18h", "18 h", "à 18h", "à 18 heures", "18 heures")) french.check(text, "2026-12-23", "18:00")
        french.check("9h", "2026-12-24", "09:00")
        french.check("à 2h", "2026-12-24", "02:00")
        french.check("à 1h30", "2026-12-24", "01:30")
        french.check("demain 8h", "2026-12-24", "08:00")
        french.check("demain à 18h", "2026-12-24", "18:00")
        french.check("à 18h demain", "2026-12-24", "18:00")
        french.check("lundi 18h", "2026-12-28", "18:00")
        french.check("lundi 28 décembre à 18h", "2026-12-28", "18:00")
        french.check("vendredi 1er janvier 18h", "2027-01-01", "18:00")
        french.check("24/12/2026 à 18h30", "2026-12-24", "18:30")
        french.check("le 24/12 à 18h", "2026-12-24", "18:00")
    }

    @Test
    fun partsOfTheDayWithAnHour() {
        french.check("8h du matin", "2026-12-24", "08:00")
        french.check("6h du soir", "2026-12-23", "18:00")
        french.check("à 6 heures du soir", "2026-12-23", "18:00")
        french.check("3h de l'après-midi", "2026-12-23", "15:00")
        french.check("3h30 de l’apres-midi", "2026-12-23", "15:30")
        french.check("à 2 heures de la nuit", "2026-12-24", "02:00")
        french.check("demain matin à 8h", "2026-12-24", "08:00")
        french.check("demain soir à 20h", "2026-12-24", "20:00")
        french.check("demain soir, 20:30", "2026-12-24", "20:30")
        french.check("vendredi soir à 8h", "2026-12-25", "20:00")
        french.check("lundi après-midi 15h30", "2026-12-28", "15:30")
        french.check("ce soir à 20h", "2026-12-23", "20:00")
        french.check("ce soir 20:30", "2026-12-23", "20:30")
    }

    @Test
    fun recurrences() {
        for (text in listOf("tous les jours", "chaque jour", "quotidiennement")) {
            french.check(text, "2026-12-23", repeat = daily())
        }
        for (text in listOf("toutes les semaines", "chaque semaine")) {
            french.check(text, "2026-12-23", repeat = weekly(WEDNESDAY))
        }
        for (text in listOf("tous les mois", "chaque mois", "mensuellement")) {
            french.check(text, "2026-12-23", repeat = monthly())
        }
        for (text in listOf("tous les ans", "chaque année", "chaque annee", "toutes les années", "annuellement")) {
            french.check(text, "2026-12-23", repeat = yearly())
        }
        french.check("tous les jours à 8h", "2026-12-24", "08:00", daily())
    }

    @Test
    fun recurrencesOnWeekdays() {
        for (text in listOf("chaque lundi", "tous les lundis", "tous les lundi")) {
            french.check(text, "2026-12-28", repeat = weekly(MONDAY))
        }
        french.check("tous les lundis et vendredis", "2026-12-25", repeat = weekly(MONDAY, FRIDAY))
        french.check("tous les lundis et jeudis à 18 heures 30", "2026-12-24", "18:30", weekly(MONDAY, THURSDAY))
        french.check("chaque lundi, mercredi et vendredi", "2026-12-23", repeat = weekly(MONDAY, WEDNESDAY, FRIDAY))
        french.check("tous les lundis soir à 20h", "2026-12-28", "20:00", weekly(MONDAY))
    }

    @Test
    fun recurrencesWithAnInterval() {
        french.check("tous les 3 jours", "2026-12-23", repeat = daily(3))
        french.check("toutes les 2 semaines", "2026-12-23", repeat = weekly(WEDNESDAY, interval = 2))
        french.check("tous les 6 mois", "2026-12-23", repeat = monthly(6))
        french.check("tous les 2 ans", "2026-12-23", repeat = yearly(2))
    }

    @Test
    fun aNumberOfGuestsBeginsNoSpan() = PhraseTester("fr", "Table pour 4").check("à 20h", "2026-12-23", "20:00")

    @Test
    fun partsOfTheDayAloneStay() = french.checkNone(
        "Sport demain matin", "Sport demain soir", "Sport demain midi", "Sport demain après-midi", "Sport lundi soir",
        "Sport demain en fin de journée le matin", "Sport vendredi en soirée", "Sport ce soir", "Sport demain à midi",
        "Médicaments tous les matins", "Médicaments chaque soir à 20h", "Médicaments le matin à 8h",
        "Demain soir dîner chez Paul 20h", "Dîner 20h demain soir", "Café ce matin à 8h",
    )

    @Test
    fun spansStay() = french.checkNone(
        "Congés du lundi au vendredi", "Congés lundi à vendredi", "Congés du 24 au 26 décembre",
        "Congés du 24/12 au 26/12", "Congés du 24/12/2026 au 26/12/2026", "Réunion 10h-12h", "Réunion de 10h à 12h",
        "Réunion de 10 à 12h", "Réunion entre 10h et 12h", "Réunion 10h30 à 12h30", "Réunion 10:00 à 12:00",
        "Visite lundi ou mardi", "Congés jusqu'au 26 décembre",
    )

    @Test
    fun whatOnlyLooksLikeADateStays() = french.checkNone(
        "Fêter mardi gras",
        "Fermé lundi de Pâques",
        "Poisson vendredi saint",
        "Préparer la réunion de lundi",
        "Préparer la réunion de lundi 18h",
        "Lire le journal d'aujourd'hui",
        "Le monde de demain",
        "Piscine le lundi",
        "Remettre à demain",
        "Payer avant vendredi",
        "Rappeler avant 18h",
        "Yoga lundi en huit",
        "Yoga vendredi de la semaine prochaine",
        "Club le premier lundi du mois",
        "Marché un samedi sur deux",
        "Compte rendu de mardi dernier",
        "Concert vendredi 13",
        "Concert le 24 à 18h",
        "Concert lundi 24 décembre",
        "Rapport mensuel",
        "Dormir pendant 8h",
        "Sport 2h",
        "Film 1h30",
        "Marcher 8h par jour",
        "Trajet 6h de route",
        "Rappeler dans 2h",
        "Bus 8h et quart",
        "Bus 8h moins le quart",
        "Regarder le 20h",
        "Magasin ouvert 24h/24",
        "Appeler à 6 heures",
        "Dormir 8 heures",
        "Ajouter 1/2 kilo de farine",
        "Ajouter 1/2 citron",
        "Version 24.12 à tester",
        "Payer 18.30 euros",
        "Partir dans 2 ou 3 jours",
        "Partir dans un an et demi",
        "Livrer dans 3 jours ouvrés",
        "Médicament 2 fois tous les 3 jours",
        "Tous les jours sauf le lundi",
        "Rue du 8 mai 1945",
        "Poubelle 31/02/2027",
        "Poubelle 24/12/2025",
        "Poubelle 25h",
        "Poubelle tous les 100 jours",
        "Poubelle lun",
        "Réserver 18 h 30 personnes",
        "Le lendemain appeler Paul",
        "Yoga lundi, mercredi et vendredi",
        "Yoga lundi et vendredi à 18h",
        "Resto 24/12 à 20h",
        "Payer le loyer le 1er de chaque mois",
        "Tous les jours sauf dimanche courir",
        "Demain",
    )

    private fun read(typed: String, title: String, date: String, time: String? = null, repeat: PhraseRepeat? = null) {
        val phrase = findDatePhrase(typed, "fr", now)
        assertEquals(typed, title, phrase?.titleWithout(typed))
        assertEquals(typed, LocalDate.parse(date), phrase!!.date)
        assertEquals(typed, time?.let(LocalTime::parse), phrase.time)
        assertEquals(typed, repeat, phrase.repeat)
    }

    @Test
    fun titlesAsTypedOnAPhone() {
        read("appeler maman demain a 18h", "appeler maman", "2026-12-24", "18:00")
        read("dentiste mardi 14h30", "dentiste", "2026-12-29", "14:30")
        read("rdv coiffeur vendredi a 9h15 chez Paul", "rdv coiffeur chez Paul", "2026-12-25", "09:15")
        read("payer loyer 1er janvier", "payer loyer", "2027-01-01")
        read("vacances le 14/07", "vacances", "2027-07-14")
        read("apres demain rendre les livres", "rendre les livres", "2026-12-25")
        read("anniversaire de Léa le 3 aout", "anniversaire de Léa", "2027-08-03")
        read("sortir les poubelles tous les lundis", "sortir les poubelles", "2026-12-28", repeat = weekly(MONDAY))
        read("piano chaque mardi et jeudi à 17h", "piano", "2026-12-24", "17:00", repeat = weekly(TUESDAY, THURSDAY))
        read("vidange dans 6 mois", "vidange", "2027-06-23")
        read("arroser les plantes tous les 3 jours", "arroser les plantes", "2026-12-23", repeat = daily(3))
        read("renouveler passeport dans un an", "renouveler passeport", "2027-12-23")
        read("réunion lundi prochain 14 h", "réunion", "2026-12-28", "14:00")
        read("train 18h47 pour Lyon", "train pour Lyon", "2026-12-23", "18:47")
        read("resto avec Julie ce soir 20h", "resto avec Julie", "2026-12-23", "20:00")
        read("demain matin 8h kiné", "kiné", "2026-12-24", "08:00")
        read("kiné demain 8h30 rue Pasteur", "kiné rue Pasteur", "2026-12-24", "08:30")
        read("acheter 3 baguettes demain", "acheter 3 baguettes", "2026-12-24")
        read("appeler le garage samedi", "appeler le garage", "2026-12-26")
        read("virement 250 € le 5 janvier", "virement 250 €", "2027-01-05")
        read("controle technique le 12/03/2027 9h30", "controle technique", "2027-03-12", "09:30")
        read("demain appeler le dentiste", "appeler le dentiste", "2026-12-24")
        read("samedi 26 decembre brunch", "brunch", "2026-12-26")
        read("foot dimanche 15h stade", "foot stade", "2026-12-27", "15:00")
        read("black friday", "black", "2026-12-25")
        read("magasin ferme à 19h", "magasin ferme", "2026-12-23", "19:00")
        read("bus 38 à 18h05", "bus 38", "2026-12-23", "18:05")
        read("acheter lait, oeufs demain", "acheter lait, oeufs", "2026-12-24")
        read("demain c'est loin", "c'est loin", "2026-12-24")
        read("vendredi 8 janvier dentiste 10h", "dentiste", "2027-01-08", "10:00")
        read("2 mars 14h30 ophtalmo", "ophtalmo", "2027-03-02", "14:30")
        read("chapitre 3 et 4 demain", "chapitre 3 et 4", "2026-12-24")
        read("fete chez marc 31 decembre 20h", "fete chez marc", "2026-12-31", "20:00")
        read("rdv à 8h", "rdv", "2026-12-24", "08:00")
        read("rdv lundi vers 10h", "rdv", "2026-12-28", "10:00")
        read("école reprise lundi 4 janvier", "école reprise", "2027-01-04")
        read("gateau 4 personnes samedi 12h30", "gateau 4 personnes", "2026-12-26", "12:30")
        read("film 20h50 tf1", "film tf1", "2026-12-23", "20:50")
        read("demain dernier jour soldes", "dernier jour soldes", "2026-12-24")
        read("demain à la première heure", "à la première heure", "2026-12-24")
        read("aller à la poste demain à pied", "aller à la poste à pied", "2026-12-24")
        read("acheter 6 oeufs, 2 l de lait et 1 pain samedi", "acheter 6 oeufs, 2 l de lait et 1 pain", "2026-12-26")
        read("lundi, appeler Paul", "appeler Paul", "2026-12-28")
        read("rdv ven 14h", "rdv ven", "2026-12-23", "14:00")
        read("départ dans 15 jours", "départ", "2027-01-07")
        read("cadeau noel 25 décembre 17h", "cadeau noel", "2026-12-25", "17:00")
        read("cadeau noel 25 decembre 17 personnes", "cadeau noel 17 personnes", "2026-12-25")
        read("vol AF 1234 mardi 6h55", "vol AF 1234", "2026-12-29", "06:55")
        read("réveil 6h", "réveil", "2026-12-24", "06:00")
        read("réserver table samedi 20h30 pour 6", "réserver table pour 6", "2026-12-26", "20:30")
        read("dîner à 20h samedi chez Zoé", "dîner chez Zoé", "2026-12-26", "20:00")
        read("tous les vendredis à 18h30 yoga", "yoga", "2026-12-25", "18:30", repeat = weekly(FRIDAY))
        read("quinzaine tous les 15 jours", "quinzaine", "2026-12-23", repeat = daily(15))
        read("lundi matin 9h réunion", "réunion", "2026-12-28", "09:00")
        read("lundi 9h du matin réunion", "réunion", "2026-12-28", "09:00")
        read("minuit 31 décembre", "minuit", "2026-12-31")
        read("code 24-12-26", "code", "2026-12-24")
        read("kiné chaque semaine mardi 9h", "kiné", "2026-12-29", "09:00", repeat = weekly(TUESDAY))
        read("kiné toutes les 2 semaines", "kiné", "2026-12-23", repeat = weekly(WEDNESDAY, interval = 2))
        read("repas vendredi 12h30", "repas", "2026-12-25", "12:30")
        read("midi demain appeler", "midi appeler", "2026-12-24")
        read("rdv vendredi 10 h 30", "rdv", "2026-12-25", "10:30")
        read("rdv 10h30 4 rue Foch vendredi", "rdv 4 rue Foch", "2026-12-25", "10:30")
        read("rdv vendredi 10h30 4 rue Foch", "rdv 4 rue Foch", "2026-12-25", "10:30")
        read("rdv vendredi 10:30 4 rue Foch", "rdv 4 rue Foch", "2026-12-25", "10:30")
        read("garage samedi 10h 06 12 34 56 78", "garage 06 12 34 56 78", "2026-12-26", "10:00")
    }

    @Test
    fun titlesAsTypedOnAPhoneWithoutADate() = french.checkNone(
        "payer edf avant le 15 janvier", "devoirs de maths pour demain", "mardi gras crepes", "acheter 1/2 baguette",
        "match psg 3-2 om", "payer 18,50 à Marc", "appeler 06 12 24 18 30", "appeler 06.12.24.18.30",
        "livrer 12 rue du 8 mai", "visite place du 14 juillet", "rdv 5 rue du 11 novembre 1918",
        "rue du 4 septembre acheter pain", "preparer la réunion du 5 janvier", "medicaments tous les matins",
        "sport demain soir", "menu du jour", "congés du lundi au vendredi", "garde de 9h à 17h", "version 24.12",
        "2h de ménage", "parking 2h", "24h du mans", "linge toutes les 2h", "dimanche matin marché",
        "lundi de pentecôte", "mercredi des cendres", "appeler avant 18h", "mars attaque", "l'équipe de mardi",
        "en mai fais ce qu'il te plait", "rdv 12-24 rue de la paix", "tva 5.5", "ouvert 7j/7",
        "magasin fermé le lundi", "lire \"vendredi soir\"", "semaine prochaine lundi dentiste",
        "lundi de la semaine prochaine", "sauvegarde chaque 1er du mois", "un mardi sur deux poubelles",
        "tous les deux jours arroser", "appeler maman à midi", "rdv 8h30-9h30", "rdv entre 14 et 16h",
        "nuit du 31 décembre", "soirée du samedi", "rdv le lundi 28 à 14h", "four 180 degres 1h",
        "le 24 décembre au soir messe", "vendredi en 8 dentiste", "dans deux semaines vacances",
        "antibiotique 3 fois par jour", "antibiotique matin et soir", "loyer tous les 5 du mois",
        "rdv dentiste reporté du 24/12 au 5/01", "rdv vendredi en début de soirée 19h",
        "footing vendredi au petit matin 6h", "repas vendredi midi 12h30", "appel vendredi à midi 12h",
        "rdv vendredi dans la matinée 10h", "appel vendredi vers midi", "rdv vendredi soir avec paul 20h",
        "rdv le 5 à 14h", "rdv 5/1 14h", "payer 3 mois de loyer", "rdv dans 1h30", "cuire 1h30 à 180", "cuire 45 min",
        "ce weekend jardin", "jeudi 24 à 18h", "mercredi prochain 9h", "anniv Tom 12 mars 2015",
        "du 3 mars au 5 avril chantier", "avant demain 18h", "réserver pour vendredi 20h", "apéro samedi dès 18h",
        "rdv kiné chaque semaine le mardi", "tous les samedis matin marché", "un jour sur deux médicament",
        "sortir chien 2 fois/jour", "tous les 15 du mois", "taille 38/40", "score 6-4 7-5", "promo jusqu'au 31/12",
        "offre valable du 24/12/2026", "repas vendredi midi", "repas demain à midi",
    )
}
