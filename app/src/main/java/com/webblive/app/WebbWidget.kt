package com.webblive.app

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.widget.RemoteViews
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

class WebbWidget : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        manager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        WebbWorker.schedule(context)
        WebbWorker.refresh(context)
    }

    override fun onEnabled(context: Context) {
        WebbWorker.schedule(context)
        WebbWorker.refresh(context)
    }

    companion object {

        private val client = OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()

        fun updateAll(
            context: Context,
            image: WebbImage
        ) {
            val manager =
                AppWidgetManager.getInstance(context)

            val ids = manager.getAppWidgetIds(
                ComponentName(
                    context,
                    WebbWidget::class.java
                )
            )

            if (ids.isEmpty()) return

            val bitmap = downloadBitmap(image.imageUrl)

            for (id in ids) {

                val views = RemoteViews(
                    context.packageName,
                    R.layout.webb_widget
                )

                views.setTextViewText(
                    R.id.widget_title,
                    image.title
                )

                views.setTextViewText(
                    R.id.widget_status,
                    "ESA / NASA / CSA • Webb"
                )

                if (bitmap != null) {
                    views.setImageViewBitmap(
                        R.id.widget_image,
                        bitmap
                    )
                }

                val intent = Intent(
                    context,
                    MainActivity::class.java
                )

                val pendingIntent =
                    PendingIntent.getActivity(
                        context,
                        id,
                        intent,
                        PendingIntent.FLAG_UPDATE_CURRENT or
                            PendingIntent.FLAG_IMMUTABLE
                    )

                views.setOnClickPendingIntent(
                    R.id.widget_image,
                    pendingIntent
                )

                views.setOnClickPendingIntent(
                    R.id.widget_title,
                    pendingIntent
                )

                manager.updateAppWidget(id, views)
            }
        }

        private fun downloadBitmap(
            url: String
        ): Bitmap? {

            return try {

                val request = Request.Builder()
                    .url(url)
                    .build()

                client.newCall(request)
                    .execute().use { response ->

                        if (!response.isSuccessful)
                            return null

                        val bytes = response.body
                            ?.bytes() ?: return null

                        val bounds =
                            BitmapFactory.Options().apply {
                                inJustDecodeBounds = true
                            }

                        BitmapFactory.decodeByteArray(
                            bytes, 0, bytes.size, bounds
                        )

                        var sample = 1

                        while (
                            bounds.outWidth / sample > 1000 ||
                            bounds.outHeight / sample > 1000
                        ) {
                            sample *= 2
                        }

                        val options =
                            BitmapFactory.Options().apply {
                                inSampleSize = sample
                            }

                        BitmapFactory.decodeByteArray(
                            bytes, 0, bytes.size, options
                        )
                    }

            } catch (e: Exception) {
                null
            }
        }
    }
}
