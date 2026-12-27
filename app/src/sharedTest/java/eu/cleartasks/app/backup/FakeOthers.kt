package eu.cleartasks.app.backup

import android.content.Intent
import java.io.IOException
import java.net.URI
import java.net.URLDecoder
import org.json.JSONArray
import org.json.JSONObject

private fun answer(status: Int, text: String = "{}") = FakeKoofr.answer(status, text)

private fun fieldsOf(form: String) = form.split("&").filter { it.isNotEmpty() }.associate {
    val (name, value) = it.split("=", limit = 2)
    URLDecoder.decode(name, "UTF-8") to URLDecoder.decode(value, "UTF-8")
}

/** Dropbox in memory, as far as the backups need it. Lists two files at a time. */
internal class FakeDropbox : Transport {
    val files = sortedMapOf<String, String>()
    var full = false
    var valid = "access-1"
    var refusesRefresh = false

    /** What the page in the browser was given; the token is only for whoever knows its origin. */
    var challenge = ""
    private var tokens = 1

    override fun send(request: HttpRequest): HttpResponse {
        val uri = URI(request.url)
        check(request.method == "POST")
        val body = request.body ?: ByteArray(0)
        if (uri.path == "/oauth2/token") return token(fieldsOf(body.decodeToString()))
        if (request.headers["Authorization"] != "Bearer $valid") return answer(401)
        val argument = request.headers["Dropbox-API-Arg"]
        check((argument != null) == (uri.host == "content.dropboxapi.com"))
        val fields = JSONObject(argument ?: body.decodeToString())
        val name = fields.optString("path").removePrefix("/")
        return when (uri.path) {
            "/2/files/list_folder" -> page(0)
            "/2/files/list_folder/continue" -> page(fields.getString("cursor").toInt())
            "/2/files/upload" -> {
                check(fields.getString("mode") == "overwrite")
                if (full) return answer(409, """{"error_summary":"path/insufficient_space/.."}""")
                files[name] = body.decodeToString()
                answer(200)
            }
            "/2/files/download" -> files[name]?.let { answer(200, it) } ?: answer(409)
            "/2/files/delete_v2" ->
                if (files.remove(name) != null) answer(200)
                else answer(409, """{"error_summary":"path_lookup/not_found/.."}""")
            else -> answer(404)
        }
    }

    private fun page(from: Int): HttpResponse {
        val entries = files.keys.drop(from).take(2).map { JSONObject().put(".tag", "file").put("name", it) } +
            JSONObject().put(".tag", "folder").put("name", "cleartasks-2026-01-01-aaaa.ics")
        val more = from + 2 < files.size
        val page = JSONObject().put("entries", JSONArray(entries)).put("cursor", "${from + 2}").put("has_more", more)
        return answer(200, page.toString())
    }

    private fun token(fields: Map<String, String>): HttpResponse {
        check(fields["client_id"] == "key" && "client_secret" !in fields)
        val first = fields["grant_type"] == "authorization_code"
        val good = if (first) {
            fields["code"] == "good" && fields["redirect_uri"] == "test.app://oauth/dropbox" &&
                challengeOf(fields.getValue("code_verifier")) == challenge
        } else {
            !refusesRefresh && fields["refresh_token"] == "refresh"
        }
        if (!good) return answer(400, """{"error":"invalid_grant"}""")
        valid = "access-${++tokens}"
        // Only the first answer has it.
        val refresh = if (first) ""","refresh_token":"refresh"""" else ""
        return answer(200, """{"access_token":"$valid","expires_in":14400$refresh}""")
    }
}

/** Google Drive in memory, as far as the backups need it. Lists two files at a time. */
internal class FakeDrive : Transport {
    class Entry(val id: String, val name: String, val type: String, val parent: String?, var text: String, var trashed: Boolean = false)

    val entries = mutableListOf<Entry>()
    private var made = 0
    var full = false
    var valid = "token-1"
    val names get() = entries.filter { it.type == "text/calendar" && !it.trashed }.map { it.name }.sorted()

    fun add(name: String, type: String, parent: String?, text: String) =
        Entry("id/${++made}", name, type, parent, text).also(entries::add)

    override fun send(request: HttpRequest): HttpResponse {
        if (request.headers["Authorization"] != "Bearer $valid") return answer(401)
        val uri = URI(request.url)
        val query = fieldsOf(uri.rawQuery.orEmpty())
        val body = request.body?.decodeToString().orEmpty()
        val id = uri.path.substringAfter("/drive/v3/files", "").removePrefix("/")
        val entry = entries.firstOrNull { it.id == id }
        return when {
            uri.path == "/drive/v3/about" -> answer(200, """{"user":{"emailAddress":"${FakeGoogle.ACCOUNT}"}}""")
            request.method == "GET" && id.isEmpty() -> list(query)
            request.method != "DELETE" && full && "/upload/" in uri.path -> answer(
                403, """{"error":{"code":403,"errors":[{"domain":"usageLimits","reason":"storageQuotaExceeded"}]}}""",
            )
            request.method == "POST" && "/upload/" in uri.path -> {
                check(query["uploadType"] == "multipart")
                val (_, head, content) = body.split("\r\n\r\n", limit = 3)
                val about = JSONObject(head.substringBefore("\r\n--"))
                add(
                    about.getString("name"), about.getString("mimeType"),
                    about.getJSONArray("parents").getString(0), content.substringBeforeLast("\r\n--"),
                )
                answer(200)
            }
            request.method == "POST" -> {
                val about = JSONObject(body)
                val made = add(about.getString("name"), about.getString("mimeType"), null, "")
                answer(200, JSONObject().put("id", made.id).toString())
            }
            entry == null -> answer(404)
            request.method == "PATCH" -> {
                entry.text = body
                answer(200)
            }
            request.method == "DELETE" -> {
                entries -= entry
                answer(204)
            }
            else -> answer(200, entry.text)
        }
    }

    private fun list(query: Map<String, String>): HttpResponse {
        val asked = query.getValue("q")
        check("trashed = false" in asked)
        val folders = "mimeType = " in asked
        val found = entries.filter { !it.trashed && (it.type == FOLDER) == folders }
            .filter { !folders || "name = '${it.name}'" in asked }.reversed()
        val from = query["pageToken"]?.toInt() ?: 0
        val page = JSONObject().put(
            "files", JSONArray(found.drop(from).take(2).map { JSONObject().put("id", it.id).put("name", it.name) }),
        )
        if (from + 2 < found.size) page.put("nextPageToken", "${from + 2}")
        return answer(200, page.toString())
    }

    companion object {
        const val FOLDER = "application/vnd.google-apps.folder"
    }
}

/** Play services that agree to everything, until [revoked]. */
internal class FakeGoogle(private val drive: FakeDrive = FakeDrive()) : GoogleAccess {
    override var available = true
    var revoked = false
    var offline = false

    override suspend fun authorize(): GoogleGrant {
        if (offline) throw IOException("no network")
        return GoogleGrant.Granted(drive.valid)
    }

    override fun grantFrom(answer: Intent?): GoogleGrant? = null

    override fun forAccount(account: String) = Access {
        check(account == ACCOUNT)
        if (offline) throw IOException("no network")
        if (revoked) throw SignInNeededException()
        drive.valid
    }

    companion object {
        const val ACCOUNT = "someone@example.com"
    }
}
