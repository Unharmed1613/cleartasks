package eu.cleartasks.app.core.shopping

class PolishGoodsTest : GoodsListTest(
    language = "pl",
    quantified = mapOf(
        "6 jabłek" to "jabłek",
        "2 l mleka" to "mleka",
        "500 g mąki" to "mąki",
        "1,5 kg ziemniaków" to "ziemniaków",
        "3 puszki kukurydzy" to "kukurydzy",
        "1 opakowanie ryżu" to "ryżu",
        "2 butelki wina" to "wina",
        "1 pęczek pietruszki" to "pietruszki",
        "2 słoiki dżemu" to "dżemu",
        "10 szt. jajek" to "jajek",
        "jajka 12" to "jajka",
        "masło 250 g" to "masło",
        "4 plasterki szynki" to "szynki",
        "2 tabliczki czekolady" to "czekolady",
        "3 rolki papieru toaletowego" to "papieru toaletowego",
        "1 zgrzewka wody" to "wody",
        "2 kostki masła" to "masła",
        "1 torebka drożdży" to "drożdży",
        "3 x jogurt" to "jogurt",
        "20 dag sera" to "sera",
        "2 paczki makaronu" to "makaronu",
    ),
    unknown = listOf(
        "parasol", "kwiaty", "znaczki", "skarpetki", "gazeta", "żarówka", "prezent dla babci", "książka",
        "śruby", "sznurówki", "ładowarka",
    ),
)
