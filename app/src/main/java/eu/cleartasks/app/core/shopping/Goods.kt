package eu.cleartasks.app.core.shopping

import java.time.Instant

/**
 * Something that has been on a shopping list. [key] tells whether two texts mean the same good, and
 * [name] is how the user has written it, without a quantity. [department] is only set where the user
 * has chosen one. A [forgotten] good is not suggested.
 */
data class Good(
    val key: String,
    val name: String,
    val department: Department?,
    val enteredAt: Instant,
    val boughtAt: Instant?,
    val forgotten: Boolean = false,
)
