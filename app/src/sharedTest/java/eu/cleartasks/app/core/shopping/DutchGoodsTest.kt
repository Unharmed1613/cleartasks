package eu.cleartasks.app.core.shopping

class DutchGoodsTest : GoodsListTest(
    language = "nl",
    quantified = mapOf(
        "6 appels" to "appels",
        "2 l melk" to "melk",
        "500 g gehakt" to "gehakt",
        "1,5 kg aardappelen" to "aardappelen",
        "3 blikken tomaten" to "tomaten",
        "1 pak rijst" to "rijst",
        "2 flessen wijn" to "wijn",
        "1 bosje peterselie" to "peterselie",
        "2 potten jam" to "jam",
        "1 krat bier" to "bier",
        "eieren 12" to "eieren",
        "boter 250 g" to "boter",
        "4 plakjes ham" to "ham",
        "2 zakken chips" to "chips",
        "3 rollen keukenpapier" to "keukenpapier",
        "1 dozijn eieren" to "eieren",
        "2 repen chocolade" to "chocolade",
        "1 zakje gist" to "gist",
        "2 ons kaas" to "kaas",
        "3 x yoghurt" to "yoghurt",
        "1 pond gehakt" to "gehakt",
        "2 stuks komkommer" to "komkommer",
    ),
    unknown = listOf(
        "paraplu", "bloemen", "postzegels", "sokken", "krant", "gloeilamp", "cadeau voor oma", "boek",
        "schroeven", "veters", "oplader",
    ),
)
