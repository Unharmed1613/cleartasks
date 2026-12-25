package eu.cleartasks.app.core.shopping

class SlovenianGoodsTest : GoodsListTest(
    language = "sl",
    quantified = mapOf(
        "6 jabolk" to "jabolk",
        "2 l mleka" to "mleka",
        "500 g moke" to "moke",
        "1,5 kg krompirja" to "krompirja",
        "3 pločevinke tune" to "tune",
        "1 paket riža" to "riža",
        "2 steklenici vina" to "vina",
        "1 šopek peteršilja" to "peteršilja",
        "2 kozarca marmelade" to "marmelade",
        "10 kosov jajc" to "jajc",
        "jajca 12" to "jajca",
        "maslo 250 g" to "maslo",
        "4 rezine šunke" to "šunke",
        "2 tablici čokolade" to "čokolade",
        "3 role toaletnega papirja" to "toaletnega papirja",
        "1 zaboj piva" to "piva",
        "1 vrečka kvasa" to "kvasa",
        "3 x jogurt" to "jogurt",
        "20 dag sira" to "sira",
        "1 zavitek kruha" to "kruha",
        "2 stroka česna" to "česna",
    ),
    unknown = listOf(
        "dežnik", "rože", "znamke", "nogavice", "časopis", "žarnica", "darilo za babico", "knjiga", "vijaki",
        "vezalke", "polnilnik",
    ),
)
