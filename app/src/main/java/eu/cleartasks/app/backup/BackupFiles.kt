package eu.cleartasks.app.backup

import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** Where the backups lie. Everything throws an [java.io.IOException] when it fails. */
interface BackupFiles {
    /** The names of the files. */
    suspend fun list(): List<String>
    suspend fun read(name: String): ByteArray

    /** Replaces the file of this name, or leaves it as it was when that fails. */
    suspend fun write(name: String, content: ByteArray)

    /** A file that is gone already is fine. */
    suspend fun delete(name: String)
}

fun filesAt(service: BackupService, access: Access, transport: Transport): BackupFiles {
    val calls = Calls(access, transport)
    return when (service) {
        BackupService.FOLDER -> error("A folder is not reached over the network")
        BackupService.KOOFR -> KoofrFiles(calls)
        BackupService.GOOGLE_DRIVE -> DriveFiles(calls)
        BackupService.DROPBOX -> DropboxFiles(calls)
    }
}

private class Calls(private val access: Access, private val transport: Transport) {
    /** Any answer but "not signed in"; a refused token is renewed once. */
    suspend fun ask(
        method: String,
        url: String,
        headers: Map<String, String> = emptyMap(),
        body: ByteArray? = null,
    ): HttpResponse = withContext(Dispatchers.IO) {
        fun send(token: String) =
            transport.send(HttpRequest(method, url, headers + ("Authorization" to "Bearer $token"), body))

        val token = access.token(null)
        val first = send(token)
        if (first.status != 401) return@withContext first
        val second = send(access.token(token))
        if (second.status == 401) throw SignInNeededException()
        second
    }
}

private val JSON = mapOf("Content-Type" to "application/json")

private fun json(vararg fields: Pair<String, Any>) = JSONObject(mapOf(*fields)).toString().toByteArray()

/** Fails unless it is [HttpResponse.ok]; [full] tells whether that is for want of room. */
private fun HttpResponse.orFail(full: (JSONObject) -> Boolean = { false }): HttpResponse {
    if (ok) return this
    if (status == 507 || status == 413 || jsonOf(text)?.let(full) == true) throw StorageFullException()
    throw ServiceException("Status $status")
}

/** An answer that cannot be read must not pass for an empty folder. */
private fun HttpResponse.objects(name: String): List<JSONObject> {
    val array = jsonOf(text)?.optJSONArray(name) ?: throw ServiceException("No $name")
    return (0 until array.length()).mapNotNull(array::optJSONObject)
}

/** In a visible folder at the top of the user's storage, as Koofr has none for apps. */
private class KoofrFiles(private val calls: Calls) : BackupFiles {
    private var mount: String? = null

    override suspend fun list(): List<String> {
        val answer = ask("GET", files("list") + "?" + formOf("path" to FOLDER))
        // Before the first backup.
        if (answer.status == 404) return emptyList()
        return answer.done().objects("files").filter { it.textOf("type") != "dir" }.mapNotNull { it.textOf("name") }
    }

    override suspend fun read(name: String): ByteArray =
        ask("GET", content("get/${encoded(name)}") + "?" + formOf("path" to "$FOLDER/$name")).done().body

    override suspend fun write(name: String, content: ByteArray) {
        val url = content("put") + "?" +
            formOf("path" to FOLDER, "filename" to name, "autorename" to "false", "overwrite" to "true")
        val boundary = "cleartasks-${UUID.randomUUID()}"
        val headers = mapOf("Content-Type" to "multipart/form-data; boundary=$boundary")
        val head = "--$boundary\r\nContent-Disposition: form-data; name=\"file\"; filename=\"$name\"\r\n" +
            "Content-Type: text/calendar\r\n\r\n"
        val body = head.toByteArray() + content + "\r\n--$boundary--\r\n".toByteArray()
        val answer = ask("POST", url, headers, body)
        if (answer.status != 404) {
            answer.done()
            return
        }
        makeFolder()
        ask("POST", url, headers, body).done()
    }

    private suspend fun makeFolder() {
        val folder = json("name" to FOLDER.removePrefix("/"))
        val made = ask("POST", files("folder") + "?" + formOf("path" to "/"), JSON, folder)
        // 409: it is there by now.
        if (made.status != 409) made.done()
    }

    override suspend fun delete(name: String) {
        val answer = ask("DELETE", files("remove") + "?" + formOf("path" to "$FOLDER/$name"))
        if (answer.status != 404) answer.done()
    }

    private suspend fun files(operation: String) = "$HOST/api/v2.1/mounts/${mount()}/files/$operation"

    private suspend fun content(operation: String) = "$HOST/content/api/v2.1/mounts/${mount()}/files/$operation"

    /** The user's own storage, not one that is connected to Koofr. */
    private suspend fun mount(): String = mount ?: run {
        val places = ask("GET", "$HOST/api/v2.1/places").done().objects("places")
        val id = places.firstOrNull { it.optBoolean("isPrimary") }?.textOf("id") ?: throw ServiceException("No storage")
        encoded(id).also { mount = it }
    }

    private suspend fun ask(
        method: String,
        url: String,
        headers: Map<String, String> = emptyMap(),
        body: ByteArray? = null,
    ) = calls.ask(method, url, headers, body)

    private fun HttpResponse.done() = orFail { answer ->
        val code = answer.optJSONObject("error")?.optString("code").orEmpty().lowercase()
        "quota" in code || "space" in code
    }

    private companion object {
        const val HOST = "https://app.koofr.net"
        const val FOLDER = "/cleartasks"
    }
}

/** In the folder that Dropbox gives the app, Apps/cleartasks. It sees nothing else. */
private class DropboxFiles(private val calls: Calls) : BackupFiles {
    override suspend fun list(): List<String> {
        val found = mutableListOf<String>()
        var answer = calls.ask("POST", "$API/files/list_folder", JSON, json("path" to "")).done()
        while (true) {
            answer.objects("entries").filter { it.textOf(".tag") == "file" }.mapNotNullTo(found) { it.textOf("name") }
            val page = jsonOf(answer.text)
            if (page?.optBoolean("has_more") != true) return found
            val cursor = page.textOf("cursor") ?: throw ServiceException("No cursor")
            answer = calls.ask("POST", "$API/files/list_folder/continue", JSON, json("cursor" to cursor)).done()
        }
    }

    override suspend fun read(name: String): ByteArray =
        calls.ask("POST", "$CONTENT/files/download", argument("path" to "/$name")).done().body

    override suspend fun write(name: String, content: ByteArray) {
        val headers = argument("path" to "/$name", "mode" to "overwrite", "mute" to true) +
            ("Content-Type" to "application/octet-stream")
        calls.ask("POST", "$CONTENT/files/upload", headers, content).done()
    }

    override suspend fun delete(name: String) {
        val answer = calls.ask("POST", "$API/files/delete_v2", JSON, json("path" to "/$name"))
        if (!answer.summary().startsWith("path_lookup/not_found")) answer.done()
    }

    private fun argument(vararg fields: Pair<String, Any>) =
        mapOf("Dropbox-API-Arg" to json(*fields).decodeToString())

    private fun HttpResponse.summary() =
        if (status == 409) jsonOf(text)?.textOf("error_summary").orEmpty() else ""

    private fun HttpResponse.done() = orFail { "insufficient_space" in summary() }

    private companion object {
        const val API = "https://api.dropboxapi.com/2"
        const val CONTENT = "https://content.dropboxapi.com/2"
    }
}

/**
 * In a visible folder of the user's Drive. The app only sees files that it has made itself, so it looks
 * for them wherever the user has moved them.
 */
private class DriveFiles(private val calls: Calls) : BackupFiles {
    private class Entry(val id: String, val name: String)

    override suspend fun list(): List<String> = files().map { it.name }.distinct()

    override suspend fun read(name: String): ByteArray {
        val file = files().firstOrNull { it.name == name } ?: throw ServiceException("No such file")
        return calls.ask("GET", "$API/${encoded(file.id)}?alt=media").done().body
    }

    override suspend fun write(name: String, content: ByteArray) {
        // Drive allows many files of one name, so an existing one has to be found first.
        val existing = files().firstOrNull { it.name == name }
        if (existing != null) {
            val url = "$UPLOAD/${encoded(existing.id)}?uploadType=media"
            calls.ask("PATCH", url, mapOf("Content-Type" to TYPE), content).done()
            return
        }
        val about = json("name" to name, "mimeType" to TYPE, "parents" to JSONArray(listOf(folder())))
        val boundary = "cleartasks-${UUID.randomUUID()}"
        val head = "--$boundary\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n${about.decodeToString()}\r\n" +
            "--$boundary\r\nContent-Type: $TYPE\r\n\r\n"
        val body = head.toByteArray() + content + "\r\n--$boundary--\r\n".toByteArray()
        val headers = mapOf("Content-Type" to "multipart/related; boundary=$boundary")
        calls.ask("POST", "$UPLOAD?uploadType=multipart", headers, body).done()
    }

    override suspend fun delete(name: String) = files().filter { it.name == name }.forEach {
        val answer = calls.ask("DELETE", "$API/${encoded(it.id)}")
        if (answer.status != 404) answer.done()
    }

    private suspend fun files() = find("mimeType != '$FOLDER_TYPE' and trashed = false")

    private suspend fun folder(): String {
        find("mimeType = '$FOLDER_TYPE' and name = '$FOLDER' and trashed = false").firstOrNull()?.let { return it.id }
        val made = calls.ask("POST", API, JSON, json("name" to FOLDER, "mimeType" to FOLDER_TYPE)).done()
        return jsonOf(made.text)?.textOf("id") ?: throw ServiceException("No folder")
    }

    /** The one changed last comes first. */
    private suspend fun find(query: String): List<Entry> {
        val found = mutableListOf<Entry>()
        var page: String? = null
        do {
            val fields = formOf(
                "q" to query,
                "orderBy" to "modifiedTime desc",
                "pageSize" to "1000",
                "fields" to "nextPageToken,files(id,name)",
            )
            val answer = calls.ask("GET", "$API?$fields" + page?.let { "&" + formOf("pageToken" to it) }.orEmpty()).done()
            answer.objects("files").mapNotNullTo(found) {
                Entry(it.textOf("id") ?: return@mapNotNullTo null, it.textOf("name") ?: return@mapNotNullTo null)
            }
            page = jsonOf(answer.text)?.textOf("nextPageToken")
        } while (page != null)
        return found
    }

    private fun HttpResponse.done() = orFail { "storageQuotaExceeded" in it.optJSONObject("error")?.toString().orEmpty() }

    private companion object {
        const val API = "https://www.googleapis.com/drive/v3/files"
        const val UPLOAD = "https://www.googleapis.com/upload/drive/v3/files"
        const val FOLDER = "cleartasks"
        const val FOLDER_TYPE = "application/vnd.google-apps.folder"
        const val TYPE = "text/calendar"
    }
}

/** Whose Drive the [token] opens; blocks. */
internal fun googleAccountOf(token: String, transport: Transport): String {
    val url = "https://www.googleapis.com/drive/v3/about?" + formOf("fields" to "user(emailAddress)")
    val answer = transport.send(HttpRequest("GET", url, mapOf("Authorization" to "Bearer $token"))).orFail()
    return jsonOf(answer.text)?.optJSONObject("user")?.textOf("emailAddress") ?: throw ServiceException("No account")
}
