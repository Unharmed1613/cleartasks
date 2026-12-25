package eu.cleartasks.app.core.shopping

class PortugueseGoodsTest : GoodsListTest(
    language = "pt",
    quantified = mapOf(
        "6 maçãs" to "maçãs",
        "2 l de leite" to "leite",
        "500 g de farinha" to "farinha",
        "1,5 kg de batatas" to "batatas",
        "3 latas de atum" to "atum",
        "1 pacote de arroz" to "arroz",
        "2 garrafas de vinho" to "vinho",
        "1 maço de salsa" to "salsa",
        "1 dúzia de ovos" to "ovos",
        "ovos 12" to "ovos",
        "manteiga 250 g" to "manteiga",
        "2 potes de mel" to "mel",
        "4 fatias de presunto" to "presunto",
        "3 rolos de papel higiênico" to "papel higiênico",
        "1 caixa de cerveja" to "cerveja",
        "2 barras de chocolate" to "chocolate",
        "2 frascos de champô" to "champô",
        "1 saco de carvão" to "carvão",
        "2 x iogurtes" to "iogurtes",
        "1 dente de alho" to "alho",
        "3 embalagens de massa" to "massa",
    ),
    unknown = listOf(
        "guarda-chuva", "flores", "selos", "meias", "jornal", "lâmpada", "presente para a avó", "livro",
        "parafusos", "cadarços", "carregador",
    ),
)
