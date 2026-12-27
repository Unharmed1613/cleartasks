package eu.cleartasks.app.backup

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** The largest file that can be imported, and so the largest one worth backing up. */
const val MAX_BACKUP_BYTES = 30 * 1024 * 1024

class HttpRequest(
    val method: String,
    val url: String,
    val headers: Map<String, String> = emptyMap(),
    val body: ByteArray? = null,
)

class HttpResponse(val status: Int, val body: ByteArray) {
    val ok get() = status in 200..299
    val text get() = body.decodeToString()
}

/** Blocks until the answer is there; throws an [IOException] when there is none. */
fun interface Transport {
    fun send(request: HttpRequest): HttpResponse
}

/** The app's only way to the internet of its own. It leads to the services for backups and nowhere else. */
object ServiceTransport : Transport {
    private val HOSTS =
        setOf("app.koofr.net", "api.dropboxapi.com", "content.dropboxapi.com", "www.googleapis.com")

    override fun send(request: HttpRequest): HttpResponse {
        val url = URL(request.url)
        require(url.protocol == "https" && url.host in HOSTS && url.port == -1 && url.userInfo == null) {
            "Not a service for backups: ${url.host}"
        }
        val connection = url.openConnection() as HttpURLConnection
        try {
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 15_000
            connection.readTimeout = 30_000
            connection.useCaches = false
            connection.requestMethod = request.method
            request.headers.forEach(connection::setRequestProperty)
            request.body?.let { body ->
                connection.doOutput = true
                connection.setFixedLengthStreamingMode(body.size)
                connection.outputStream.use { it.write(body) }
            }
            val status = connection.responseCode
            val stream = if (status >= 400) connection.errorStream else connection.inputStream
            val body = ByteArrayOutputStream()
            stream?.use { input ->
                val buffer = ByteArray(16 * 1024)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    body.write(buffer, 0, count)
                    if (body.size() > MAX_BACKUP_BYTES) throw IOException("The answer is too long")
                }
            }
            return HttpResponse(status, body.toByteArray())
        } finally {
            connection.disconnect()
        }
    }
}

internal fun formOf(vararg fields: Pair<String, String>): String =
    fields.joinToString("&") { (name, value) -> "${encoded(name)}=${encoded(value)}" }

/** Also right within a path, where a plus would stay a plus. */
internal fun encoded(text: String): String = URLEncoder.encode(text, "UTF-8").replace("+", "%20")
