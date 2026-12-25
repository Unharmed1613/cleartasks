package eu.cleartasks.app.core.shopping

class SpanishGoodsTest : GoodsListTest(
    language = "es",
    quantified = mapOf(
        "6 manzanas" to "manzanas",
        "2 l de leche" to "leche",
        "500 g de harina" to "harina",
        "1,5 kg de patatas" to "patatas",
        "3 latas de atún" to "atún",
        "1 paquete de arroz" to "arroz",
        "2 botellas de vino" to "vino",
        "1 manojo de perejil" to "perejil",
        "2 bolsas de papas" to "papas",
        "1 docena de huevos" to "huevos",
        "huevos 12" to "huevos",
        "mantequilla 250 g" to "mantequilla",
        "1 tarro de miel" to "miel",
        "4 lonchas de jamón" to "jamón",
        "2 tabletas de chocolate" to "chocolate",
        "3 rollos de papel higiénico" to "papel higiénico",
        "1 barra de pan" to "pan",
        "2 cartones de leche" to "leche",
        "1 caja de cerveza" to "cerveza",
        "3 x yogures" to "yogures",
        "1 libra de carne" to "carne",
        "½ kg de queso" to "queso",
    ),
    unknown = listOf(
        "paraguas", "flores", "sellos", "calcetines", "periódico", "bombilla", "regalo para la abuela", "libro",
        "tornillos", "cordones", "cargador",
    ),
)
