package expo.modules.callbacksensors

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import org.json.JSONObject
import java.io.IOException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * P1-10: jedyny właściciel tokenów (access + refresh) na telefonie.
 *
 * Zdarzenia wysyła kod natywny (WorkManager), także gdy warstwa JS nie działa, więc tokeny muszą być
 * dostępne bez JS. Refresh token jest jednorazowy (P1-8): gdyby JS i kod natywny odświeżały go
 * niezależnie, serwer uznałby drugie użycie za kradzież i unieważnił sesję. Dlatego JS pobiera access
 * token przez moduł, a odświeżanie odbywa się tylko tutaj, pod jedną blokadą.
 *
 * Sesja jest zapisana w SharedPreferences jako JSON zaszyfrowany AES-GCM kluczem z Android Keystore
 * (klucz nie opuszcza Keystore).
 */
object SessionStore {
  private const val PREFS = "callback_session"
  private const val KEY_SESSION = "session"
  private const val KEY_ALIAS = "callback_session_key"
  private const val REFRESH_PATH = "/api/v1/auth/refresh"

  /** Odśwież, gdy do wygaśnięcia access tokenu zostało mniej niż tyle ms (jak w kliencie JS z P1-9). */
  private const val REFRESH_MARGIN_MS = 60_000L

  data class Session(
    val baseUrl: String,
    val accessToken: String,
    val refreshToken: String,
    val expiresAt: Long
  )

  private val lock = Any()

  fun save(context: Context, baseUrl: String, accessToken: String, refreshToken: String, expiresInSec: Long) =
    synchronized(lock) {
      write(
        context,
        Session(baseUrl.trimEnd('/'), accessToken, refreshToken, System.currentTimeMillis() + expiresInSec * 1000)
      )
    }

  fun hasSession(context: Context): Boolean = synchronized(lock) { read(context) != null }

  fun baseUrl(context: Context): String? = synchronized(lock) { read(context)?.baseUrl }

  /** Usuwa sesję; zwraca refresh token, żeby JS mógł go unieważnić na serwerze (/auth/logout). */
  fun clear(context: Context): String? = synchronized(lock) {
    val old = read(context)
    prefs(context).edit().remove(KEY_SESSION).apply()
    old?.refreshToken
  }

  /**
   * Ważny access token, w razie potrzeby po odświeżeniu.
   *
   * @param rejectedToken token, który serwer właśnie odrzucił (401) – jeśli to nadal bieżący token,
   *   odświeżamy niezależnie od czasu. Gdy kilka żądań dostanie 401 naraz, odświeża tylko pierwsze,
   *   kolejne dostają już nowy token.
   * @return null, gdy nie ma sesji albo serwer odrzucił refresh token (trzeba zalogować się ponownie).
   * @throws IOException brak połączenia lub błąd serwera przy odświeżaniu – sesja zostaje.
   */
  fun accessToken(context: Context, rejectedToken: String? = null): String? = synchronized(lock) {
    val session = read(context) ?: return null
    val expiring = session.expiresAt - System.currentTimeMillis() < REFRESH_MARGIN_MS
    val rejected = rejectedToken != null && rejectedToken == session.accessToken
    if (!expiring && !rejected) return session.accessToken
    refresh(context, session)?.accessToken
  }

  private fun refresh(context: Context, session: Session): Session? {
    val response = ApiClient.postJson(
      session.baseUrl + REFRESH_PATH,
      JSONObject().put("refreshToken", session.refreshToken),
      bearer = null
    )
    return when (response.code) {
      200 -> {
        val json = JSONObject(response.body)
        val next = Session(
          session.baseUrl,
          json.getString("accessToken"),
          json.getString("refreshToken"),
          System.currentTimeMillis() + json.optLong("expiresIn", 900) * 1000
        )
        write(context, next)
        Log.i(SensorEventStore.TAG, "Access token odświeżony")
        next
      }
      401, 403 -> {
        Log.w(SensorEventStore.TAG, "Refresh token odrzucony – sesja zakończona")
        prefs(context).edit().remove(KEY_SESSION).apply()
        null
      }
      else -> throw IOException("Odświeżenie tokenu: HTTP ${response.code}")
    }
  }

  // --- zapis zaszyfrowany ----------------------------------------------------------------------

  private fun prefs(context: Context) =
    context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

  private fun write(context: Context, session: Session) {
    val json = JSONObject()
      .put("baseUrl", session.baseUrl)
      .put("accessToken", session.accessToken)
      .put("refreshToken", session.refreshToken)
      .put("expiresAt", session.expiresAt)
    prefs(context).edit().putString(KEY_SESSION, encrypt(json.toString())).apply()
  }

  private fun read(context: Context): Session? {
    val stored = prefs(context).getString(KEY_SESSION, null) ?: return null
    return try {
      val json = JSONObject(decrypt(stored))
      Session(
        json.getString("baseUrl"),
        json.getString("accessToken"),
        json.getString("refreshToken"),
        json.getLong("expiresAt")
      )
    } catch (e: Exception) {
      // Np. klucz Keystore usunięty po przywróceniu kopii zapasowej – trzeba zalogować się ponownie.
      Log.w(SensorEventStore.TAG, "Nie można odczytać sesji – usuwam", e)
      prefs(context).edit().remove(KEY_SESSION).apply()
      null
    }
  }

  private fun key(): SecretKey {
    val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
    val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
    generator.init(
      KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
        .setKeySize(256)
        .build()
    )
    return generator.generateKey()
  }

  private fun encrypt(plain: String): String {
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(Cipher.ENCRYPT_MODE, key())
    val iv = cipher.iv
    val encrypted = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
    return Base64.encodeToString(iv + encrypted, Base64.NO_WRAP)
  }

  private fun decrypt(stored: String): String {
    val bytes = Base64.decode(stored, Base64.NO_WRAP)
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes, 0, GCM_IV_LENGTH))
    return String(cipher.doFinal(bytes, GCM_IV_LENGTH, bytes.size - GCM_IV_LENGTH), Charsets.UTF_8)
  }

  private const val GCM_IV_LENGTH = 12
}
