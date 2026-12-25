package eu.cleartasks.app.core.shopping

/** Where a good is found in a shop, in the order a shopping list starts with. */
enum class Department {
    PRODUCE, BAKERY, MEAT_FISH, CHILLED, FROZEN, PANTRY, BREAKFAST_SWEETS, DRINKS, DRUGSTORE, HOUSEHOLD, BABY_PET, OTHER
}

/** Null for a name that no department has. */
fun departmentNamed(name: String?): Department? = Department.entries.firstOrNull { it.name == name }

/** The departments called [names], and after them the others in the usual order. */
fun departmentsOf(names: String): List<Department> =
    (names.split(",").mapNotNull(::departmentNamed) + Department.entries).distinct()
