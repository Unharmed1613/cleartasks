package eu.cleartasks.app.backup

import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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

/** In a visible folder at the top of the user's storage, as Koofr has none for apps. */
class KoofrFiles(private val access: Access, private val transport: Transport) : BackupFiles {
    private var mount: String? = null

    override suspend fun list(): List<String> {
        val answer = ask("GET", files("list") + "?" + formOf("path" to FOLDER))
        // Before the first backup.
        if (answer.status == 404) return emptyList()
        return answer.orFail().objects("files").filter { it.textOf("type") != "dir" }.mapNotNull { it.textOf("name") }
    }

    override suspend fun read(name: String): ByteArray =
        ask("GET", content("get/${encoded(name)}") + "?" + formOf("path" to "$FOLDER/$name")).orFail().body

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
            answer.orFail()
            return
        }
        makeFolder()
        ask("POST", url, headers, body).orFail()
    }

    private suspend fun makeFolder() {
        val folder = JSONObject().put("name", FOLDER.removePrefix("/")).toString().toByteArray()
        val headers = mapOf("Content-Type" to "application/json")
        val made = ask("POST", files("folder") + "?" + formOf("path" to "/"), headers, folder)
        // 409: it is there by now.
        if (made.status != 409) made.orFail()
    }

    override suspend fun delete(name: String) {
        val answer = ask("DELETE", files("remove") + "?" + formOf("path" to "$FOLDER/$name"))
        if (answer.status != 404) answer.orFail()
    }

    private suspend fun files(operation: String) = "$HOST/api/v2.1/mounts/${mount()}/files/$operation"

    private suspend fun content(operation: String) = "$HOST/content/api/v2.1/mounts/${mount()}/files/$operation"

    /** The user's own storage, not one that is connected to Koofr. */
    private suspend fun mount(): String = mount ?: run {
        val places = ask("GET", "$HOST/api/v2.1/places").orFail().objects("places")
        val id = places.firstOrNull { it.optBoolean("isPrimary") }?.textOf("id") ?: throw KoofrException("No storage")
        encoded(id).also { mount = it }
    }

    /** Any answer but "not signed in"; a refused token is renewed once. */
    private suspend fun ask(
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

    private fun HttpResponse.orFail(): HttpResponse {
        if (ok) return this
        val code = jsonOf(text)?.optJSONObject("error")?.optString("code").orEmpty().lowercase()
        if (status == 507 || status == 413 || "quota" in code || "space" in code) throw StorageFullException()
        throw KoofrException("Status $status")
    }

    private fun HttpResponse.objects(name: String): List<JSONObject> {
        // An answer that cannot be read must not pass for an empty folder.
        val array = jsonOf(text)?.optJSONArray(name) ?: throw KoofrException("No $name")
        return (0 until array.length()).mapNotNull(array::optJSONObject)
    }

    private companion object {
        const val HOST = "https://app.koofr.net"
        const val FOLDER = "/cleartasks"
    }
}
