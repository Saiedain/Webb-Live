package com.webblive.app

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

class WebbWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result =
        withContext(Dispatchers.IO) {

            try {
                val context = applicationContext

                val oldImages =
                    WebbRepository.loadImages(context)

                val newImages =
                    WebbRepository.fetchImages()

                if (newImages.isEmpty()) {
                    return@withContext Result.retry()
                }

                val latest = newImages.first()

                val previous =
                    oldImages.firstOrNull()

                WebbRepository.saveImages(
                    context,
                    newImages
                )

                WebbWidget.updateAll(
                    context,
                    latest
                )

                if (previous != null &&
                    previous.imageUrl != latest.imageUrl
                ) {
                    sendNotification(context, latest)
                }

                Result.success()

            } catch (e: Exception) {
                Result.retry()
            }
        }

    private fun sendNotification(
        context: Context,
        image: WebbImage
    ) {

        val manager = context.getSystemService(
            Context.NOTIFICATION_SERVICE
        ) as NotificationManager

        val channel = NotificationChannel(
            "webb_updates",
            "New Webb photographs",
            NotificationManager.IMPORTANCE_DEFAULT
        )

        channel.description =
            "Notifications for new James Webb images"

        manager.createNotificationChannel(channel)

        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        val intent = Intent(
            context,
            MainActivity::class.java
        )

        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or
                PendingIntent.FLAG_IMMUTABLE
        )

        val notification =
            NotificationCompat.Builder(
                context,
                "webb_updates"
            )
                .setSmallIcon(
                    android.R.drawable.ic_menu_gallery
                )
                .setContentTitle("New Webb photograph")
                .setContentText(image.title)
                .setStyle(
                    NotificationCompat.BigTextStyle()
                        .bigText(image.title)
                )
                .setContentIntent(pendingIntent)
                .setAutoCancel(true)
                .setPriority(
                    NotificationCompat.PRIORITY_DEFAULT
                )
                .build()

        manager.notify(
            image.imageUrl.hashCode(),
            notification
        )
    }

    companion object {

        fun schedule(context: Context) {

            val constraints = Constraints.Builder()
                .setRequiredNetworkType(
                    NetworkType.CONNECTED
                )
                .build()

            val request =
                PeriodicWorkRequestBuilder<WebbWorker>(
                    1, TimeUnit.HOURS
                )
                    .setConstraints(constraints)
                    .build()

            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork(
                    "webb_periodic_update",
                    ExistingPeriodicWorkPolicy.KEEP,
                    request
                )
        }

        fun refresh(context: Context) {

            val constraints = Constraints.Builder()
                .setRequiredNetworkType(
                    NetworkType.CONNECTED
                )
                .build()

            val request =
                OneTimeWorkRequestBuilder<WebbWorker>()
                    .setConstraints(constraints)
                    .build()

            WorkManager.getInstance(context)
                .enqueueUniqueWork(
                    "webb_manual_refresh",
                    ExistingWorkPolicy.KEEP,
                    request
                )
        }
    }
}
