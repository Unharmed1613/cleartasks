package eu.cleartasks.app.core.shopping

class EnglishGoodsTest : GoodsListTest(
    language = "en",
    quantified = mapOf(
        "6 apples" to "apples",
        "2 l milk" to "milk",
        "500g mince" to "mince",
        "1.5 kg potatoes" to "potatoes",
        "3 cans of tomatoes" to "tomatoes",
        "1 pack of rice" to "rice",
        "2 pkts yeast" to "yeast",
        "1 pint cream" to "cream",
        "4 pieces of cake" to "cake",
        "1 bunch of parsley" to "parsley",
        "2 bottles of wine" to "wine",
        "1 crate of beer" to "beer",
        "3 bags of crisps" to "crisps",
        "1 jar honey" to "honey",
        "2 bars of chocolate" to "chocolate",
        "1 gallon milk" to "milk",
        "2 lbs beef" to "beef",
        "8 oz cheese" to "cheese",
        "eggs 12" to "eggs",
        "butter 250 g" to "butter",
        "2 rolls foil" to "foil",
        "1 dozen eggs" to "eggs",
        "5 slices ham" to "ham",
    ),
    unknown = listOf(
        "umbrella", "flowers", "screws", "stamps", "socks", "newspaper", "light bulb",
        "gift for grandma", "charging cable", "book", "shoelaces",
    ),
)
