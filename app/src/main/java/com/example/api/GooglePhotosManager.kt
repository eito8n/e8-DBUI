package com.example.api

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import coil.ImageLoader
import coil.request.CachePolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.jsoup.Jsoup

data class GooglePhotosFetchResult(
    val albumTitle: String,
    val resolvedUrl: String,
    val imageUrls: List<String>
)

/**
 * Google Photos Shared Album & Photo ImageLoader helper.
 * - Uses ApiClient.okHttpClient so HTTPS connections to Google Photos & lh3.googleusercontent.com
 *   work reliably even on legacy Android 5.1 devices (e.g. Challenge Pad 2).
 * - Configures Coil ImageLoader with allowHardware(false) + ARGB_8888 to prevent horizontal
 *   GPU texture/stride artifacts on older devices.
 */
object GooglePhotosManager {
    private const val TAG = "GooglePhotosManager"

    @Volatile
    private var sharedImageLoader: ImageLoader? = null

    fun getPhotoImageLoader(context: Context): ImageLoader {
        return sharedImageLoader ?: synchronized(this) {
            sharedImageLoader ?: ImageLoader.Builder(context.applicationContext)
                .okHttpClient(ApiClient.okHttpClient)
                .allowHardware(false)
                .bitmapConfig(Bitmap.Config.ARGB_8888)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .crossfade(true)
                .build()
                .also { sharedImageLoader = it }
        }
    }

    private val googlePhotosUrlRegex = Regex(
        """https?://(?:photos\.app\.goo\.gl|photos\.google\.com|goo\.gl/photos)/[^\s"'<>]+""",
        RegexOption.IGNORE_CASE
    )

    fun extractGooglePhotosUrl(rawText: String): String {
        val trimmed = rawText.trim()
        val match = googlePhotosUrlRegex.find(trimmed)?.value ?: trimmed
        return if (match.startsWith("http://", ignoreCase = true)) {
            "https://" + match.substring(7)
        } else {
            match
        }
    }

    fun isValidGooglePhotosUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        return trimmed.startsWith("https://photos.app.goo.gl/", ignoreCase = true) ||
            trimmed.startsWith("http://photos.app.goo.gl/", ignoreCase = true) ||
            trimmed.startsWith("https://photos.google.com/", ignoreCase = true) ||
            trimmed.startsWith("http://photos.google.com/", ignoreCase = true) ||
            trimmed.startsWith("https://goo.gl/photos/", ignoreCase = true) ||
            trimmed.startsWith("http://goo.gl/photos/", ignoreCase = true)
    }

    suspend fun fetchSharedAlbum(rawShareUrl: String): Result<GooglePhotosFetchResult> = withContext(Dispatchers.IO) {
        val trimmedUrl = rawShareUrl.trim().let {
            if (it.startsWith("http://")) it.replaceFirst("http://", "https://") else it
        }
        if (!isValidGooglePhotosUrl(trimmedUrl)) {
            return@withContext Result.failure(
                IllegalArgumentException("Googleフォトの共有リンク（https://photos.app.goo.gl/... または https://photos.google.com/...）を入力してください")
            )
        }

        try {
            val request = Request.Builder()
                .url(trimmedUrl)
                .header(
                    "User-Agent",
                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
                )
                .header("Accept-Language", "ja,en-US;q=0.9,en;q=0.8")
                .build()

            val response = ApiClient.okHttpClient.newCall(request).execute()
            val finalUrl = response.request.url.toString()
            val statusCode = response.code
            val html = response.body?.string().orEmpty()
            response.close()

            if (statusCode !in 200..299 || html.isBlank()) {
                return@withContext Result.failure(
                    Exception("共有アルバムの取得に失敗しました (HTTP $statusCode)")
                )
            }

            val doc = Jsoup.parse(html, finalUrl)
            val rawTitle = doc.selectFirst("meta[property=og:title]")?.attr("content")?.trim()
                ?: doc.title().trim()
            val albumTitle = rawTitle
                .removeSuffix(" - Google フォト")
                .removeSuffix(" - Google Photos")
                .ifBlank { "Googleフォト共有アルバム" }

            val collected = LinkedHashSet<String>()

            // 1. Primary extraction: AF_initDataCallback image entries ["https://lh3.googleusercontent.com/...", width, height]
            val arrayItemRegex = Regex(
                """\["(https://lh3\.googleusercontent\.com/[^"\\]+)",\s*(\d+),\s*(\d+)"""
            )
            arrayItemRegex.findAll(html).forEach { match ->
                val rawImgUrl = match.groupValues[1]
                val w = match.groupValues[2].toIntOrNull() ?: 0
                val h = match.groupValues[3].toIntOrNull() ?: 0
                if (w >= 250 && h >= 200 && isAlbumPhotoUrl(rawImgUrl)) {
                    collected.add(normalizeGooglePhotoUrl(rawImgUrl))
                }
            }

            // 2. Fallback extraction: /pw/ photo URLs embedded in page script
            if (collected.isEmpty()) {
                val pwRegex = Regex("""https://lh3\.googleusercontent\.com/pw/[A-Za-z0-9_\-]+""")
                pwRegex.findAll(html).forEach { match ->
                    collected.add(normalizeGooglePhotoUrl(match.value))
                }
            }

            // 3. Fallback: og:image cover photo
            if (collected.isEmpty()) {
                val ogImage = doc.selectFirst("meta[property=og:image]")?.attr("content")?.trim()
                if (!ogImage.isNullOrBlank() && ogImage.contains("googleusercontent.com")) {
                    collected.add(normalizeGooglePhotoUrl(ogImage))
                }
            }

            if (collected.isEmpty()) {
                return@withContext Result.failure(
                    Exception("アルバム内に表示可能な写真が見つかりませんでした。リンク共有が有効かご確認ください。")
                )
            }

            Result.success(
                GooglePhotosFetchResult(
                    albumTitle = albumTitle,
                    resolvedUrl = finalUrl,
                    imageUrls = collected.take(80).toList()
                )
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to fetch Google Photos shared album", e)
            Result.failure(Exception("Googleフォトとの通信に失敗しました: ${e.localizedMessage ?: "接続エラー"}"))
        }
    }

    private fun isAlbumPhotoUrl(url: String): Boolean {
        if (url.contains("/a/") || url.contains("/a-/") || url.contains("/ogw/") || url.contains("=s32") || url.contains("=s64")) {
            return false
        }
        return url.contains("/pw/") || url.substringAfter("lh3.googleusercontent.com/").length >= 28
    }

    private fun normalizeGooglePhotoUrl(rawUrl: String): String {
        val base = rawUrl.substringBefore("=")
        return "$base=w1280-h800-no"
    }
}
