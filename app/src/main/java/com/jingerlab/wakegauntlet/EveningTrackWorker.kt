package com.jingerlab.wakegauntlet

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class EveningTrackWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        try {
            setProgress(workDataOf("status" to "Connecting to Audius music network..."))

            val client = OkHttpClient.Builder()
                .connectTimeout(20, TimeUnit.SECONDS)
                .readTimeout(45, TimeUnit.SECONDS)
                .followRedirects(true)
                .build()

            val prefs = applicationContext.getSharedPreferences("wake_prefs", Context.MODE_PRIVATE)
            val playedIds = prefs.getStringSet("played_audius_ids", emptySet())?.toMutableSet() ?: mutableSetOf()

            // Pick a random genre and time window so every day pulls a fresh vibe
            val genres = listOf(
                "Electronic", "Pop", "Rock", "Alternative", "Hip-Hop/Rap",
                "Dance", "House", "Jazz", "Acoustic", "Classical", "R&B/Soul", "Ambient"
            )
            val timeWindows = listOf("week", "month", "year", "allTime")
            val chosenGenre = genres.random()
            val chosenTime = timeWindows.random()
            val encodedGenre = URLEncoder.encode(chosenGenre, "UTF-8")

            setProgress(workDataOf("status" to "Fetching $chosenGenre tracks ($chosenTime)..."))

            val listUrl = "https://api.audius.co/v1/tracks/trending?genre=$encodedGenre&time=$chosenTime&limit=50&app_name=WakeGauntlet"
            val listResp = client.newCall(Request.Builder().url(listUrl).build()).execute()
            val listBody = listResp.body?.string()
                ?: return@withContext Result.failure(workDataOf("error" to "Empty Audius response"))

            val dataArray = JSONObject(listBody).optJSONArray("data")
                ?: return@withContext Result.failure(workDataOf("error" to "No tracks in response"))

            // Collect valid unplayed songs between 90 seconds and 8 minutes
            data class CandidateSong(val id: String, val title: String, val artist: String, val durationSec: Int)
            val candidates = mutableListOf<CandidateSong>()

            for (i in 0 until dataArray.length()) {
                val track = dataArray.getJSONObject(i)
                val id = track.optString("id")
                val title = track.optString("title", "Untitled")
                val artist = track.optJSONObject("user")?.optString("name", "Unknown Artist") ?: "Unknown Artist"
                val duration = track.optInt("duration", 0)
                val isStreamable = track.optBoolean("is_streamable", true)

                if (id.isNotEmpty() && isStreamable && duration in 90..480 && id !in playedIds) {
                    candidates.add(CandidateSong(id, title, artist, duration))
                }
            }

            if (candidates.isEmpty()) {
                // Reset played history if all tracks in this slice were exhausted
                playedIds.clear()
                return@withContext Result.retry()
            }

            for (song in candidates.shuffled().take(5)) {
                val displayTitle = "${song.title} — ${song.artist} ($chosenGenre)"
                setProgress(workDataOf("status" to "Downloading: $displayTitle..."))

                val streamUrl = "https://api.audius.co/v1/tracks/${song.id}/stream?app_name=WakeGauntlet"
                val audioResp = client.newCall(Request.Builder().url(streamUrl).build()).execute()
                if (!audioResp.isSuccessful) continue

                val bytes = audioResp.body?.bytes() ?: continue
                if (bytes.size >= 800_000) {
                    val outFile = File(applicationContext.filesDir, "tonight_alarm.mp3")
                    outFile.writeBytes(bytes)

                    playedIds.add(song.id)
                    if (playedIds.size > 300) {
                        playedIds.remove(playedIds.first())
                    }

                    val sizeMb = String.format("%.2f MB", bytes.size / (1024.0 * 1024.0))
                    prefs.edit()
                        .putString("cached_track_title", displayTitle)
                        .putString("cached_track_size", sizeMb)
                        .putLong("cached_track_time", System.currentTimeMillis())
                        .putStringSet("played_audius_ids", playedIds)
                        .apply()

                    return@withContext Result.success(workDataOf("title" to displayTitle, "size" to sizeMb))
                }
            }

            Result.retry()
        } catch (e: Exception) {
            Result.failure(workDataOf("error" to (e.localizedMessage ?: "Network error")))
        }
    }
}
