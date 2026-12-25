package eu.cleartasks.app.ui

import eu.cleartasks.app.R
import eu.cleartasks.app.core.shopping.Department

internal val Department.title: Int
    get() = when (this) {
        Department.PRODUCE -> R.string.department_produce
        Department.BAKERY -> R.string.department_bakery
        Department.MEAT_FISH -> R.string.department_meat_fish
        Department.CHILLED -> R.string.department_chilled
        Department.FROZEN -> R.string.department_frozen
        Department.PANTRY -> R.string.department_pantry
        Department.BREAKFAST_SWEETS -> R.string.department_breakfast_sweets
        Department.DRINKS -> R.string.department_drinks
        Department.DRUGSTORE -> R.string.department_drugstore
        Department.HOUSEHOLD -> R.string.department_household
        Department.BABY_PET -> R.string.department_baby_pet
        Department.OTHER -> R.string.department_other
    }
