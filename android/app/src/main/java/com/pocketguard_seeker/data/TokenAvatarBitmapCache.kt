package com.pocketguard_seeker.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import kotlin.math.max

/**
 * Shared disk-backed circular token avatar renderer used by both the 4x2 Glance Home-Screen Widget
 * and Android Lock-Screen Drain Alert LargeIcons.
 */
object TokenAvatarBitmapCache {
    private const val ICON_DIR = "widget_icons"
    private const val DEFAULT_AVATAR_PX = 96
    private const val ICON_REFRESH_TTL_MS = 12L * 60L * 60L * 1000L
    private const val MAX_ICON_BYTES = 2 * 1024 * 1024
    private const val MOBILE_UA =
        "Mozilla/5.0 (Linux; Android 15; Seeker) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    private val fallbackPalettes = listOf(
        intArrayOf(0xFF192A2D.toInt(), 0xFF10181B.toInt(), 0xFF2E545A.toInt(), 0xFFBBD7DC.toInt()),
        intArrayOf(0xFF1E2236.toInt(), 0xFF121420.toInt(), 0xFF3E4870.toInt(), 0xFFC5CCE8.toInt()),
        intArrayOf(0xFF1A2921.toInt(), 0xFF101713.toInt(), 0xFF325441.toInt(), 0xFFBCD8C7.toInt()),
        intArrayOf(0xFF2A221A.toInt(), 0xFF16120F.toInt(), 0xFF5A4834.toInt(), 0xFFDCCBB8.toInt()),
        intArrayOf(0xFF281E2B.toInt(), 0xFF151018.toInt(), 0xFF533B5B.toInt(), 0xFFD8C2DF.toInt()),
        intArrayOf(0xFF1A242E.toInt(), 0xFF10151C.toInt(), 0xFF334A61.toInt(), 0xFFC0D3E5.toInt()),
        intArrayOf(0xFF26261B.toInt(), 0xFF141510.toInt(), 0xFF515035.toInt(), 0xFFD9D8B8.toInt()),
        intArrayOf(0xFF2B1E22.toInt(), 0xFF171113.toInt(), 0xFF5A3B44.toInt(), 0xFFE0C2CA.toInt()),
    )

    private fun iconFile(context: Context, mint: String): File {
        val dir = File(context.applicationContext.filesDir, ICON_DIR)
        if (!dir.exists()) dir.mkdirs()
        val safeKey = mint.replace(Regex("[^A-Za-z0-9]"), "").ifBlank { "token" }
        return File(dir, "$safeKey.png")
    }

    suspend fun prefetchCircularAvatar(
        context: Context,
        mint: String,
        imageUrl: String?,
        isSeekerNative: Boolean,
        forceRefresh: Boolean = false,
    ): File? = withContext(Dispatchers.IO) {
        val cleanUrl = Formatters.sanitizeImageUrl(imageUrl) ?: return@withContext null
        val outFile = iconFile(context, mint)
        val now = System.currentTimeMillis()
        val hasValidCache = outFile.exists() && outFile.length() > 128L
        val cacheFresh = hasValidCache && (now - outFile.lastModified()) < ICON_REFRESH_TTL_MS
        if (hasValidCache && (!forceRefresh || cacheFresh)) return@withContext outFile

        runCatching {
            val req = Request.Builder()
                .url(cleanUrl)
                .header("Accept", "image/avif,image/webp,image/png,image/jpeg,image/*,*/*;q=0.8")
                .header("User-Agent", MOBILE_UA)
                .build()
            val bytes = PocketGuardApi.sharedHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                val body = resp.body ?: return@runCatching null
                if (body.contentLength() > MAX_ICON_BYTES) return@runCatching null
                val raw = body.bytes()
                if (raw.isEmpty() || raw.size > MAX_ICON_BYTES) return@runCatching null
                raw
            }

            val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@runCatching null
            val circular = renderCircularTokenBitmap(decoded, isSeekerNative, DEFAULT_AVATAR_PX)
            decoded.recycle()
            val tmpFile = File(outFile.parentFile, "${outFile.name}.tmp")
            FileOutputStream(tmpFile).use { fos ->
                circular.compress(Bitmap.CompressFormat.PNG, 95, fos)
            }
            circular.recycle()
            if (outFile.exists()) outFile.delete()
            tmpFile.renameTo(outFile)
            outFile
        }.getOrNull()
    }

    suspend fun prefetchWidgetAvatars(
        context: Context,
        tokens: List<WidgetToken>,
        forceRefresh: Boolean = false,
    ) = withContext(Dispatchers.IO) {
        coroutineScope {
            tokens.take(4).map { token ->
                async {
                    prefetchCircularAvatar(
                        context = context,
                        mint = token.mint,
                        imageUrl = token.imageUrl,
                        isSeekerNative = token.isSeekerNative,
                        forceRefresh = forceRefresh,
                    )
                }
            }.awaitAll()
        }
    }

    fun loadCachedOrFallbackBitmap(
        context: Context,
        mint: String,
        symbol: String,
        isSeekerNative: Boolean,
        sizePx: Int = DEFAULT_AVATAR_PX,
    ): Bitmap {
        val file = iconFile(context, mint)
        if (file.exists() && file.length() > 128L) {
            runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()?.let { bmp ->
                return if (bmp.width == sizePx && bmp.height == sizePx) {
                    bmp
                } else {
                    Bitmap.createScaledBitmap(bmp, sizePx, sizePx, true).also {
                        if (it != bmp) bmp.recycle()
                    }
                }
            }
        }
        return renderFallbackMonogramBitmap(mint, symbol, isSeekerNative, sizePx)
    }

    suspend fun loadOrFetchCircularBitmap(
        context: Context,
        mint: String,
        symbol: String,
        imageUrl: String?,
        isSeekerNative: Boolean,
        sizePx: Int = DEFAULT_AVATAR_PX,
    ): Bitmap = withContext(Dispatchers.IO) {
        if (!imageUrl.isNullOrBlank()) {
            prefetchCircularAvatar(context, mint, imageUrl, isSeekerNative, forceRefresh = false)
        }
        loadCachedOrFallbackBitmap(context, mint, symbol, isSeekerNative, sizePx)
    }

    fun renderCircularTokenBitmap(
        source: Bitmap,
        isSeekerNative: Boolean,
        sizePx: Int = DEFAULT_AVATAR_PX,
    ): Bitmap {
        val out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val radius = sizePx / 2f

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF0E1117.toInt()
        }
        canvas.drawCircle(radius, radius, radius - 1f, bgPaint)

        val shader = BitmapShader(source, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        val scale = max(sizePx.toFloat() / source.width.coerceAtLeast(1), sizePx.toFloat() / source.height.coerceAtLeast(1))
        val dx = (sizePx - source.width * scale) * 0.5f
        val dy = (sizePx - source.height * scale) * 0.5f
        shader.setLocalMatrix(Matrix().apply {
            setScale(scale, scale)
            postTranslate(dx, dy)
        })

        val imgPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            this.shader = shader
        }
        canvas.drawCircle(radius, radius, radius - 1.5f, imgPaint)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = if (isSeekerNative) 2.5f else 1.8f
            color = if (isSeekerNative) 0xA610B981.toInt() else 0xFF2D3543.toInt()
        }
        canvas.drawCircle(radius, radius, radius - borderPaint.strokeWidth / 2f, borderPaint)
        return out
    }

    fun renderFallbackMonogramBitmap(
        mint: String,
        symbol: String,
        isSeekerNative: Boolean,
        sizePx: Int = DEFAULT_AVATAR_PX,
    ): Bitmap {
        val out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val radius = sizePx / 2f

        var hash = 2166136261L
        val seed = mint.ifBlank { symbol }
        for (ch in seed) {
            hash = (hash xor ch.code.toLong()) * 16777619L
        }
        val palette = fallbackPalettes[(abs(hash) % fallbackPalettes.size).toInt()]

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, sizePx.toFloat(), sizePx.toFloat(), palette[0], palette[1], Shader.TileMode.CLAMP)
        }
        canvas.drawCircle(radius, radius, radius - 1.2f, bgPaint)

        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = if (isSeekerNative) 2.5f else 1.8f
            color = if (isSeekerNative) 0xA610B981.toInt() else palette[2]
        }
        canvas.drawCircle(radius, radius, radius - ringPaint.strokeWidth / 2f, ringPaint)

        val label = symbol.trim().trimStart('$').take(2).uppercase().ifBlank { "?" }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette[3]
            textSize = if (label.length >= 2) sizePx * 0.34f else sizePx * 0.42f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val fm = textPaint.fontMetrics
        val baseline = radius - (fm.ascent + fm.descent) / 2f
        canvas.drawText(label, radius, baseline, textPaint)
        return out
    }
}
