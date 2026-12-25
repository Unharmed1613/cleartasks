package eu.cleartasks.app.core.shopping

class IndonesianGoodsTest : GoodsListTest(
    language = "id",
    quantified = mapOf(
        "6 apel" to "apel",
        "2 l susu" to "susu",
        "500 g tepung terigu" to "tepung terigu",
        "1,5 kg kentang" to "kentang",
        "3 kaleng sarden" to "sarden",
        "1 bungkus mi instan" to "mi instan",
        "2 botol kecap" to "kecap",
        "1 ikat bayam" to "bayam",
        "2 toples selai" to "selai",
        "12 butir telur" to "telur",
        "telur 12" to "telur",
        "mentega 250 g" to "mentega",
        "4 lembar keju" to "keju",
        "2 batang cokelat" to "cokelat",
        "3 gulung tisu toilet" to "tisu toilet",
        "1 karung beras" to "beras",
        "2 siung bawang putih" to "bawang putih",
        "1 lusin telur" to "telur",
        "3 x yogurt" to "yogurt",
        "5 buah jeruk" to "jeruk",
        "1 sisir pisang" to "pisang",
    ),
    unknown = listOf(
        "payung", "bunga", "perangko", "kaus kaki", "koran", "bohlam", "hadiah untuk nenek", "buku", "sekrup",
        "tali sepatu", "pengisi daya",
    ),
)
