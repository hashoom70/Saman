package ir.hashoom.saman.data

import android.content.Context
import android.net.Uri
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * A single backup file in the user's Google Drive, through the Drive REST API. The drive.file
 * scope only reaches files this app created. No password is ever seen by the app.
 */
object Drive {
    private const val NAME = "saman-backup.zip"
    private const val SCOPE = "https://www.googleapis.com/auth/drive.file"

    fun request(): AuthorizationRequest =
        AuthorizationRequest.builder().setRequestedScopes(listOf(Scope(SCOPE))).build()

    private fun prefs(context: Context) = context.getSharedPreferences("drive", Context.MODE_PRIVATE)

    fun connected(context: Context) = prefs(context).getBoolean("connected", false)
    fun lastRun(context: Context): Long? = prefs(context).getLong("at", 0).takeIf { it > 0 }
    fun setConnected(context: Context, value: Boolean) = prefs(context).edit().putBoolean("connected", value).apply()

    private fun open(url: String, token: String, method: String = "GET"): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 30_000
            readTimeout = 60_000
            setRequestProperty("Authorization", "Bearer $token")
        }

    private fun HttpURLConnection.check(): HttpURLConnection {
        if (responseCode !in 200..299) throw IOException("Google Drive: خطای $responseCode")
        return this
    }

    private fun find(token: String): String? {
        val query = URLEncoder.encode("name='$NAME' and trashed=false", "UTF-8")
        val text = open("https://www.googleapis.com/drive/v3/files?q=$query&orderBy=modifiedTime%20desc&fields=files(id)", token)
            .check().inputStream.bufferedReader().use { it.readText() }
        return JSONObject(text).getJSONArray("files").optJSONObject(0)?.getString("id")
    }

    suspend fun upload(context: Context, token: String) = withContext(Dispatchers.IO) {
        val temp = File.createTempFile("drive", ".zip", context.cacheDir)
        try {
            Transfers(context).export(Uri.fromFile(temp), ExportFormat.ZIP)
            val id = find(token) ?: run {
                val create = open("https://www.googleapis.com/drive/v3/files", token, "POST")
                create.doOutput = true
                create.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                create.outputStream.use { it.write(JSONObject().put("name", NAME).toString().toByteArray()) }
                JSONObject(create.check().inputStream.bufferedReader().use { it.readText() }).getString("id")
            }
            // HttpURLConnection has no PATCH; Google accepts it as an override.
            val send = open("https://www.googleapis.com/upload/drive/v3/files/$id?uploadType=media", token, "POST")
            send.setRequestProperty("X-HTTP-Method-Override", "PATCH")
            send.setRequestProperty("Content-Type", "application/zip")
            send.doOutput = true
            send.setFixedLengthStreamingMode(temp.length())
            send.outputStream.use { output -> temp.inputStream().use { it.copyTo(output) } }
            send.check()
            prefs(context).edit().putLong("at", System.currentTimeMillis()).apply()
        } finally {
            temp.delete()
        }
    }

    /** Returns the backup downloaded into the cache. */
    suspend fun download(context: Context, token: String): File = withContext(Dispatchers.IO) {
        val id = find(token) ?: throw IOException("پشتیبانی در Drive پیدا نشد")
        val file = File(context.cacheDir, NAME)
        open("https://www.googleapis.com/drive/v3/files/$id?alt=media", token).check().inputStream.use { input ->
            file.outputStream().use(input::copyTo)
        }
        file
    }

    /** The token without showing any screen, or null when the user has to approve again. */
    fun silentToken(context: Context): String? {
        val task = Identity.getAuthorizationClient(context).authorize(request())
        val result = com.google.android.gms.tasks.Tasks.await(task)
        return if (result.hasResolution()) null else result.accessToken
    }
}
