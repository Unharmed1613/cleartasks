package eu.cleartasks.app.data

import eu.cleartasks.app.core.Task
import org.json.JSONArray
import org.json.JSONObject

/** A [DeletedTask.toText] beyond this is not kept outside of the app: Android limits what a notification can hold. */
const val MAX_DELETED_TEXT = 100_000

private const val VERSION = 1

/** What [TaskRepository.undoDelete] needs to bring a task back. */
class DeletedTask internal constructor(internal val task: Task) {
    /** All of the task, for [fromText] in a later process, perhaps of a later version of the app. */
    fun toText(): String {
        val json = JSONObject().put("version", VERSION)
        with(task.toEntity()) {
            json.put("id", id).put("uid", uid).put("listId", listId).put("title", title)
                .put("dueDate", dueDate).put("dueTime", dueTime).put("rrule", rrule)
                .put("remind", remind).put("reminded", reminded).put("shown", shown)
                .put("createdAt", createdAt).put("modifiedAt", modifiedAt).put("completedAt", completedAt)
                .put("important", important).put("note", note).put("snoozedUntil", snoozedUntil)
                .put("position", position).put("tags", tags).put("department", department)
                .put("remindedAt", remindedAt)
        }
        val subtasks = task.subtaskEntities(task.id).map {
            JSONObject().put("uid", it.uid).put("title", it.title).put("position", it.position)
                .put("createdAt", it.createdAt).put("modifiedAt", it.modifiedAt).put("completedAt", it.completedAt)
        }
        return json.put("subtasks", JSONArray(subtasks)).toString()
    }

    companion object {
        /** Null if it cannot be read. */
        fun fromText(text: String): DeletedTask? = try {
            JSONObject(text).takeIf { it.getInt("version") == VERSION }?.let { DeletedTask(taskOf(it)) }
        } catch (_: Exception) {
            null
        }

        private fun taskOf(json: JSONObject): Task {
            val id = json.getLong("id")
            val task = TaskEntity(
                id = id,
                uid = json.getString("uid"),
                listId = json.getLong("listId"),
                title = json.getString("title"),
                dueDate = json.textOrNull("dueDate"),
                dueTime = json.textOrNull("dueTime"),
                rrule = json.textOrNull("rrule"),
                remind = json.getBoolean("remind"),
                reminded = json.getBoolean("reminded"),
                shown = json.getBoolean("shown"),
                createdAt = json.getLong("createdAt"),
                modifiedAt = json.getLong("modifiedAt"),
                completedAt = json.longOrNull("completedAt"),
                important = json.getBoolean("important"),
                note = json.getString("note"),
                snoozedUntil = json.longOrNull("snoozedUntil"),
                position = json.longOrNull("position"),
                tags = json.getString("tags"),
                department = json.textOrNull("department"),
                remindedAt = json.longOrNull("remindedAt"),
            )
            val rows = json.getJSONArray("subtasks")
            val subtasks = List(rows.length()) { rows.getJSONObject(it) }.map {
                SubtaskEntity(
                    uid = it.getString("uid"),
                    taskId = id,
                    title = it.getString("title"),
                    position = it.getInt("position"),
                    createdAt = it.getLong("createdAt"),
                    modifiedAt = it.getLong("modifiedAt"),
                    completedAt = it.longOrNull("completedAt"),
                )
            }
            return TaskWithSubtasks(task, subtasks).toTask()
        }

        private fun JSONObject.textOrNull(name: String): String? = if (has(name)) getString(name) else null

        private fun JSONObject.longOrNull(name: String): Long? = if (has(name)) getLong(name) else null
    }
}
