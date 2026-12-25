package eu.cleartasks.app.core.shopping

class GermanGoodsTest : GoodsListTest(
    language = "de",
    quantified = mapOf(
        "6 Äpfel" to "Äpfel",
        "2 l Milch" to "Milch",
        "500g Hackfleisch" to "Hackfleisch",
        "1,5 kg Kartoffeln" to "Kartoffeln",
        "3 Dosen Tomaten" to "Tomaten",
        "1 Packung Reis" to "Reis",
        "2 Pck. Hefe" to "Hefe",
        "1 Becher Sahne" to "Sahne",
        "4 Stück Kuchen" to "Kuchen",
        "1 Bund Petersilie" to "Petersilie",
        "2 Flaschen Wein" to "Wein",
        "1 Kasten Bier" to "Bier",
        "3 Tüten Chips" to "Chips",
        "1 Glas Honig" to "Honig",
        "2 Tafeln Schokolade" to "Schokolade",
        "1 Netz Orangen" to "Orangen",
        "250 ml Sahne" to "Sahne",
        "Eier 10 Stück" to "Eier",
        "Butter 250 g" to "Butter",
        "2 Rollen Küchenpapier" to "Küchenpapier",
        "5 Scheiben Käse" to "Käse",
        "1 EL Öl" to "Öl",
    ),
    unknown = listOf(
        "Geburtstagskerzen", "Blumen", "Schrauben", "Briefmarken", "Socken", "Zeitung", "Glühbirne",
        "Geschenk für Oma", "Ladekabel", "Buch", "Schnürsenkel",
    ),
)
