package expo.modules.callbacksensors

import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Minimalny klient HTTP dla kodu natywnego (bez dodatkowych bibliotek). Wywołania blokujące. */
object ApiClient {
  data class Response(val code: Int, val body: String)

  private const val CONNECT_TIMEOUT_MS = 10_000
  private const val READ_TIMEOUT_MS = 15_000

  @Throws(IOException::class)
  fun postJson(url: String, json: JSONObject, bearer: String?): Response {
    val connection = URL(url).openConnection() as HttpURLConnection
    try {
      connection.requestMethod = "POST"
      connection.connectTimeout = CONNECT_TIMEOUT_MS
      connection.readTimeout = READ_TIMEOUT_MS
      connection.doOutput = true
      connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
      connection.setRequestProperty("Accept", "application/json")
      if (bearer != null) connection.setRequestProperty("Authorization", "Bearer $bearer")
      connection.outputStream.use { it.write(json.toString().toByteArray(Charsets.UTF_8)) }

      val code = connection.responseCode
      val stream = if (code >= 400) connection.errorStream else connection.inputStream
      val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
      return Response(code, body)
    } finally {
      connection.disconnect()
    }
  }
}
