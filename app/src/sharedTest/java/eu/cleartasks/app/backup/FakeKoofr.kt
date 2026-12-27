package eu.cleartasks.app.backup

import java.io.File
import java.io.IOException
import java.net.URI
import java.net.URLDecoder
import org.json.JSONArray
import org.json.JSONObject

/** Koofr in memory, as far as the backups need it. */
internal class FakeKoofr : Transport {
    /** Null until the folder has been made. */
    var files: MutableMap<String, String>? = null
    var offline = false

    /** Answers to give instead, by a part of the address. */
    val instead = mutableMapOf<String, HttpResponse>()
    var valid = "access-1"
    var refusesRefresh = false
    val requests = mutableListOf<HttpRequest>()
    private var tokens = 1

    fun asked(part: String) = requests.count { part in it.url }

    override fun send(request: HttpRequest): HttpResponse {
        if (offline) throw IOException("no network")
        requests += request
        instead.entries.firstOrNull { it.key in request.url }?.let { return it.value }
        val uri = URI(request.url)
        if (uri.path == "/oauth2/token") return token(fields(request.body!!.decodeToString()))
        if (request.headers["Authorization"] != "Bearer $valid") return answer(401)
        val query = fields(uri.rawQuery.orEmpty())
        val stored = files
        val operation = uri.path.substringAfter("/files/")
        return when {
            uri.path == "/api/v2.1/places" -> answer(
                200,
                """{"places":[{"id":"other","isPrimary":false},{"id":"my own","isPrimary":true}]}""",
            )
            "/mounts/my own/" !in uri.path -> answer(404)
            operation == "folder" -> {
                check(query["path"] == "/" && JSONObject(request.body!!.decodeToString())["name"] == "cleartasks")
                if (stored == null) files = mutableMapOf()
                answer(if (stored == null) 200 else 409)
            }
            stored == null -> answer(404)
            operation == "list" -> {
                val entries = stored.keys.map { JSONObject().put("name", it).put("type", "file") } +
                    JSONObject().put("name", "cleartasks-2026-01-01-aaaa.ics").put("type", "dir")
                answer(200, JSONObject().put("files", JSONArray(entries)).toString())
            }
            operation == "put" -> {
                check(query["path"] == "/cleartasks" && query["overwrite"] == "true" && query["autorename"] == "false")
                val body = request.body!!.decodeToString()
                stored[query.getValue("filename")] =
                    body.substringAfter("\r\n\r\n").substringBeforeLast("\r\n--").substringBeforeLast("\r\n--")
                answer(200)
            }
            operation == "remove" ->
                answer(if (stored.remove(query.getValue("path").removePrefix("/cleartasks/")) == null) 404 else 200)
            operation.startsWith("get/") -> stored[operation.removePrefix("get/")]?.let { answer(200, it) } ?: answer(404)
            else -> answer(404)
        }
    }

    private fun token(fields: Map<String, String>): HttpResponse {
        check(fields["client_id"] == "id" && fields["client_secret"] == "secret")
        val good = when (fields["grant_type"]) {
            "authorization_code" -> fields["code"] == "good" && fields["redirect_uri"] == "test.app://oauth/koofr"
            "refresh_token" -> !refusesRefresh && fields["refresh_token"] == "refresh"
            else -> false
        }
        if (!good) return answer(400, """{"error":"invalid_grant"}""")
        valid = "access-${++tokens}"
        return answer(200, """{"access_token":"$valid","refresh_token":"refresh","expires_in":3600}""")
    }

    private fun fields(form: String) = form.split("&").filter { it.isNotEmpty() }.associate {
        val (name, value) = it.split("=", limit = 2)
        URLDecoder.decode(name, "UTF-8") to URLDecoder.decode(value, "UTF-8")
    }

    companion object {
        fun answer(status: Int, text: String = "{}") = HttpResponse(status, text.toByteArray())
        val KEYS = Registration("id", "secret", "key", google = true)
    }
}

/** Readable on the disk, and able to lose its key. */
internal class PlainSealer(var broken: Boolean = false) : Sealer {
    override fun seal(text: String) = if (broken) throw IOException("no key") else text.toByteArray()
    override fun open(bytes: ByteArray) = if (broken) null else bytes.decodeToString()
}

internal fun temporaryFile(): File = File.createTempFile("link", null).apply { delete(); deleteOnExit() }
