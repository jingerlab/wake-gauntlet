package com.jingerlab.wakegauntlet

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

class EveningTrackWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        try {
            val client = OkHttpClient.Builder()
                .connectTimeout(20, TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS)
                .build()

            // Query random open-license audio items from Internet Archive
            val randomPage = (1..40).random()
            val searchUrl = "https://archive.org/advancedsearch.php?q=mediatype:(audio)+AND+format:(VBR+MP3)&fl[]=identifier,title&rows=25&page=$randomPage&output=json"
            val searchResp = client.newCall(Request.Builder().url(searchUrl).build()).execute()
            val docs = JSONObject(searchResp.body?.string() ?: return@withContext Result.retry())
                .getJSONObject("response")
                .getJSONArray("docs")

            if (docs.length() == 0) return@withContext Result.retry()

            val chosen = docs.getJSONObject((0 until docs.length()).random())
            val identifier = chosen.getString("identifier")
            val title = chosen.optString("title", identifier)

            // Resolve first playable MP3 file in that item
            val metaUrl = "https://archive.org/metadata/$identifier/files"
            val metaResp = client.newCall(Request.Builder().url(metaUrl).build()).execute()
            val files = JSONObject(metaResp.body?.string() ?: return@withContext Result.retry())
                .getJSONArray("result")

            var mp3Name: String? = null
            for (i in 0 until files.length()) {
                val f = files.getJSONObject(i)
                val name = f.optString("name")
                val size = f.optString("size", "0").toLongOrNull() ?: 0L
                if (name.endsWith(".mp3", ignoreCase = true) && size in 500_000L..18_000_000L) {
                    mp3Name = name
                    break
                }
            }

            if (mp3Name == null) return@withContext Result.retry()

            val downloadUrl = "https://archive.org/download/$identifier/${mp3Name.replace(" ", "%20")}"
            val audioResp = client.newCall(Request.Builder().url(downloadUrl).build()).execute()
            val bytes = audioResp.body?.bytes() ?: return@withContext Result.retry()

            val outFile = File(applicationContext.filesDir, "tonight_alarm.mp3")
            outFile.writeBytes(bytes)

            applicationContext.getSharedPreferences("wake_prefs", Context.MODE_PRIVATE)
                .edit()
                .putString("cached_track_title", title)
                .putLong("cached_track_time", System.currentTimeMillis())
                .apply()

            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
    }
}
