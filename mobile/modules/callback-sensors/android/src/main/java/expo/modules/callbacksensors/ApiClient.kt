package expo.modules.callbacksensors

import android.content.Context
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
  fun postJson(url: String, json: JSONObject, bearer: String?): Response = request("POST", url, json, bearer)

  @Throws(IOException::class)
  fun request(method: String, url: String, json: JSONObject?, bearer: String?): Response {
    val connection = URL(url).openConnection() as HttpURLConnection
    try {
      connection.requestMethod = method
      connection.connectTimeout = CONNECT_TIMEOUT_MS
      connection.readTimeout = READ_TIMEOUT_MS
      connection.setRequestProperty("Accept", "application/json")
      if (bearer != null) connection.setRequestProperty("Authorization", "Bearer $bearer")
      if (json != null) {
        connection.doOutput = true
        connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
        connection.outputStream.use { it.write(json.toString().toByteArray(Charsets.UTF_8)) }
      }

      val code = connection.responseCode
      val stream = if (code >= 400) connection.errorStream else connection.inputStream
      val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
      return Response(code, body)
    } finally {
      connection.disconnect()
    }
  }

  /**
   * Żądanie z tokenem zalogowanego konta (P1-12): po 401 jedno odświeżenie i ponowienie.
   * @return null, gdy nie ma sesji (trzeba się zalogować).
   */
  @Throws(IOException::class)
  fun authorized(context: Context, method: String, path: String, json: JSONObject? = null): Response? {
    val baseUrl = SessionStore.baseUrl(context) ?: return null
    var token = SessionStore.accessToken(context) ?: return null
    var response = request(method, baseUrl + path, json, token)
    if (response.code == 401) {
      token = SessionStore.accessToken(context, rejectedToken = token) ?: return null
      response = request(method, baseUrl + path, json, token)
    }
    return response
  }
}
