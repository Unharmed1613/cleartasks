package eu.cleartasks.app.core.shopping

class ItalianGoodsTest : GoodsListTest(
    language = "it",
    quantified = mapOf(
        "6 mele" to "mele",
        "2 l di latte" to "latte",
        "500 g di farina" to "farina",
        "1,5 kg di patate" to "patate",
        "3 scatolette di tonno" to "tonno",
        "1 pacco di riso" to "riso",
        "2 bottiglie d'acqua" to "acqua",
        "1 mazzo di prezzemolo" to "prezzemolo",
        "2 vasetti di marmellata" to "marmellata",
        "1 dozzina di uova" to "uova",
        "uova 12" to "uova",
        "burro 250 g" to "burro",
        "3 fette di prosciutto" to "prosciutto",
        "2 etti di salame" to "salame",
        "4 rotoli di carta igienica" to "carta igienica",
        "1 cassa di birra" to "birra",
        "2 tavolette di cioccolato" to "cioccolato",
        "1 busta di lievito" to "lievito",
        "3 lattine di cola" to "cola",
        "2 x yogurt" to "yogurt",
        "1 spicchio d’aglio" to "aglio",
    ),
    unknown = listOf(
        "ombrello", "fiori", "francobolli", "calzini", "giornale", "lampadina", "regalo per la nonna", "libro",
        "viti", "lacci", "caricabatterie",
    ),
)
