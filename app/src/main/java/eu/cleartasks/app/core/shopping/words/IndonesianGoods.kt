package eu.cleartasks.app.core.shopping.words

import eu.cleartasks.app.core.shopping.Department
import eu.cleartasks.app.core.shopping.GoodsLanguage

internal val IndonesianGoods = GoodsLanguage(
    words = mapOf(
        Department.PRODUCE to listOf(
            "apel", "pir", "pisang", "jeruk", "jeruk mandarin", "lemon", "jeruk nipis", "anggur", "stroberi",
            "bluberi", "ceri", "persik", "prem", "mangga", "nanas", "melon", "semangka", "kiwi", "alpukat",
            "pepaya", "jambu biji|jambu", "rambutan", "durian", "salak", "manggis", "nangka", "buah naga",
            "kelengkeng", "belimbing", "markisa", "kelapa", "buah|buah-buahan", "sayur|sayuran|sayur-mayur",
            "kentang", "ubi|ubi jalar", "singkong", "tomat", "tomat ceri", "timun|mentimun", "wortel",
            "bawang bombai|bawang bombay", "bawang merah", "bawang putih", "daun bawang", "jahe", "kunyit",
            "lengkuas", "serai|sereh", "kencur", "paprika", "cabai|cabe|cabai merah", "cabai rawit|cabe rawit",
            "brokoli", "kembang kol", "kol|kubis", "sawi|sawi hijau", "sawi putih", "pakcoy|pakcoi", "selada",
            "bayam", "kangkung", "seledri", "zukini", "terong|terung", "labu|labu kuning", "labu siam", "jamur",
            "asparagus", "lobak", "bit", "buncis", "kacang panjang", "tauge|toge", "pare", "oyong",
            "jagung|jagung manis", "daun singkong", "daun salam", "daun jeruk", "kemangi",
            "ketumbar daun|daun ketumbar", "daun mint", "petai|pete", "jengkol", "bawang",
        ),
        Department.BAKERY to listOf(
            "roti", "roti tawar", "roti gandum", "roti manis", "roti bakar", "roti burger", "roti hot dog",
            "bagel", "baguette", "croissant|kroisan", "kue", "kue tart|kue ulang tahun", "bolu", "donat",
            "muffin", "brownies", "pastel", "martabak", "tortilla|kulit tortilla", "roti pita", "bakpao",
            "kue basah|jajanan pasar",
        ),
        Department.MEAT_FISH to listOf(
            "daging", "daging sapi|sapi", "daging giling|daging cincang", "steik|steak", "iga|iga sapi",
            "daging kambing|kambing", "daging babi|babi", "ayam|daging ayam", "dada ayam", "paha ayam",
            "sayap ayam", "ceker", "hati ayam|ati ampela", "bebek", "kalkun", "bakso", "sosis", "ham", "bacon",
            "dendeng", "ikan", "ikan salmon|salmon", "ikan tuna|tongkol", "ikan lele|lele", "ikan nila|nila",
            "ikan mas", "gurame|gurami", "bandeng", "ikan kembung", "ikan asin|teri", "udang", "cumi|cumi-cumi",
            "kerang", "kepiting",
        ),
        Department.CHILLED to listOf(
            "susu", "susu cair|susu uht", "susu oat", "susu kedelai", "susu almond", "mentega", "margarin",
            "keju", "keju parut", "keju oles|krim keju", "mozzarella", "parmesan", "yogurt|yoghurt",
            "krim kental", "whipping cream", "telur|telur ayam", "telur bebek", "telur puyuh", "tahu", "tempe",
            "puding", "kefir", "jeli|jelly",
        ),
        Department.FROZEN to listOf(
            "es krim", "es batu", "es lilin", "pizza|pizza beku", "kentang goreng beku|kentang beku",
            "nugget|nugget ayam", "sayuran beku", "kacang polong beku", "buah beku", "ikan beku",
            "dimsum|siomay beku", "frozen food|makanan beku",
        ),
        Department.PANTRY to listOf(
            "beras", "beras merah", "ketan|beras ketan", "pasta", "spageti", "makaroni", "mi|mie",
            "mi instan|mie instan|indomie", "bihun", "soun", "tepung|tepung terigu", "tepung beras",
            "tepung tapioka|tapioka", "tepung maizena|maizena", "gula|gula pasir",
            "gula merah|gula jawa|gula aren", "gula halus", "vanili", "garam", "merica|lada",
            "minyak|minyak goreng", "minyak zaitun", "minyak wijen", "cuka", "ragi", "baking powder", "soda kue",
            "saus tomat", "saus sambal|sambal", "kecap|kecap manis", "kecap asin", "saus tiram", "mustard",
            "mayones", "terasi", "santan", "sarden", "tuna kaleng", "kacang merah", "kacang hijau",
            "kacang polong", "jagung kaleng", "sup|sup instan", "kaldu|kaldu bubuk|penyedap|penyedap rasa",
            "bumbu|bumbu dapur|bumbu instan", "kayu manis", "ketumbar", "jintan", "kari|bubuk kari",
            "cengkih|cengkeh", "pala", "asam jawa", "tepung roti|tepung panir", "kemiri", "kacang mede|mete",
            "kismis", "kerupuk|krupuk", "abon", "agar-agar", "zaitun|buah zaitun", "acar", "kornet",
            "bawang goreng", "susu bubuk", "cabai bubuk|bubuk cabai|cabe bubuk",
        ),
        Department.BREAKFAST_SWEETS to listOf(
            "sereal", "granola|muesli", "oat|oatmeal|havermut", "madu", "selai|selai stroberi", "selai kacang",
            "selai cokelat|nutella", "meses|meises", "cokelat|coklat", "biskuit", "kue kering", "wafer",
            "permen", "permen karet", "keripik|kripik|keripik kentang", "popcorn", "krekers",
            "kacang|kacang tanah", "camilan|snack", "sirup mapel", "susu kental manis", "kurma",
        ),
        Department.DRINKS to listOf(
            "air|air putih|air minum", "air mineral|air galon", "air soda", "jus", "jus jeruk", "jus apel",
            "limun", "cola|kola", "minuman bersoda|soft drink", "teh", "teh hijau", "teh botol|es teh|teh kotak",
            "teh celup", "kopi", "kopi bubuk", "kopi instan|kopi sachet", "cokelat bubuk|kakao bubuk",
            "sirop|sirup", "air kelapa", "bir", "wine", "minuman energi", "minuman isotonik",
        ),
        Department.DRUGSTORE to listOf(
            "sampo|shampo", "kondisioner", "sabun|sabun mandi", "sabun cair", "sabun cuci tangan", "sabun muka",
            "pasta gigi|odol", "sikat gigi", "obat kumur", "benang gigi", "deodoran", "tabir surya|sunscreen",
            "krim wajah|pelembap", "losion|losion tubuh|handbody", "pisau cukur|alat cukur", "krim cukur",
            "kapas", "cotton bud", "tampon", "pembalut", "kondom", "plester", "parasetamol|obat sakit kepala",
            "minyak kayu putih", "minyak rambut|gel rambut", "lipstik|pelembap bibir", "bedak",
            "cat kuku|kuteks", "vitamin",
        ),
        Department.HOUSEHOLD to listOf(
            "tisu toilet", "tisu dapur", "tisu", "serbet|tisu makan", "sabun cuci piring",
            "deterjen|detergen|sabun cuci", "pelembut pakaian|pewangi pakaian", "pemutih",
            "pembersih lantai|karbol", "pembersih kaca", "pembersih toilet", "kantong sampah|plastik sampah",
            "kantong plastik|plastik kiloan", "aluminium foil", "plastik wrap|cling wrap",
            "kertas roti|kertas kue", "spons|spons cuci piring", "lap|kain lap", "baterai", "lilin",
            "korek api|korek", "saringan kopi", "sarung tangan karet", "sapu", "obat nyamuk",
            "gas elpiji|elpiji", "tusuk gigi", "kantong kresek|kresek",
        ),
        Department.BABY_PET to listOf(
            "popok|pampers", "tisu basah", "makanan bayi|bubur bayi", "susu formula|susu bayi", "dot|empeng",
            "minyak telon", "minyak bayi|baby oil", "bedak bayi", "makanan anjing", "makanan kucing",
            "pasir kucing", "camilan anjing", "camilan kucing", "pakan burung|makanan burung",
        ),
    ),
    units = setOf(
        "g", "gr", "gram", "kg", "kilo", "kilogram", "ons", "mg", "ml", "l", "lt", "liter", "bungkus", "bks",
        "pak", "paket", "kemasan", "kaleng", "botol", "btl", "toples", "kantong", "karung", "kotak", "dus",
        "kardus", "ikat", "lembar", "iris", "potong", "batang", "gulung", "rol", "buah", "bh", "biji", "butir",
        "ekor", "siung", "sisir", "tandan", "renteng", "sachet", "saset", "tube", "gelas", "cangkir", "sdm",
        "sdt", "sendok", "jumput", "lusin", "krat", "papan", "bonggol", "pcs", "porsi",
    ),
)
