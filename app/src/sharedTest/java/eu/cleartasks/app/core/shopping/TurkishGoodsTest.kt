package eu.cleartasks.app.core.shopping

class TurkishGoodsTest : GoodsListTest(
    language = "tr",
    quantified = mapOf(
        "6 elma" to "elma",
        "2 l süt" to "süt",
        "500 g un" to "un",
        "1,5 kg patates" to "patates",
        "3 kutu ton balığı" to "ton balığı",
        "1 paket pirinç" to "pirinç",
        "2 şişe su" to "su",
        "1 demet maydanoz" to "maydanoz",
        "2 kavanoz reçel" to "reçel",
        "12 adet yumurta" to "yumurta",
        "yumurta 12" to "yumurta",
        "tereyağı 250 g" to "tereyağı",
        "4 dilim jambon" to "jambon",
        "2 tablet çikolata" to "çikolata",
        "3 rulo kağıt havlu" to "kağıt havlu",
        "1 kasa bira" to "bira",
        "2 somun ekmek" to "ekmek",
        "1 düzine yumurta" to "yumurta",
        "3 x yoğurt" to "yoğurt",
        "2 diş sarımsak" to "sarımsak",
        "1 litre ayran" to "ayran",
    ),
    unknown = listOf(
        "şemsiye", "çiçek", "pul", "çorap", "gazete", "ampul", "anneanneye hediye", "kitap", "vida",
        "ayakkabı bağcığı", "şarj aleti",
    ),
)
