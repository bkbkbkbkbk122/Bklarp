package com.baryal.invention.tiktok

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.baryal.invention.core.Notifications
import com.baryal.invention.core.Prefs

/** Saves a TikTok in the background, so you can stay in TikTok while it downloads. */
class SaveWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        Prefs.init(applicationContext)
        val link = inputData.getString("link") ?: return Result.failure()
        val video = inputData.getBoolean("video", true)
        val song = inputData.getBoolean("song", false)
        return try {
            val post = TikTok.fetch(link)
            val n = TikTok.saveAll(applicationContext, post, video, song)
            val what = when {
                video && song -> "Video and song"
                song -> "Song"
                post.images.isNotEmpty() -> "Photos"
                else -> "Video"
            }
            Notifications.postAlert(applicationContext, link.hashCode(), "$what saved", if (song && !video) post.musicTitle else post.title.take(80) + if (n > 1) " ($n files)" else "")
            Result.success()
        } catch (e: Exception) {
            if (runAttemptCount < 2) Result.retry()
            else {
                Notifications.postAlert(applicationContext, link.hashCode(), "Couldn't save TikTok", e.message ?: "Try again in a moment")
                Result.failure()
            }
        }
    }

    companion object {
        fun enqueue(ctx: Context, link: String, video: Boolean, song: Boolean) {
            val req = OneTimeWorkRequestBuilder<SaveWorker>()
                .setInputData(workDataOf("link" to link, "video" to video, "song" to song))
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(ctx).enqueue(req)
        }
    }
}
