package eu.cleartasks.app.data

import eu.cleartasks.app.core.ListKind
import eu.cleartasks.app.core.Task
import eu.cleartasks.app.core.cleanTitle
import eu.cleartasks.app.core.shopping.Department
import eu.cleartasks.app.core.shopping.Good
import eu.cleartasks.app.core.shopping.departmentOf
import eu.cleartasks.app.core.shopping.goodsKey
import eu.cleartasks.app.core.shopping.splitQuantity
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.util.UUID

/** What entering has done, for taking it back with [TaskRepository.undoEntered]. */
class Entered internal constructor(
    internal val added: List<Task>,
    /** What was there already, as it was and as it is now, in the same order. */
    internal val before: List<Task> = emptyList(),
    internal val after: List<Task> = emptyList(),
    /** What has gone, because another entry has taken its place. */
    internal val removed: List<Task> = emptyList(),
    /** Null for a good that was not known. */
    internal val goodsBefore: Map<String, Good?> = emptyMap(),
    internal val goodsAfter: Map<String, Good> = emptyMap(),
) {
    val count: Int get() = added.size
}

/** [merged] holds the titles of what was on the list already, as they are now. */
class GoodsEntered internal constructor(val entered: Entered, val merged: List<String>)

/**
 * The shopping lists, where each good stands once at most. For [TaskRepository] only, which puts
 * every call into a transaction.
 */
internal class ShoppingStore(
    private val listDao: ListDao,
    private val taskDao: TaskDao,
    private val goodDao: GoodDao,
    private val language: () -> String,
) {
    suspend fun isShoppingList(id: Long): Boolean = listDao.kind(id) == ListKind.SHOPPING.name

    private suspend fun entries(listId: Long): List<Task> = taskDao.inList(listId).first().map { it.toTask() }

    private suspend fun goods(): Map<String, Good> = goodDao.all().first().map { it.toGood() }.associateBy { it.key }

    private fun key(title: String) = goodsKey(title, language())

    private fun name(title: String) = splitQuantity(title, language()).name

    /** An open one goes before a done one, should there be several. */
    private fun List<Task>.withKey(key: String): Task? =
        filter { key(it.title) == key }.minByOrNull { if (it.completedAt == null) 0 else 1 }

    /** The entry once [title] has been entered again: open, and with the new quantity. */
    private fun Task.joinedBy(title: String, now: Instant): Task {
        val takesOver = completedAt != null || splitQuantity(title, language()).quantity != null
        val joined = copy(title = if (takesOver) title else this.title, completedAt = null)
        return if (joined == this) this else joined.copy(modifiedAt = now)
    }

    /** Null if there is no such shopping list. */
    suspend fun add(listId: Long, lines: List<String>, now: Instant): GoodsEntered? {
        if (!isShoppingList(listId)) return null
        val there = entries(listId)
        val goodsBefore = goods()
        val chosen = goodsBefore.mapNotNull { (key, good) -> good.department?.let { key to it } }.toMap()
        val goodsAfter = linkedMapOf<String, Good>()
        val current = linkedMapOf<String, Task>()
        for (title in lines.map(::cleanTitle).filter { it.isNotEmpty() }) {
            val key = key(title)
            val entry = current[key] ?: there.withKey(key)
            val department = chosen[key]
            current[key] = when {
                entry == null -> Task(
                    uid = UUID.randomUUID().toString(),
                    listId = listId,
                    title = title,
                    department = departmentOf(title, language(), chosen),
                    createdAt = now,
                    modifiedAt = now,
                )
                entry.completedAt == null -> entry.joinedBy(title, now)
                else -> entry.joinedBy(title, now).copy(department = department ?: entry.department)
            }
            val known = goodsAfter[key] ?: goodsBefore[key]
            goodsAfter[key] = known?.copy(name = name(title), enteredAt = now, forgotten = false)
                ?: Good(key, name(title), department = null, enteredAt = now, boughtAt = null)
        }
        goodsAfter.values.forEach { goodDao.put(it.toEntity()) }

        val (old, new) = current.values.partition { it.id != 0L }
        val stored = there.associateBy { it.id }
        val changed = old.filter { it != stored[it.id] }
        changed.forEach { taskDao.update(it.toEntity()) }
        return GoodsEntered(
            entered = Entered(
                added = new.map { taskDao.get(taskDao.insert(it.toEntity()))!!.toTask() },
                before = changed.map { stored.getValue(it.id) },
                after = changed.map { asStored(it) },
                goodsBefore = goodsAfter.mapValues { (key) -> goodsBefore[key] },
                goodsAfter = goods().filterKeys { it in goodsAfter },
            ),
            merged = old.filter { stored.getValue(it.id).completedAt == null }.map { it.title },
        )
    }

    /** With the times in milliseconds. */
    private suspend fun asStored(task: Task): Task = taskDao.get(task.id)!!.toTask()

    /** A [department] is the user's choice for this good from now on; null leaves it as it is. */
    suspend fun save(id: Long, listId: Long, title: String, department: Department?, now: Instant): GoodsEntered? {
        val stored = taskDao.get(id)?.toTask() ?: return null
        val clean = cleanTitle(title)
        if (!isShoppingList(stored.listId) || clean.isEmpty()) return null
        val key = key(clean)
        val goods = goods()
        val known = goods[key]
        val sameGood = key == key(stored.title)
        val good = when {
            known == null -> Good(key, name(clean), department, enteredAt = now, boughtAt = null)
            sameGood -> known.copy(name = name(clean), department = department ?: known.department)
            else -> known.copy(
                name = name(clean), department = department ?: known.department, enteredAt = now, forgotten = false,
            )
        }
        goodDao.put(good.toEntity())
        val into = when {
            department != null -> department
            sameGood -> stored.department
            else -> departmentOf(clean, language(), listOfNotNull(good.department?.let { key to it }).toMap())
        }
        val moved = stored.copy(
            title = clean, listId = if (isShoppingList(listId)) listId else stored.listId, department = into,
        )
        return if (moved == stored) done(stored, stored, null, known, good)
            else put(moved.copy(modifiedAt = now), stored, department, now, known, good)
    }

    private suspend fun put(
        moved: Task, stored: Task, department: Department?, now: Instant, known: Good?, good: Good,
    ): GoodsEntered {
        val twin = entries(moved.listId).filter { it.id != moved.id }.withKey(good.key)
        if (twin == null) {
            taskDao.update(moved.toEntity())
            return done(stored, asStored(moved), null, known, good)
        }
        val joined = join(twin, moved, department, now)
        return done(twin, joined, stored, known, good)
    }

    /** Leaves [twin] in place of [gone], open if one of them was. */
    private suspend fun join(twin: Task, gone: Task, department: Department?, now: Instant): Task {
        val open = twin.completedAt == null || gone.completedAt == null
        val joined = twin.joinedBy(gone.title, now)
            .copy(completedAt = twin.completedAt.takeUnless { open }, department = department ?: twin.department)
        taskDao.delete(gone.id)
        taskDao.update(joined.toEntity())
        return asStored(joined)
    }

    private fun done(before: Task, after: Task, removed: Task?, known: Good?, good: Good) = GoodsEntered(
        entered = Entered(
            added = emptyList(),
            before = listOf(before),
            after = listOf(after),
            removed = listOfNotNull(removed),
            goodsBefore = mapOf(good.key to known),
            goodsAfter = mapOf(good.key to good.toEntity().toGood()),
        ),
        merged = if (removed == null) emptyList() else listOf(after.title),
    )

    /** Whether something was left to take back; what has been changed since stays. */
    suspend fun undo(entered: Entered): Boolean {
        var changed = false
        for (task in entered.added) if (untouched(task)) changed = taskDao.delete(task.id) > 0 || changed
        for ((before, after) in entered.before.zip(entered.after)) {
            if (before == after || !untouched(after)) continue
            taskDao.update(before.toEntity())
            changed = true
        }
        for (task in entered.removed) {
            if (!listDao.exists(task.listId) || taskDao.get(task.id) != null || hasTwin(task)) continue
            taskDao.insert(task.toEntity())
            changed = true
        }
        val goods = if (entered.goodsAfter.isEmpty()) emptyMap() else goods()
        for ((key, after) in entered.goodsAfter) {
            if (goods[key] != after) continue
            entered.goodsBefore[key]?.let { goodDao.put(it.toEntity()) } ?: goodDao.delete(key)
        }
        return changed
    }

    private suspend fun untouched(task: Task): Boolean {
        val stored = taskDao.get(task.id)?.toTask() ?: return false
        return stored.modifiedAt == task.modifiedAt && stored.completedAt == task.completedAt &&
            stored.title == task.title && stored.listId == task.listId
    }

    private suspend fun twinOf(entry: Task): Task? =
        entries(entry.listId).filter { it.id != entry.id }.withKey(key(entry.title))

    /** Whether the good of [entry] stands on its shopping list already. */
    suspend fun hasTwin(entry: Task): Boolean = isShoppingList(entry.listId) && twinOf(entry) != null

    /** Puts what is known of [entry], which is open again, into another of the same good. False if there is none. */
    suspend fun joinTwin(entry: Task, now: Instant): Boolean {
        if (!isShoppingList(entry.listId)) return false
        join(twinOf(entry) ?: return false, entry, department = null, now)
        return true
    }

    suspend fun bought(entry: Task, now: Instant) {
        if (!isShoppingList(entry.listId)) return
        val key = key(entry.title)
        val good = goods()[key] ?: Good(key, name(entry.title), department = null, enteredAt = now, boughtAt = null)
        goodDao.put(good.copy(boughtAt = now).toEntity())
    }
}
