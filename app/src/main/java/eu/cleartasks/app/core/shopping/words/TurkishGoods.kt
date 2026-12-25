package eu.cleartasks.app.core.shopping.words

import eu.cleartasks.app.core.shopping.Department
import eu.cleartasks.app.core.shopping.GoodsLanguage

internal val TurkishGoods = GoodsLanguage(
    words = mapOf(
        Department.PRODUCE to listOf(
            "elma|elmalar", "armut", "muz", "portakal", "mandalina", "limon", "misket limonu", "üzüm", "çilek",
            "ahududu", "yaban mersini", "böğürtlen", "kiraz", "vişne", "şeftali", "nektarin", "erik", "kayısı",
            "mango", "ananas", "kavun", "karpuz", "kivi", "avokado", "greyfurt", "incir", "nar", "ayva",
            "trabzon hurması", "meyve|meyveler", "sebze|sebzeler", "patates", "tatlı patates", "domates",
            "çeri domates|kiraz domates", "salatalık|hıyar", "havuç", "soğan|kuru soğan",
            "taze soğan|yeşil soğan", "kırmızı soğan", "sarımsak", "zencefil",
            "biber|dolmalık biber|çarliston biber", "sivri biber", "kapya biber|kırmızı biber", "acı biber",
            "brokoli", "karnabahar", "lahana", "kırmızı lahana", "brüksel lahanası",
            "marul|göbek marul|kıvırcık", "salata", "roka", "tere", "ıspanak", "semizotu", "pazı", "pırasa",
            "kereviz", "kabak", "patlıcan", "balkabağı|bal kabağı", "mantar", "kuşkonmaz", "turp", "pancar",
            "taze fasulye|yeşil fasulye", "bamya", "enginar", "taze bezelye", "bakla", "maydanoz", "fesleğen",
            "kişniş", "nane", "dereotu",
        ),
        Department.BAKERY to listOf(
            "ekmek|ekmekler", "tam buğday ekmeği|kepek ekmeği", "tost ekmeği", "bazlama", "lavaş", "pide",
            "simit", "poğaça|poğaçalar", "açma", "börek", "baget", "kruvasan", "pasta", "kek|muffin", "çörek",
            "donut", "hamburger ekmeği", "sandviç ekmeği", "galeta", "yufka", "taze kurabiye",
        ),
        Department.MEAT_FISH to listOf(
            "et", "dana eti|sığır eti", "biftek|bonfile|antrikot", "kıyma", "kuşbaşı", "kuzu eti|kuzu",
            "pirzola", "köfte", "tavuk", "tavuk göğsü", "tavuk but|tavuk budu", "tavuk kanat|tavuk kanadı",
            "hindi", "ördek", "sucuk", "pastırma", "sosis", "salam", "jambon", "kavurma", "ciğer", "balık",
            "somon", "füme somon", "levrek", "çipura", "hamsi", "alabalık", "palamut", "karides", "midye",
            "kalamar",
        ),
        Department.CHILLED to listOf(
            "süt", "yulaf sütü", "soya sütü", "badem sütü", "laktozsuz süt", "tereyağı|tereyağ", "margarin",
            "peynir|beyaz peynir", "kaşar|kaşar peyniri", "tulum peyniri", "krem peynir|labne",
            "lor|lor peyniri", "rendelenmiş peynir", "mozzarella", "parmesan", "hellim", "yoğurt",
            "süzme yoğurt", "ayran", "kefir", "kaymak", "krema", "ekşi krema", "yumurta|yumurtalar", "tofu",
            "humus", "puding", "sütlaç", "taze makarna", "taze mantı", "ezine peyniri|dil peyniri|örgü peyniri",
        ),
        Department.FROZEN to listOf(
            "dondurma", "buz", "pizza|dondurulmuş pizza", "balık kroket|balık parmak",
            "dondurulmuş patates|parmak patates|patates kızartması", "dondurulmuş sebze", "dondurulmuş bezelye",
            "dondurulmuş meyve", "dondurulmuş ıspanak", "milföy|milföy hamuru", "dondurulmuş mantı|mantı",
            "nugget",
        ),
        Department.PANTRY to listOf(
            "pirinç", "bulgur", "makarna", "spagetti", "erişte|şehriye", "un", "irmik", "şeker|toz şeker",
            "küp şeker", "esmer şeker", "pudra şekeri", "vanilya|şekerli vanilin", "tuz", "karabiber",
            "yağ|sıvı yağ|ayçiçek yağı", "zeytinyağı", "sirke", "maya", "kabartma tozu", "karbonat",
            "nişasta|mısır nişastası", "salça|domates salçası|biber salçası", "domates sosu", "konserve domates",
            "ketçap", "hardal", "mayonez", "soya sosu", "nar ekşisi", "sos", "ton balığı",
            "kuru fasulye|fasulye", "barbunya", "nohut", "mercimek|kırmızı mercimek|yeşil mercimek", "bezelye",
            "mısır", "hindistan cevizi sütü", "çorba|hazır çorba", "et suyu|bulyon|tavuk suyu",
            "zeytin|siyah zeytin|yeşil zeytin", "turşu", "kapari", "baharat", "tarçın", "pul biber", "toz biber",
            "kimyon", "köri", "kekik", "sumak", "defne yaprağı", "kuskus", "galeta unu", "badem", "ceviz",
            "fındık", "kuru üzüm", "tahin", "zeytin ezmesi", "ayçiçeği yağı", "kuru nane", "limon suyu",
        ),
        Department.BREAKFAST_SWEETS to listOf(
            "mısır gevreği|kahvaltılık gevrek", "müsli|granola", "yulaf|yulaf ezmesi", "bal", "reçel", "pekmez",
            "fındık ezmesi|çikolatalı krema|nutella", "fıstık ezmesi", "çikolata", "bitter çikolata", "bisküvi",
            "kurabiye", "gofret", "şekerleme|bonbon", "lokum", "helva", "sakız", "cips", "patlamış mısır",
            "kraker", "kuruyemiş|çerez", "yer fıstığı|fıstık", "çekirdek|ay çekirdeği", "tahıl barı",
            "kuru kayısı",
        ),
        Department.DRINKS to listOf(
            "su", "maden suyu|soda", "meyve suyu", "portakal suyu", "elma suyu", "limonata", "kola", "gazoz",
            "şalgam|şalgam suyu", "soğuk çay|buzlu çay", "çay", "yeşil çay", "bitki çayı|ıhlamur", "kahve",
            "türk kahvesi", "filtre kahve|çekirdek kahve", "kakao", "salep", "bira", "şarap", "kırmızı şarap",
            "beyaz şarap", "şampanya", "rakı", "votka", "viski", "enerji içeceği",
        ),
        Department.DRUGSTORE to listOf(
            "şampuan", "saç kremi", "duş jeli", "sabun|sıvı sabun", "diş macunu", "diş fırçası",
            "ağız gargarası|gargara", "diş ipi", "deodorant", "güneş kremi", "yüz kremi|nemlendirici",
            "el kremi", "vücut losyonu", "tıraş bıçağı|jilet", "tıraş köpüğü", "pamuk|makyaj pamuğu",
            "kulak çubuğu|kulak çöpü", "tampon", "ped|hijyenik ped", "prezervatif", "yara bandı",
            "ağrı kesici|parasetamol", "saç spreyi|saç jölesi", "dudak kremi", "makyaj malzemesi|rimel", "oje",
            "kolonya", "vitamin|vitaminler",
        ),
        Department.HOUSEHOLD to listOf(
            "tuvalet kağıdı", "kağıt havlu", "kağıt mendil|mendil", "peçete", "bulaşık deterjanı",
            "bulaşık makinesi tableti|bulaşık tableti", "bulaşık makinesi tuzu", "parlatıcı",
            "çamaşır deterjanı|deterjan", "yumuşatıcı", "çamaşır suyu", "yüzey temizleyici|temizlik malzemesi",
            "cam temizleyici|cam sil", "tuvalet temizleyici", "kireç çözücü", "çöp poşeti|çöp torbası",
            "buzdolabı poşeti", "alüminyum folyo|folyo", "streç film", "pişirme kağıdı|yağlı kağıt",
            "sünger|bulaşık süngeri", "temizlik bezi", "pil|piller", "mum", "kibrit|çakmak", "kahve filtresi",
            "lastik eldiven|bulaşık eldiveni",
        ),
        Department.BABY_PET to listOf(
            "bebek bezi", "ıslak mendil", "bebek maması|mama", "devam sütü|bebek sütü", "emzik", "bebek yağı",
            "bebek pudrası", "köpek maması", "kedi maması", "kedi kumu", "köpek ödülü", "kedi ödülü", "kuş yemi",
            "çocuk bezi",
        ),
    ),
    units = setOf(
        "g", "gr", "gram", "kg", "kilo", "kilogram", "mg", "ml", "cl", "l", "lt", "litre", "paket", "pk", "kutu",
        "teneke", "şişe", "kavanoz", "poşet", "torba", "çuval", "demet", "bağ", "dilim", "tablet", "rulo",
        "kasa", "koli", "adet", "ad", "tane", "parça", "baş", "diş", "tüp", "bardak", "fincan", "kaşık", "tutam",
        "file", "düzine", "somun", "salkım", "kase", "damacana", "bidon",
    ),
)
