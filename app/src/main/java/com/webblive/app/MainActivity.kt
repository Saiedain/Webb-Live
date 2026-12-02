package com.webblive.app

import android.Manifest
import android.app.Activity
import android.app.DownloadManager
import android.app.WallpaperManager
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.text.Html
import android.view.Gravity
import android.view.View
import android.widget.*
import coil.load
import okhttp3.OkHttpClient
import okhttp3.Request

class MainActivity : Activity() {

    private val bg = Color.parseColor("#090D18")
    private val surface = Color.parseColor("#141B2B")
    private val accent = Color.parseColor("#A9BAFF")
    private val muted = Color.parseColor("#A5AEC2")
    private val white = Color.WHITE

    private lateinit var content: LinearLayout
    private lateinit var status: TextView

    private var images = listOf<WebbImage>()
    private var currentPage = "Home"
    private var loading = false

    private val client = OkHttpClient()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.statusBarColor = bg
        window.navigationBarColor = bg

        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(
                arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                100
            )
        }

        images = WebbRepository.loadImages(this)

        buildInterface()
        WebbWorker.schedule(this)
        refreshImages()
    }

    private fun dp(value: Int): Int {
        return (value * resources.displayMetrics.density).toInt()
    }

    private fun rounded(
        color: Int,
        radius: Int = 18
    ): GradientDrawable {
        return GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radius).toFloat()
        }
    }

    private fun text(
        value: String,
        size: Float,
        color: Int = white,
        bold: Boolean = false
    ): TextView {
        return TextView(this).apply {
            text = value
            textSize = size
            setTextColor(color)

            if (bold) {
                setTypeface(null, Typeface.BOLD)
            }
        }
    }

    private fun column(): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
    }

    private fun button(
        label: String,
        action: () -> Unit
    ): TextView {
        return text(label, 14f, accent, true).apply {
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = rounded(surface, 14)
            setOnClickListener { action() }
        }
    }

    private fun space(
        parent: LinearLayout,
        height: Int
    ) {
        parent.addView(
            View(this),
            LinearLayout.LayoutParams(
                1, dp(height)
            )
        )
    }

    private fun buildInterface() {

        val root = column().apply {
            setBackgroundColor(bg)
            fitsSystemWindows = true
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(20), dp(18), dp(16), dp(12))
        }

        val brand = column()

        brand.addView(
            text("WEBB LIVE", 25f, white, true)
        )

        brand.addView(
            text("Explore the universe", 12f, muted)
        )

        header.addView(
            brand,
            LinearLayout.LayoutParams(
                0, -2, 1f
            )
        )

        header.addView(
            button("Refresh") {
                refreshImages()
            }
        )

        root.addView(header)

        status = text(
            "Connecting to ESA Webb...",
            12f,
            muted
        ).apply {
            setPadding(dp(20), dp(4), dp(20), dp(10))
        }

        root.addView(status)

        val scroll = ScrollView(this).apply {
            isFillViewport = true
        }

        content = column().apply {
            setPadding(dp(16), dp(8), dp(16), dp(24))
        }

        scroll.addView(content)

        root.addView(
            scroll,
            LinearLayout.LayoutParams(
                -1, 0, 1f
            )
        )

        val navigation = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(surface)
            setPadding(dp(4), dp(8), dp(4), dp(8))
        }

        listOf(
            "Home",
            "Gallery",
            "Widgets",
            "Saved"
        ).forEach { page ->

            val item = text(
                page, 13f, accent, true
            ).apply {
                gravity = Gravity.CENTER
                setPadding(0, dp(14), 0, dp(14))

                setOnClickListener {
                    currentPage = page
                    renderPage()
                }
            }

            navigation.addView(
                item,
                LinearLayout.LayoutParams(
                    0, -2, 1f
                )
            )
        }

        root.addView(navigation)
        setContentView(root)

        renderPage()
    }

    private fun refreshImages() {

        if (loading) return

        loading = true
        status.text = "Checking for new Webb photographs..."

        Thread {

            try {

                val fresh =
                    WebbRepository.fetchImages()

                if (fresh.isEmpty()) {
                    throw Exception("No images found in feed")
                }

                WebbRepository.saveImages(this, fresh)

                WebbWidget.updateAll(
                    this,
                    fresh.first()
                )

                runOnUiThread {
                    images = fresh
                    loading = false
                    status.text =
                        "${fresh.size} photographs available"
                    renderPage()
                }

            } catch (e: Exception) {

                runOnUiThread {
                    loading = false

                    status.text =
                        "Update failed: ${e.message}"

                    if (images.isEmpty()) {
                        renderPage()
                    }
                }
            }

        }.start()
    }

    private fun renderPage() {

        content.removeAllViews()

        when (currentPage) {

            "Home" -> showHome()

            "Gallery" -> showGallery(images)

            "Widgets" -> showWidgets()

            "Saved" -> showGallery(
                images.filter {
                    isSaved(it)
                }
            )
        }
    }

    private fun showHome() {

        content.addView(
            text(
                "LATEST RELEASE",
                12f,
                accent,
                true
            )
        )

        space(content, 12)

        if (images.isEmpty()) {

            content.addView(
                text(
                    "No photographs loaded yet.",
                    18f,
                    white,
                    true
                )
            )

            space(content, 12)

            content.addView(
                button("Try again") {
                    refreshImages()
                }
            )

            return
        }

        addImageCard(
            images.first(),
            true
        )

        space(content, 24)

        content.addView(
            text(
                "Explore the cosmos",
                22f,
                white,
                true
            )
        )

        space(content, 12)

        images.drop(1).take(10).forEach {
            addImageCard(it, false)
        }
    }

    private fun showGallery(
        list: List<WebbImage>
    ) {

        content.addView(
            text(
                currentPage,
                25f,
                white,
                true
            )
        )

        space(content, 16)

        if (list.isEmpty()) {
            content.addView(
                text(
                    "No photographs here yet.",
                    15f,
                    muted
                )
            )
        }

        list.forEach {
            addImageCard(it, false)
        }
    }

    private fun addImageCard(
        image: WebbImage,
        featured: Boolean
    ) {

        val card = column().apply {
            background = rounded(surface)
            clipToOutline = true
        }

        val photo = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            contentDescription = image.title

            load(image.imageUrl) {
                crossfade(true)
            }

            setOnClickListener {
                openImage(image)
            }
        }

        card.addView(
            photo,
            LinearLayout.LayoutParams(
                -1,
                dp(if (featured) 290 else 220)
            )
        )

        val details = column().apply {
            setPadding(
                dp(16), dp(16),
                dp(16), dp(16)
            )
        }

        details.addView(
            text(
                image.title,
                if (featured) 24f else 18f,
                white,
                true
            )
        )

        space(details, 8)

        details.addView(
            text(
                image.date,
                12f,
                muted
            )
        )

        if (featured) {

            space(details, 12)

            val description =
                Html.fromHtml(
                    image.description,
                    Html.FROM_HTML_MODE_LEGACY
                ).toString().trim()

            details.addView(
                text(
                    description,
                    14f,
                    muted
                )
            )
        }

        space(details, 12)

        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }

        val saveButton = button(
            if (isSaved(image)) "Saved" else "Save"
        ) {
            toggleSaved(image)
            renderPage()
        }

        actions.addView(
            saveButton,
            LinearLayout.LayoutParams(
                0, -2, 1f
            )
        )

        actions.addView(
            button("Download") {
                downloadImage(image)
            },
            LinearLayout.LayoutParams(
                0, -2, 1f
            )
        )

        actions.addView(
            button("Wallpaper") {
                setWallpaper(image)
            },
            LinearLayout.LayoutParams(
                0, -2, 1f
            )
        )

        details.addView(actions)

        space(details, 10)

        details.addView(
            button("Official source") {
                openUrl(image.pageUrl)
            }
        )

        card.addView(details)
        content.addView(card)

        space(content, 16)
    }

    private fun openImage(image: WebbImage) {

        val dialog = android.app.Dialog(
            this,
            android.R.style.Theme_Material_NoActionBar
        )

        val layout = column().apply {
            setBackgroundColor(Color.BLACK)
        }

        layout.addView(
            button("Close") {
                dialog.dismiss()
            }
        )

        val photo = ImageView(this).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER

            load(image.imageUrl) {
                crossfade(true)
            }
        }

        layout.addView(
            photo,
            LinearLayout.LayoutParams(
                -1, 0, 1f
            )
        )

        layout.addView(
            text(
                image.title,
                18f,
                white,
                true
            ).apply {
                gravity = Gravity.CENTER
                setPadding(
                    dp(12), dp(16),
                    dp(12), dp(16)
                )
            }
        )

        dialog.setContentView(layout)
        dialog.show()

        dialog.window?.setLayout(-1, -1)
    }

    private fun showWidgets() {

        content.addView(
            text(
                "Home screen widget",
                24f,
                white,
                true
            )
        )

        space(content, 16)

        content.addView(
            text(
                "Bring the universe to your home screen.",
                16f,
                muted
            )
        )

        space(content, 20)

        images.firstOrNull()?.let {

            val preview = ImageView(this).apply {
                scaleType =
                    ImageView.ScaleType.CENTER_CROP

                background = rounded(surface)
                clipToOutline = true

                load(it.imageUrl)
            }

            content.addView(
                preview,
                LinearLayout.LayoutParams(
                    -1, dp(220)
                )
            )
        }

        space(content, 16)

        content.addView(
            button("Add home screen widget") {

                val manager =
                    AppWidgetManager.getInstance(this)

                if (manager.isRequestPinAppWidgetSupported) {

                    manager.requestPinAppWidget(
                        ComponentName(
                            this,
                            WebbWidget::class.java
                        ),
                        null,
                        null
                    )

                } else {

                    toast(
                        "Long press your home screen, " +
                        "open Widgets and select Webb Live."
                    )
                }
            }
        )

        space(content, 16)

        content.addView(
            text(
                "Automatic updates: approximately hourly",
                14f,
                muted
            )
        )

        space(content, 12)

        content.addView(
            button("Refresh widget now") {
                WebbWorker.refresh(this)
                toast("Widget refresh requested")
            }
        )
    }

    private fun isSaved(
        image: WebbImage
    ): Boolean {

        return getSharedPreferences(
            "webb_favourites",
            MODE_PRIVATE
        ).getBoolean(
            image.imageUrl,
            false
        )
    }

    private fun toggleSaved(
        image: WebbImage
    ) {

        getSharedPreferences(
            "webb_favourites",
            MODE_PRIVATE
        ).edit()
            .putBoolean(
                image.imageUrl,
                !isSaved(image)
            )
            .apply()
    }

    private fun downloadImage(
        image: WebbImage
    ) {

        try {

            val filename = image.title
                .replace(
                    Regex("[^a-zA-Z0-9_-]"),
                    "_"
                )
                .take(80) + ".jpg"

            val request =
                DownloadManager.Request(
                    Uri.parse(image.imageUrl)
                )

            request.setTitle(image.title)

            request.setDescription(
                "Downloading Webb photograph"
            )

            request.setNotificationVisibility(
                DownloadManager.Request
                    .VISIBILITY_VISIBLE_NOTIFY_COMPLETED
            )

            request.setDestinationInExternalPublicDir(
                Environment.DIRECTORY_DOWNLOADS,
                filename
            )

            val manager =
                getSystemService(
                    Context.DOWNLOAD_SERVICE
                ) as DownloadManager

            manager.enqueue(request)

            toast("Download started")

        } catch (e: Exception) {

            toast("Download failed: ${e.message}")
        }
    }

    private fun setWallpaper(
        image: WebbImage
    ) {

        toast("Preparing wallpaper...")

        Thread {

            try {

                val request = Request.Builder()
                    .url(image.imageUrl)
                    .build()

                client.newCall(request)
                    .execute().use { response ->

                        if (!response.isSuccessful) {
                            throw Exception(
                                "Image download failed"
                            )
                        }

                        val body = response.body
                            ?: throw Exception("Empty image")

                        body.byteStream().use { stream ->

                            WallpaperManager
                                .getInstance(this)
                                .setStream(
                                    stream,
                                    null,
                                    true,
                                    WallpaperManager.FLAG_SYSTEM
                                )
                        }
                    }

                runOnUiThread {
                    toast("Wallpaper applied")
                }

            } catch (e: Exception) {

                runOnUiThread {
                    toast("Wallpaper failed: ${e.message}")
                }
            }

        }.start()
    }

    private fun openUrl(url: String) {

        try {

            startActivity(
                Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse(url)
                )
            )

        } catch (e: Exception) {

            toast("Unable to open source")
        }
    }

    private fun toast(message: String) {

        Toast.makeText(
            this,
            message,
            Toast.LENGTH_SHORT
        ).show()
    }
}
