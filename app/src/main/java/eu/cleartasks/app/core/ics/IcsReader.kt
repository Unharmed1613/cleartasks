package eu.cleartasks.app.core.ics

import eu.cleartasks.app.core.Due
import eu.cleartasks.app.core.Frequency
import eu.cleartasks.app.core.ListColor
import eu.cleartasks.app.core.ListKind
import eu.cleartasks.app.core.MAX_TAGS
import eu.cleartasks.app.core.Recurrence
import eu.cleartasks.app.core.SortOrder
import eu.cleartasks.app.core.cleanNote
import eu.cleartasks.app.core.cleanTag
import eu.cleartasks.app.core.cleanTitle
import eu.cleartasks.app.core.limitNote
import eu.cleartasks.app.core.shopping.Department
import eu.cleartasks.app.core.shopping.Good
import eu.cleartasks.app.core.shopping.departmentNamed
import eu.cleartasks.app.core.shopping.departmentsOf
import eu.cleartasks.app.core.shopping.folded
import eu.cleartasks.app.core.tagKey
import java.time.DateTimeException
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeParseException
import java.time.temporal.ChronoUnit
import java.util.Locale
import java.util.UUID

/** What a file holds that cleartasks cannot take over as it is; each kind is one line in the preview. */
enum class Loss {
    RECURRENCE, UNTITLED, UNREADABLE, EXCEPTION, SUBTASK, SUBTASK_DETAILS, GOODS_DETAILS, TAGS, ALARM_TIME, NOTE_CUT,
    TIME_ZONE, EVENT
}

data class IcsList(
    val uid: String,
    val name: String,
    val color: ListColor?,
    val sortOrder: SortOrder,
    val kind: ListKind = ListKind.TASKS,
    val departments: List<Department> = Department.entries,
)

/**
 * [listUid], [department] and the places are only set in files of cleartasks. A null moment was not
 * in the file. [parentUid] is what the file calls the task this one belongs to.
 */
data class IcsTask(
    val uid: String,
    val listUid: String?,
    val title: String,
    val note: String,
    val due: Due?,
    val recurrence: Recurrence?,
    val remind: Boolean,
    val important: Boolean,
    val completedAt: Instant?,
    val createdAt: Instant?,
    val modifiedAt: Instant?,
    val position: Long? = null,
    val parentUid: String? = null,
    val subPosition: Int? = null,
    val tags: List<String> = emptyList(),
    val department: Department? = null,
)

/** With [complete], what is missing about a task is not there; else the file may just not know of it. */
data class IcsFile(
    val calendarName: String?,
    val lists: List<IcsList>,
    val tasks: List<IcsTask>,
    val losses: Map<Loss, Int>,
    val complete: Boolean = false,
    val goods: List<Good> = emptyList(),
)

sealed interface IcsResult {
    data class Ok(val file: IcsFile) : IcsResult
    data object NotACalendar : IcsResult

    /** It breaks off. */
    data object Incomplete : IcsResult
    data object NoTasks : IcsResult
}

/** Reads what cleartasks or another app has written. [zone] is that of the phone. */
fun readIcs(text: String, zone: ZoneId, now: Instant): IcsResult {
    val lines = unfoldLines(text.removePrefix("\uFEFF"))
    if (lines.firstOrNull()?.trim()?.equals("BEGIN:VCALENDAR", ignoreCase = true) != true) return IcsResult.NotACalendar
    val calendars = components(lines)?.filter { it.name == "VCALENDAR" } ?: return IcsResult.Incomplete

    val inside = calendars.flatMap { it.children }
    val todos = inside.filter { it.name == "VTODO" }
    val lists = calendars.flatMap { it.all(LIST_DEFINITION) }.mapNotNull(::readList).distinctBy { it.uid }
    if (todos.isEmpty() && lists.isEmpty()) return IcsResult.NoTasks

    val read = todos.map { TodoReader(it, zone, now).read() }
    // The first of equals, and any with a time before one without.
    val tasks = read.filter { it.task != null }.groupBy { it.task!!.uid }
        .map { (_, versions) -> versions.maxWith(compareBy(nullsFirst()) { it.task!!.modifiedAt }) }
    val losses = (tasks + read.filter { it.task == null }).flatMap { it.losses } +
        inside.filter { it.name == "VEVENT" }.map { Loss.EVENT }
    return IcsResult.Ok(
        IcsFile(
            calendarName = calendars.firstNotNullOfOrNull { calendar ->
                calendar.first("X-WR-CALNAME")?.let { cleanTitle(unescapeText(it.value)) }?.ifEmpty { null }
            },
            lists = lists,
            tasks = tasks.map { it.task!! },
            losses = losses.groupingBy { it }.eachCount(),
            complete = calendars.any { (it.first(FORMAT)?.value?.trim()?.toIntOrNull() ?: 0) >= COMPLETE_FORMAT },
            goods = calendars.flatMap { it.all(GOOD) }.mapNotNull(::readGood).distinctBy { it.key },
        ),
    )
}

/** What stands between a BEGIN and its END. */
private class Component(val name: String) {
    val lines = mutableListOf<String>()
    val properties = mutableListOf<IcsProperty>()
    val children = mutableListOf<Component>()

    fun first(name: String) = properties.firstOrNull { it.name == name }
    fun all(name: String) = properties.filter { it.name == name }
}

/** The outermost components; null when one of them is not closed. */
private fun components(lines: List<String>): List<Component>? {
    val top = Component("")
    val open = ArrayDeque(listOf(top))
    for (line in lines) {
        val property = parseProperty(line)
        val name = property?.value?.trim()?.uppercase(Locale.ROOT)
        when (property?.name) {
            "BEGIN" -> {
                val child = Component(name!!)
                open.last().children += child
                open.addLast(child)
            }
            "END" -> if (open.size == 1 || open.removeLast().name != name) return null
            else -> {
                // Without a uid, all of a task's lines make one, those of its alarms included.
                open.forEach { if (it.name == "VTODO") it.lines += line }
                if (property != null) open.last().properties += property
            }
        }
    }
    return top.children.takeIf { open.size == 1 }
}

private fun readList(property: IcsProperty): IcsList? {
    val uid = property.params[LIST_UID]?.ifBlank { null } ?: return null
    val name = cleanTitle(unescapeText(property.value)).ifEmpty { return null }
    return IcsList(
        uid = uid,
        name = name,
        color = ListColor.entries.firstOrNull { it.name == property.params[LIST_COLOR] },
        sortOrder = SortOrder.entries.firstOrNull { it.name == property.params[LIST_SORT] } ?: SortOrder.DUE,
        kind = ListKind.entries.firstOrNull { it.name == property.params[LIST_KIND] } ?: ListKind.TASKS,
        departments = departmentsOf(property.params[LIST_DEPARTMENTS].orEmpty()),
    )
}

private fun readGood(property: IcsProperty): Good? {
    fun moment(name: String) = try {
        property.params[name]?.let { LocalDateTime.parse(it.removeSuffix("Z"), DATE_TIME).toInstant(ZoneOffset.UTC) }
    } catch (_: DateTimeException) {
        null
    }
    val name = cleanTitle(unescapeText(property.value)).ifEmpty { return null }
    return Good(
        key = folded(name),
        name = name,
        department = departmentNamed(property.params[GOOD_DEPARTMENT]),
        enteredAt = moment(GOOD_ENTERED) ?: return null,
        boughtAt = moment(GOOD_BOUGHT),
        forgotten = property.params[GOOD_FORGOTTEN] == "TRUE",
    )
}

/** The texts of a value that holds several, with commas between them. */
private fun splitList(value: String): List<String> {
    val parts = mutableListOf(StringBuilder())
    var index = 0
    while (index < value.length) {
        val char = value[index++]
        if (char == ',') {
            parts += StringBuilder()
        } else {
            parts.last().append(char)
            if (char == '\\' && index < value.length) parts.last().append(value[index++])
        }
    }
    return parts.map { unescapeText(it.toString()) }
}

/** [task] is null for one that is left out. */
private class ReadTask(val task: IcsTask?, val losses: Set<Loss>)

/** A date, with a time unless it stands alone, in the time of the phone. */
private class IcsDue(val local: LocalDateTime, val hasTime: Boolean)

private class TodoReader(private val todo: Component, private val zone: ZoneId, private val now: Instant) {
    /** Each kind counts once for a task. */
    private val losses = mutableSetOf<Loss>()

    fun read(): ReadTask {
        if (todo.first("RECURRENCE-ID") != null) return ReadTask(null, setOf(Loss.EXCEPTION))
        val dueProperty = todo.first("DUE")
        val end = dueProperty?.let { moment(it) ?: return ReadTask(null, setOf(Loss.UNREADABLE)) }
        val whole = cleanNote(text("DESCRIPTION"))
        val title = cleanTitle(text("SUMMARY"))
            .ifEmpty { whole.lineSequence().map(::cleanTitle).firstOrNull { it.isNotEmpty() } }
            ?: return ReadTask(null, setOf(Loss.UNTITLED))
        val note = cleanNote(limitNote(whole))
        if (note.length < whole.length) losses += Loss.NOTE_CUT

        // Some apps mark a time with a second that means nothing.
        val due = end?.let {
            Due(it.local.toLocalDate(), it.local.toLocalTime().truncatedTo(ChronoUnit.MINUTES).takeIf { _ -> it.hasTime })
        }
        val listUid = todo.first(TASK_LIST)?.let { unescapeText(it.value).trim() }?.ifEmpty { null }
        val modifiedAt = instant("LAST-MODIFIED")
        val completedAt = if (isDone()) instant("COMPLETED") ?: modifiedAt ?: now else null
        val parent = todo.all("RELATED-TO")
            .firstOrNull { (it.params["RELTYPE"] ?: "PARENT").equals("PARENT", ignoreCase = true) }
        if (todo.all("ATTACH").any { it.value.isNotBlank() }) losses += Loss.TAGS
        val task = IcsTask(
            uid = todo.first("UID")?.let { unescapeText(it.value).trim() }?.ifEmpty { null } ?: uidOfContent(),
            listUid = listUid,
            title = title,
            note = note,
            due = due,
            recurrence = if (completedAt == null) recurrence(due) else null,
            remind = remind(end, foreign = listUid == null, done = completedAt != null),
            important = todo.first("PRIORITY")?.value?.trim()?.toIntOrNull() in 1..4,
            completedAt = completedAt,
            createdAt = instant("CREATED"),
            modifiedAt = modifiedAt,
            position = todo.first(TASK_POSITION)?.value?.trim()?.toLongOrNull(),
            parentUid = parent?.let { unescapeText(it.value).trim() }?.ifEmpty { null },
            subPosition = todo.first(SUBTASK_POSITION)?.value?.trim()?.toIntOrNull(),
            tags = tags(),
            department = departmentNamed(todo.first(TASK_DEPARTMENT)?.value?.trim()),
        )
        return ReadTask(task, losses)
    }

    private fun text(name: String) = todo.first(name)?.let { unescapeText(it.value) }.orEmpty()

    private fun tags(): List<String> {
        val written = todo.all("CATEGORIES").flatMap { splitList(it.value) }.filter { it.isNotBlank() }
        val tags = written.mapNotNull(::cleanTag).distinctBy(::tagKey)
        if (tags.size > MAX_TAGS || written.any { cleanTag(it) == null }) losses += Loss.TAGS
        return tags.take(MAX_TAGS)
    }

    private fun isDone(): Boolean = when (todo.first("STATUS")?.value?.trim()?.uppercase(Locale.ROOT)) {
        "COMPLETED", "CANCELLED" -> true
        null -> todo.first("COMPLETED") != null
        else -> false
    }

    private fun recurrence(due: Due?): Recurrence? {
        val rules = todo.all("RRULE")
        val dates = todo.all("RDATE")
        if (rules.isEmpty() && dates.isEmpty()) return null
        val rule = rules.singleOrNull()?.takeIf { dates.isEmpty() && due != null }
            ?.let { foreignRecurrence(it.value, due!!, zone) }
        if (rule == null) losses += Loss.RECURRENCE else if (todo.first("EXDATE") != null) losses += Loss.EXCEPTION
        val fromDone = todo.first(REPEAT_FROM)?.value?.trim() == FROM_DONE
        return if (fromDone && rule?.frequency != Frequency.WEEKLY) rule?.copy(fromDone = true) else rule
    }

    /** cleartasks reminds at the due date only. A done task has no reminder left to lose. */
    private fun remind(end: IcsDue?, foreign: Boolean, done: Boolean): Boolean {
        val alarms = todo.children.filter { it.name == "VALARM" }
        if (foreign && !done && alarms.any { !isAtDue(it, end) }) losses += Loss.ALARM_TIME
        return alarms.isNotEmpty() && end != null
    }

    private fun isAtDue(alarm: Component, end: IcsDue?): Boolean {
        val trigger = alarm.first("TRIGGER") ?: return true
        if (end == null || !end.hasTime) return false
        val value = trigger.value.trim()
        if (value.firstOrNull()?.isDigit() == true) return moment(trigger, quiet = true)?.local == end.local
        val offset = try {
            Duration.parse(value)
        } catch (_: DateTimeParseException) {
            return false
        }
        val fromEnd = trigger.params["RELATED"].equals("END", ignoreCase = true)
        val start = if (fromEnd) null else todo.first("DTSTART")?.let { moment(it, quiet = true) }
        return offset.isZero && (start == null || start.local == end.local)
    }

    /** Null for what cannot be read. An unknown time zone counts as that of the phone. */
    private fun moment(property: IcsProperty, quiet: Boolean = false): IcsDue? {
        val value = property.value.trim().uppercase(Locale.ROOT)
        return try {
            if ('T' !in value) return IcsDue(LocalDate.parse(value, DATE).atStartOfDay(), hasTime = false)
            val written = LocalDateTime.parse(value.removeSuffix("Z"), DATE_TIME)
            val from = when {
                value.endsWith("Z") -> ZoneOffset.UTC
                else -> property.params["TZID"]?.let { id ->
                    zoneOf(id) ?: null.also { if (!quiet) losses += Loss.TIME_ZONE }
                } ?: zone
            }
            IcsDue(written.atZone(from).withZoneSameInstant(zone).toLocalDateTime(), hasTime = true)
        } catch (_: DateTimeException) {
            null
        }
    }

    private fun instant(name: String): Instant? =
        todo.first(name)?.let { moment(it, quiet = true) }?.local?.atZone(zone)?.toInstant()

    private fun uidOfContent(): String {
        val content = todo.lines.filterNot { it.startsWith("DTSTAMP", ignoreCase = true) }.joinToString("\n")
        return UUID.nameUUIDFromBytes(content.toByteArray()).toString()
    }
}

/** Some apps put a path before the name, such as /example.org/Europe/Berlin. */
private fun zoneOf(id: String): ZoneId? {
    val parts = id.trim().split("/").filter { it.isNotEmpty() }
    return parts.indices.firstNotNullOfOrNull { from ->
        try {
            ZoneId.of(parts.drop(from).joinToString("/"))
        } catch (_: DateTimeException) {
            null
        }
    }
}
