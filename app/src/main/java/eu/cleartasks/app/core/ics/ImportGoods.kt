package eu.cleartasks.app.core.ics

import eu.cleartasks.app.core.Task
import eu.cleartasks.app.core.shopping.Department
import eu.cleartasks.app.core.shopping.Good
import eu.cleartasks.app.core.shopping.departmentOf
import eu.cleartasks.app.core.shopping.goodsKey
import java.time.Instant

/** The goods to store so that the app knows what the file does. A known good keeps its department and stays forgotten or not. */
internal fun changedGoods(read: List<Good>, stored: List<Good>, now: Instant): List<Good> {
    val known = stored.associateBy { it.key }
    return read.mapNotNull { good ->
        val old = known[good.key]
            ?: return@mapNotNull good.copy(enteredAt = good.enteredAt.orNow(now), boughtAt = good.boughtAt?.orNow(now))
        val newer = good.enteredAt.isAfter(old.enteredAt, now)
        val winner = if (newer) good else old
        winner.copy(
            department = old.department ?: good.department,
            forgotten = old.forgotten,
            boughtAt = if (good.boughtAt?.isAfter(old.boughtAt, now) == true) good.boughtAt else old.boughtAt,
        ).takeIf { it != old }
    }
}

/** A moment in the future counts for nothing, or it would be newer at every import. */
private fun Instant.isAfter(other: Instant?, now: Instant) =
    this <= now && (other == null || seconds() > other.seconds())

/** The entries of the shopping lists, where each good stands once. */
internal class Entries(stored: List<Pair<String, Task>>, private val language: String, private val chosen: Map<String, Department>) {
    /** Which entry stands for a good, by the uid of the list and the key of the good. */
    private val places = stored.associateTo(mutableMapOf()) { (listUid, task) -> (listUid to key(task.title)) to task.uid }

    private fun key(title: String) = goodsKey(title, language)

    /** False if that good stands on the list already, as another entry than [uid]. */
    fun claim(listUid: String, title: String, uid: String): Boolean {
        val place = listUid to key(title)
        if (places.getOrPut(place) { uid } != uid) return false
        places.entries.removeAll { it.value == uid && it.key != place }
        return true
    }

    /** [stored] is the entry as the app has it; a file that is not [complete] may know nothing of departments. */
    fun department(read: IcsTask, stored: Task?, complete: Boolean): Department = read.department
        ?: stored?.department?.takeIf { !complete && key(read.title) == key(stored.title) }
        ?: departmentOf(read.title, language, chosen)
}
