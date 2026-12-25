package eu.cleartasks.app.core.shopping

class FrenchGoodsTest : GoodsListTest(
    language = "fr",
    quantified = mapOf(
        "6 pommes" to "pommes",
        "2 l de lait" to "lait",
        "500 g de farine" to "farine",
        "1,5 kg de pommes de terre" to "pommes de terre",
        "3 boîtes de thon" to "thon",
        "1 paquet de riz" to "riz",
        "1 bouteille d'eau" to "eau",
        "2 bouteilles d’huile" to "huile",
        "1 botte de persil" to "persil",
        "2 pots de confiture" to "confiture",
        "1 barquette de fraises" to "fraises",
        "4 tranches de jambon" to "jambon",
        "1 sachet de levure" to "levure",
        "2 tablettes de chocolat" to "chocolat",
        "1 douzaine d'œufs" to "œufs",
        "œufs 12" to "œufs",
        "beurre 250 g" to "beurre",
        "2x yaourts" to "yaourts",
        "3 rouleaux d'essuie-tout" to "essuie-tout",
        "1 pack de bière" to "bière",
        "2 briques de lait" to "lait",
        "2 cuillères à soupe de sucre" to "sucre",
    ),
    unknown = listOf(
        "parapluie", "fleurs", "timbres", "chaussettes", "journal", "ampoule", "cadeau pour mamie", "livre",
        "vis", "lacets", "chargeur",
    ),
)
