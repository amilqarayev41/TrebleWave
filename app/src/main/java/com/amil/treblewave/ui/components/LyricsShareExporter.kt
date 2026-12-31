package com.amil.treblewave.ui.components

import android.app.Activity
import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.drawable.DrawableCompat
import com.amil.treblewave.R
import com.amil.treblewave.domain.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class AlbumSharePayload(
    val albumId: String,
    val title: String,
    val artistName: String,
    val metadataLine: String? = null,
    val thumbnailUrl: String? = null
)

data class ArtistSharePayload(
    val artistId: String,
    val name: String,
    val subtitle: String? = null,
    val imageUrl: String? = null,
    val logoUrl: String? = null
)

internal const val MAX_LYRICS_SHARE_LINES = 5

internal const val STORY_EXPORT_WIDTH = 1080
internal const val STORY_EXPORT_HEIGHT = 1920
internal const val STORY_REF_WIDTH_DP = 360f

private const val INSTAGRAM_PACKAGE = "com.instagram.android"
private const val INSTAGRAM_STORY_ACTION = "com.instagram.share.ADD_TO_STORY"
private const val SHARED_LYRICS_CACHE_SUBDIR = "shared_lyrics"

private val CREDIT_LINE_PREFIXES = listOf(
    "lyrics provided by",
    "lyrics by",
    "source:",
    "synced by",
    "sync by",
    "writer:",
    "writers:",
    "writer(s):",
    "written by",
    "composer:",
    "composed by",
    "produced by",
    "powered by",
    "licensed by",
    "copyright",
    "©",
    "all rights reserved",
    "musixmatch",
    "lrclib",
    "lyricfind",
    "genius"
)

private val NON_LYRIC_EXACT_TOKENS = setOf(
    "♪", "♫", "♬", "♩", "🎵", "🎶", "...", "…", "•", "• • •", "-", "—", "–",
    "instrumental", "[instrumental]", "(instrumental)",
    "[music]", "(music)", "[interlude]", "(interlude)"
)

private val SECTION_TAG_ONLY_REGEX = Regex(
    """^[\[\(]\s*(?:intro|outro|verse|chorus|pre-chorus|post-chorus|bridge|hook|refrain|interlude|instrumental|solo|break|breakdown|skit|spoken|beat\s+drop|music|guitar\s+solo)(?:\s*\d+)?(?:\s*[:\-].*)?\s*[\]\)]$""",
    RegexOption.IGNORE_CASE
)

/**
 * Filters out empty, musical-note/instrumental placeholder, and credit/metadata lines
 * so only genuine lyric lines can be selected and shared.
 */
internal fun isShareableLyricLine(rawText: String?): Boolean {
    val trimmed = rawText?.trim().orEmpty()
    if (trimmed.isEmpty()) return false
    val lower = trimmed.lowercase()
    if (lower in NON_LYRIC_EXACT_TOKENS) return false
    if (SECTION_TAG_ONLY_REGEX.matches(trimmed)) return false
    if (CREDIT_LINE_PREFIXES.any { lower.startsWith(it) }) return false
    // Must contain at least one letter or digit (exclude pure symbol/divider lines)
    return trimmed.any { it.isLetterOrDigit() }
}

internal data class LyricShareTypography(
    val fontSizeSp: Float,
    val lineHeightSp: Float,
    val lineGapDp: Float
)

/**
 * Computes balanced lyrics typography on the 360×640 reference grid so 1–5 selected lines
 * always look impactful and stay comfortably inside Instagram Story top/bottom safe zones.
 */
internal fun computeLyricShareTypography(lines: List<String>): LyricShareTypography {
    val lineCount = lines.size
    val totalChars = lines.sumOf { it.length }
    val longestLine = lines.maxOfOrNull { it.length } ?: 0
    return when {
        lineCount <= 2 && totalChars <= 68 && longestLine <= 42 -> LyricShareTypography(
            fontSizeSp = 22.5f,
            lineHeightSp = 28.5f,
            lineGapDp = 10f
        )
        lineCount <= 3 && totalChars <= 125 && longestLine <= 52 -> LyricShareTypography(
            fontSizeSp = 20.0f,
            lineHeightSp = 25.5f,
            lineGapDp = 9f
        )
        lineCount <= 4 && totalChars <= 190 && longestLine <= 60 -> LyricShareTypography(
            fontSizeSp = 17.8f,
            lineHeightSp = 22.8f,
            lineGapDp = 8f
        )
        totalChars <= 265 && longestLine <= 72 -> LyricShareTypography(
            fontSizeSp = 15.8f,
            lineHeightSp = 20.4f,
            lineGapDp = 7f
        )
        totalChars <= 340 && longestLine <= 92 -> LyricShareTypography(
            fontSizeSp = 14.2f,
            lineHeightSp = 18.4f,
            lineGapDp = 6f
        )
        else -> LyricShareTypography(
            fontSizeSp = 12.8f,
            lineHeightSp = 16.6f,
            lineGapDp = 5f
        )
    }
}

/**
 * Guarantees a non-hardware `ARGB_8888` software bitmap so Canvas rendering & PNG export
 * never throw a hardware-bitmap exception or output a blank cover.
 */
internal fun ensureSoftwareBitmap(bitmap: Bitmap?): Bitmap? {
    if (bitmap == null || bitmap.isRecycled) return null
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && bitmap.config == Bitmap.Config.HARDWARE) {
        runCatching { bitmap.copy(Bitmap.Config.ARGB_8888, false) }.getOrNull()
    } else {
        bitmap
    }
}

internal val SHARE_CARD_FILL_COLOR = Color(0x80000000)
internal val SHARE_CARD_STROKE_COLOR = Color(0x80FFFFFF)
internal val SHARE_CARD_BRAND_COLOR = Color(0xFF808080)
internal val SHARE_CARD_ARTIST_COLOR = Color(0xFFB3B3B3)
internal val SHARE_CARD_DIVIDER_COLOR = Color(0x59FFFFFF)

/**
 * Returns the exact requested `#80000000` translucent dark fill color for both
 * Song Share and Lyrics Share cards.
 */
internal fun computeShareCardSurfaceColor(artworkBitmap: Bitmap?): Color = SHARE_CARD_FILL_COLOR

/**
 * Builds a silky-smooth 9:16 blurred Story backdrop from [artworkBitmap]:
 * - Center-crops & zooms the cover ~1.65x into 9:16 proportions
 * - Applies a 4-pass separable box blur (smooth Gaussian approximation) on a low-res working grid
 * - Applies gentle saturation & adaptive bright-cover luminance damping
 * - Upscales smoothly to [outWidth]×[outHeight], overlays a subtle dark vertical scrim,
 *   and injects fine triangular-PDF dithering noise to eliminate horizontal gradient banding.
 */
internal fun buildBlurredStoryBackdropBitmap(
    artworkBitmap: Bitmap?,
    outWidth: Int,
    outHeight: Int
): Bitmap {
    val w = outWidth.coerceAtLeast(180)
    val h = outHeight.coerceAtLeast(320)
    val safeSource = ensureSoftwareBitmap(artworkBitmap)

    val outBitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(outBitmap)

    if (safeSource != null && safeSource.width > 0 && safeSource.height > 0) {
        val workW = 144
        val workH = 256
        val workBmp = Bitmap.createBitmap(workW, workH, Bitmap.Config.ARGB_8888)
        val workCanvas = Canvas(workBmp)

        // Zoom ~1.65x over cover-fit so atmospheric tones fill the entire 9:16 Story canvas smoothly
        val srcW = safeSource.width.toFloat()
        val srcH = safeSource.height.toFloat()
        val coverScale = max(workW / srcW, workH / srcH) * 1.65f
        val drawW = srcW * coverScale
        val drawH = srcH * coverScale
        val dx = (workW - drawW) * 0.5f
        val dy = (workH - drawH) * 0.5f

        val luminance = computeBitmapLuminance(safeSource)
        val brightnessScale = (0.92f - (luminance - 0.34f).coerceAtLeast(0f) * 0.44f)
            .coerceIn(0.56f, 0.92f)
        val satMatrix = ColorMatrix().apply { setSaturation(1.22f) }
        val brightMatrix = ColorMatrix(
            floatArrayOf(
                brightnessScale, 0f, 0f, 0f, 0f,
                0f, brightnessScale, 0f, 0f, 0f,
                0f, 0f, brightnessScale, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
            )
        )
        satMatrix.postConcat(brightMatrix)

        val srcPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(satMatrix)
        }
        val drawMatrix = Matrix().apply {
            postScale(coverScale, coverScale)
            postTranslate(dx, dy)
        }
        workCanvas.drawBitmap(safeSource, drawMatrix, srcPaint)

        // 4-pass separable box blur produces a clean, wide Gaussian-like falloff without artifacts
        val pixels = IntArray(workW * workH)
        val scratch = IntArray(workW * workH)
        workBmp.getPixels(pixels, 0, workW, 0, 0, workW, workH)
        repeat(4) {
            storyBoxBlurH(pixels, scratch, workW, workH, radius = 14)
            storyBoxBlurV(scratch, pixels, workW, workH, radius = 14)
        }
        workBmp.setPixels(pixels, 0, workW, 0, 0, workW, workH)

        val upscalePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(workBmp, null, Rect(0, 0, w, h), upscalePaint)
        workBmp.recycle()

        // Subtle dark scrim tuned to cover brightness so white text & frosted card always breathe
        val extraBrightDim = ((luminance - 0.40f).coerceAtLeast(0f) * 0.24f).coerceIn(0f, 0.16f)
        val scrimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, 0f, h.toFloat(),
                intArrayOf(
                    android.graphics.Color.argb(((0.22f + extraBrightDim) * 255).roundToInt(), 0, 0, 0),
                    android.graphics.Color.argb(((0.28f + extraBrightDim) * 255).roundToInt(), 0, 0, 0),
                    android.graphics.Color.argb(((0.38f + extraBrightDim) * 255).roundToInt(), 0, 0, 0)
                ),
                floatArrayOf(0f, 0.50f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), scrimPaint)
    } else {
        // Fallback atmospheric dark gradient when track has no album cover
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, w * 0.35f, h.toFloat(),
                intArrayOf(
                    0xFF282A38.toInt(),
                    0xFF161720.toInt(),
                    0xFF0C0C12.toInt()
                ),
                floatArrayOf(0f, 0.52f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bgPaint)
    }

    // Apply subtle triangular-PDF dithering noise directly to the backdrop to prevent color banding
    applySubtleDitheringNoise(outBitmap)
    return outBitmap
}

private fun storyBoxBlurH(src: IntArray, dst: IntArray, w: Int, h: Int, radius: Int) {
    val div = radius * 2 + 1
    for (y in 0 until h) {
        val row = y * w
        var rSum = 0
        var gSum = 0
        var bSum = 0
        for (i in -radius..radius) {
            val p = src[row + i.coerceIn(0, w - 1)]
            rSum += (p shr 16) and 0xFF
            gSum += (p shr 8) and 0xFF
            bSum += p and 0xFF
        }
        for (x in 0 until w) {
            dst[row + x] = (0xFF shl 24) or ((rSum / div) shl 16) or ((gSum / div) shl 8) or (bSum / div)
            val pOut = src[row + (x - radius).coerceIn(0, w - 1)]
            val pIn = src[row + (x + radius + 1).coerceIn(0, w - 1)]
            rSum += ((pIn shr 16) and 0xFF) - ((pOut shr 16) and 0xFF)
            gSum += ((pIn shr 8) and 0xFF) - ((pOut shr 8) and 0xFF)
            bSum += (pIn and 0xFF) - (pOut and 0xFF)
        }
    }
}

private fun storyBoxBlurV(src: IntArray, dst: IntArray, w: Int, h: Int, radius: Int) {
    val div = radius * 2 + 1
    for (x in 0 until w) {
        var rSum = 0
        var gSum = 0
        var bSum = 0
        for (i in -radius..radius) {
            val p = src[i.coerceIn(0, h - 1) * w + x]
            rSum += (p shr 16) and 0xFF
            gSum += (p shr 8) and 0xFF
            bSum += p and 0xFF
        }
        for (y in 0 until h) {
            dst[y * w + x] = (0xFF shl 24) or ((rSum / div) shl 16) or ((gSum / div) shl 8) or (bSum / div)
            val pOut = src[(y - radius).coerceIn(0, h - 1) * w + x]
            val pIn = src[(y + radius + 1).coerceIn(0, h - 1) * w + x]
            rSum += ((pIn shr 16) and 0xFF) - ((pOut shr 16) and 0xFF)
            gSum += ((pIn shr 8) and 0xFF) - ((pOut shr 8) and 0xFF)
            bSum += (pIn and 0xFF) - (pOut and 0xFF)
        }
    }
}

/**
 * Adds fine deterministic pseudo-random triangular dithering (`-3..+3` per channel)
 * to eliminate 8-bit gradient banding on heavily blurred high-contrast album artwork.
 */
private fun applySubtleDitheringNoise(bitmap: Bitmap) {
    val w = bitmap.width
    val h = bitmap.height
    val row = IntArray(w)
    var seed = 0x517CC1B7
    for (y in 0 until h) {
        bitmap.getPixels(row, 0, w, 0, y, w, 1)
        for (x in 0 until w) {
            seed = seed xor (seed shl 13)
            seed = seed xor (seed ushr 17)
            seed = seed xor (seed shl 5)
            // Triangular PDF in [-3, +3]: natural film-like micro-dither invisible at viewing distance
            val n1 = (seed and 0x03)
            val n2 = ((seed ushr 2) and 0x03)
            val delta = n1 - n2
            if (delta != 0) {
                val p = row[x]
                val r = (((p shr 16) and 0xFF) + delta).coerceIn(0, 255)
                val g = (((p shr 8) and 0xFF) + delta).coerceIn(0, 255)
                val b = ((p and 0xFF) + delta).coerceIn(0, 255)
                row[x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        bitmap.setPixels(row, 0, w, 0, y, w, 1)
    }
}

/**
 * Renders the full-resolution `1080 × 1920` px Story card PNG matching [LyricsShareCard]
 * pixel-for-pixel (using software `ARGB_8888` bitmaps and Inter fonts so covers never fail
 * or clip on any Android API 26–35+ device).
 */
internal fun renderLyricsShareStoryBitmap(
    context: Context,
    track: Track,
    selectedLines: List<String>,
    artworkBitmap: Bitmap?,
    prebuiltBackdrop: Bitmap? = null
): Bitmap {
    val outW = STORY_EXPORT_WIDTH
    val outH = STORY_EXPORT_HEIGHT
    val scale = outW / STORY_REF_WIDTH_DP // Exact 3.0f multiplier from 360dp -> 1080px

    val safeArtwork = ensureSoftwareBitmap(artworkBitmap)
    val outBitmap = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(outBitmap)

    // 1. Blurred & dithered 9:16 Story backdrop
    val ownedBackdrop: Bitmap?
    val backdrop = if (prebuiltBackdrop != null &&
        !prebuiltBackdrop.isRecycled &&
        prebuiltBackdrop.width == outW &&
        prebuiltBackdrop.height == outH
    ) {
        ownedBackdrop = null
        prebuiltBackdrop
    } else {
        buildBlurredStoryBackdropBitmap(safeArtwork, outW, outH).also { ownedBackdrop = it }
    }
    canvas.drawBitmap(backdrop, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
    ownedBackdrop?.recycle()

    // 2. Load Inter font families cleanly (fallback to sans-serif if unavailable)
    val interBold = runCatching { ResourcesCompat.getFont(context, R.font.inter_bold) }.getOrNull()
        ?: Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    val interSemiBold = runCatching { ResourcesCompat.getFont(context, R.font.inter_semibold) }.getOrNull()
        ?: Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    val interMedium = runCatching { ResourcesCompat.getFont(context, R.font.inter_medium) }.getOrNull()
        ?: Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)

    // 3. Card layout constants (exact 3x scale of LyricsShareCard 360×640 reference coordinates)
    val cardWidth = outW * 0.88f
    val cardLeft = (outW - cardWidth) * 0.5f
    val cardPadH = 20f * scale
    val cardPadV = 22f * scale
    val cardRadius = 22f * scale
    val contentWidth = (cardWidth - cardPadH * 2f).roundToInt().coerceAtLeast(1)

    val brandIconSize = 18f * scale
    val brandGap = 8f * scale
    val brandTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = interSemiBold
        textSize = 13.5f * scale
        letterSpacing = 0.01f
        color = SHARE_CARD_BRAND_COLOR.toArgb()
    }
    val headerHeight = max(brandIconSize, brandTextPaint.fontMetrics.let { it.descent - it.ascent })
    val headerBottomGap = 20f * scale

    // Divider geometry
    val dividerTopGap = 22f * scale
    val dividerThickness = 1f * scale
    val dividerBottomGap = 18f * scale

    // Track metadata footer geometry (static maxLines = 2, no marquee)
    val thumbSize = 46f * scale
    val thumbCorner = 10f * scale
    val footerGap = 12f * scale
    val metaTextWidth = (contentWidth - thumbSize - footerGap).roundToInt().coerceAtLeast(1)

    val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = interBold
        textSize = 15f * scale
        letterSpacing = -0.01f
        color = android.graphics.Color.WHITE
    }
    val artistPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = interMedium
        textSize = 13f * scale
        color = SHARE_CARD_ARTIST_COLOR.toArgb()
    }

    val titleLayout = StaticLayout.Builder
        .obtain(track.title, 0, track.title.length, titlePaint, metaTextWidth)
        .setAlignment(Layout.Alignment.ALIGN_NORMAL)
        .setLineSpacing(0f, 1.15f)
        .setIncludePad(false)
        .setMaxLines(1)
        .setEllipsize(TextUtils.TruncateAt.END)
        .build()

    val cleanArtist = track.cleanArtist
    val artistLayout = StaticLayout.Builder
        .obtain(cleanArtist, 0, cleanArtist.length, artistPaint, metaTextWidth)
        .setAlignment(Layout.Alignment.ALIGN_NORMAL)
        .setLineSpacing(0f, 1.15f)
        .setIncludePad(false)
        .setMaxLines(1)
        .setEllipsize(TextUtils.TruncateAt.END)
        .build()

    val metaGap = 2.5f * scale
    val metaBlockHeight = titleLayout.height + metaGap + artistLayout.height
    val footerHeight = max(thumbSize, metaBlockHeight)

    // Measure lyrics body with safe-zone height budget (guarantees >= 290px clearance top & bottom)
    val nonLyricsCardHeight = cardPadV * 2f + headerHeight + headerBottomGap +
        dividerTopGap + dividerThickness + dividerBottomGap + footerHeight
    val maxSafeCardHeight = outH - 2f * (98f * scale) // >= 294px safe clearance on both top & bottom
    val maxLyricsBudget = (maxSafeCardHeight - nonLyricsCardHeight).coerceAtLeast(240f)

    val baseTypo = computeLyricShareTypography(selectedLines)
    var shrinkFactor = 1.0f
    var lyricLayouts: List<StaticLayout>
    var lyricGapPx: Float
    var totalLyricsHeight: Float

    while (true) {
        val lyricPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = interBold
            textSize = baseTypo.fontSizeSp * scale * shrinkFactor
            letterSpacing = -0.015f
            color = android.graphics.Color.WHITE
        }
        val lineSpacingMultiplier = (baseTypo.lineHeightSp / baseTypo.fontSizeSp).coerceIn(1.18f, 1.34f)
        lyricGapPx = baseTypo.lineGapDp * scale * shrinkFactor
        lyricLayouts = selectedLines.map { line ->
            StaticLayout.Builder
                .obtain(line, 0, line.length, lyricPaint, contentWidth)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(0f, lineSpacingMultiplier)
                .setIncludePad(false)
                .build()
        }
        totalLyricsHeight = lyricLayouts.sumOf { it.height }.toFloat() +
            (lyricLayouts.size - 1).coerceAtLeast(0) * lyricGapPx
        if (totalLyricsHeight <= maxLyricsBudget || shrinkFactor <= 0.68f) {
            break
        }
        shrinkFactor -= 0.06f
    }

    val cardHeight = nonLyricsCardHeight + totalLyricsHeight
    val safeMarginY = 92f * scale
    val maxCardTop = (outH - cardHeight - safeMarginY).coerceAtLeast(safeMarginY)
    val cardTop = ((outH - cardHeight) * 0.5f).coerceIn(safeMarginY, maxCardTop)
    val cardRect = RectF(cardLeft, cardTop, cardLeft + cardWidth, cardTop + cardHeight)

    // 4. Soft ambient drop shadow beneath the unified card
    val shadowRect = RectF(
        cardRect.left,
        cardRect.top + 10f * scale,
        cardRect.right,
        cardRect.bottom + 10f * scale
    )
    val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.argb(115, 0, 0, 0)
        maskFilter = BlurMaskFilter(24f * scale, BlurMaskFilter.Blur.NORMAL)
    }
    canvas.drawRoundRect(shadowRect, cardRadius, cardRadius, shadowPaint)

    // 5. Unified `#80000000` dark translucent card
    val cardFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = SHARE_CARD_FILL_COLOR.toArgb()
    }
    canvas.drawRoundRect(cardRect, cardRadius, cardRadius, cardFillPaint)

    // 6. Crisp thin 1.dp (3px) `#80FFFFFF` border stroke
    val borderStroke = 1f * scale
    val borderRect = RectF(
        cardRect.left + borderStroke * 0.5f,
        cardRect.top + borderStroke * 0.5f,
        cardRect.right - borderStroke * 0.5f,
        cardRect.bottom - borderStroke * 0.5f
    )
    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = borderStroke
        color = SHARE_CARD_STROKE_COLOR.toArgb()
    }
    canvas.drawRoundRect(borderRect, cardRadius, cardRadius, borderPaint)

    // 7. Header: TrebleWave wave icon + "TrebleWave" at top-left in `#808080`
    val contentLeft = cardRect.left + cardPadH
    var cursorY = cardRect.top + cardPadV

    val headerCenterY = cursorY + headerHeight * 0.5f
    val brandIconDrawable = ContextCompat.getDrawable(context, R.drawable.ic_music_note)?.mutate()
    if (brandIconDrawable != null) {
        DrawableCompat.setTint(brandIconDrawable, SHARE_CARD_BRAND_COLOR.toArgb())
        val iconLeft = contentLeft.roundToInt()
        val iconTop = (headerCenterY - brandIconSize * 0.5f).roundToInt()
        brandIconDrawable.setBounds(
            iconLeft,
            iconTop,
            (contentLeft + brandIconSize).roundToInt(),
            (headerCenterY + brandIconSize * 0.5f).roundToInt()
        )
        brandIconDrawable.draw(canvas)
    }
    val fm = brandTextPaint.fontMetrics
    val brandBaselineY = headerCenterY - (fm.ascent + fm.descent) * 0.5f
    canvas.drawText("TrebleWave", contentLeft + brandIconSize + brandGap, brandBaselineY, brandTextPaint)
    cursorY += headerHeight + headerBottomGap

    // 8. Lyrics body (left-aligned, bold pure white)
    lyricLayouts.forEachIndexed { idx, layout ->
        canvas.save()
        canvas.translate(contentLeft, cursorY)
        layout.draw(canvas)
        canvas.restore()
        cursorY += layout.height
        if (idx < lyricLayouts.lastIndex) {
            cursorY += lyricGapPx
        }
    }

    // 9. Clean 1.dp (3px) horizontal divider
    cursorY += dividerTopGap
    val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = SHARE_CARD_DIVIDER_COLOR.toArgb()
        style = Paint.Style.FILL
    }
    canvas.drawRect(
        contentLeft,
        cursorY,
        contentLeft + contentWidth,
        cursorY + dividerThickness,
        dividerPaint
    )
    cursorY += dividerThickness + dividerBottomGap

    // 10. Track metadata footer (rounded square thumbnail + static title & artist, clean right side)
    val footerCenterY = cursorY + footerHeight * 0.5f
    val thumbTop = footerCenterY - thumbSize * 0.5f
    val thumbRect = RectF(contentLeft, thumbTop, contentLeft + thumbSize, thumbTop + thumbSize)

    if (safeArtwork != null && safeArtwork.width > 0 && safeArtwork.height > 0) {
        val shader = BitmapShader(safeArtwork, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        val srcW = safeArtwork.width.toFloat()
        val srcH = safeArtwork.height.toFloat()
        val thumbScale = max(thumbSize / srcW, thumbSize / srcH)
        val offsetX = thumbRect.left + (thumbSize - srcW * thumbScale) * 0.5f
        val offsetY = thumbRect.top + (thumbSize - srcH * thumbScale) * 0.5f
        val shaderMatrix = Matrix().apply {
            setScale(thumbScale, thumbScale)
            postTranslate(offsetX, offsetY)
        }
        shader.setLocalMatrix(shaderMatrix)
        val thumbPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            this.shader = shader
        }
        canvas.drawRoundRect(thumbRect, thumbCorner, thumbCorner, thumbPaint)
    } else {
        val fallbackBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb(255, 38, 38, 46)
        }
        canvas.drawRoundRect(thumbRect, thumbCorner, thumbCorner, fallbackBg)
        val noteDrawable = ContextCompat.getDrawable(context, R.drawable.ic_music_note)?.mutate()
        if (noteDrawable != null) {
            DrawableCompat.setTint(noteDrawable, Color.White.copy(alpha = 0.65f).toArgb())
            val pad = (thumbSize * 0.25f).roundToInt()
            noteDrawable.setBounds(
                thumbRect.left.roundToInt() + pad,
                thumbRect.top.roundToInt() + pad,
                thumbRect.right.roundToInt() - pad,
                thumbRect.bottom.roundToInt() - pad
            )
            noteDrawable.draw(canvas)
        }
    }
    // Crisp micro-rim around artwork thumbnail so dark covers never dissolve into the card
    val thumbRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 0.6f * scale
        color = Color.White.copy(alpha = 0.12f).toArgb()
    }
    canvas.drawRoundRect(thumbRect, thumbCorner, thumbCorner, thumbRimPaint)

    val textColLeft = contentLeft + thumbSize + footerGap
    val textColTop = footerCenterY - metaBlockHeight * 0.5f
    canvas.save()
    canvas.translate(textColLeft, textColTop)
    titleLayout.draw(canvas)
    canvas.translate(0f, titleLayout.height + metaGap)
    artistLayout.draw(canvas)
    canvas.restore()

    return outBitmap
}

/**
 * Renders ONLY the translucent Song Share card (with soft outer drop shadow) on a transparent
 * `ARGB_8888` canvas tightly cropped to the card bounds, ready to be passed as an interactive
 * movable & pinch-resizable sticker overlay (`interactive_asset_uri`) in Instagram Stories,
 * or composited onto a 9:16 backdrop for Save/System Share.
 */
internal fun renderSongShareCardStickerBitmap(
    context: Context,
    track: Track,
    artworkBitmap: Bitmap?
): Bitmap {
    val outW = STORY_EXPORT_WIDTH
    val scale = outW / STORY_REF_WIDTH_DP // 3.0f
    val safeArtwork = ensureSoftwareBitmap(artworkBitmap)

    val interBold = runCatching { ResourcesCompat.getFont(context, R.font.inter_bold) }.getOrNull()
        ?: Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    val interSemiBold = runCatching { ResourcesCompat.getFont(context, R.font.inter_semibold) }.getOrNull()
        ?: Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    val interRegular = runCatching { ResourcesCompat.getFont(context, R.font.inter_regular) }.getOrNull()
        ?: Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)

    val cardWidth = outW * 0.88f
    val cardPadH = 20f * scale
    val cardPadTop = 20f * scale
    val cardPadBottom = 24f * scale
    val cardRadius = 22f * scale
    val contentWidth = (cardWidth - cardPadH * 2f).roundToInt().coerceAtLeast(1)

    val brandIconSize = 18f * scale
    val brandGap = 8f * scale
    val brandTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = interSemiBold
        textSize = 13.5f * scale
        letterSpacing = 0.01f
        color = SHARE_CARD_BRAND_COLOR.toArgb()
    }
    val headerHeight = max(brandIconSize, brandTextPaint.fontMetrics.let { it.descent - it.ascent })
    val headerToArtGap = 18f * scale
    val artSize = contentWidth.toFloat()
    val artCorner = 12f * scale
    val artToTitleGap = 20f * scale

    val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = interBold
        textSize = 22f * scale
        letterSpacing = -0.015f
        color = android.graphics.Color.WHITE
    }
    val artistPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = interRegular
        textSize = 16.5f * scale
        color = SHARE_CARD_ARTIST_COLOR.toArgb()
    }

    val titleLayout = StaticLayout.Builder
        .obtain(track.title, 0, track.title.length, titlePaint, contentWidth)
        .setAlignment(Layout.Alignment.ALIGN_NORMAL)
        .setLineSpacing(0f, 1.16f)
        .setIncludePad(false)
        .setMaxLines(1)
        .setEllipsize(TextUtils.TruncateAt.END)
        .build()

    val cleanArtist = track.cleanArtist
    val artistLayout = StaticLayout.Builder
        .obtain(cleanArtist, 0, cleanArtist.length, artistPaint, contentWidth)
        .setAlignment(Layout.Alignment.ALIGN_NORMAL)
        .setLineSpacing(0f, 1.18f)
        .setIncludePad(false)
        .setMaxLines(1)
        .setEllipsize(TextUtils.TruncateAt.END)
        .build()

    val titleToArtistGap = 4f * scale
    val cardHeight = cardPadTop + headerHeight + headerToArtGap + artSize + artToTitleGap +
        titleLayout.height + titleToArtistGap + artistLayout.height + cardPadBottom

    val shadowPadX = 28f * scale
    val shadowPadTop = 20f * scale
    val shadowPadBottom = 38f * scale
    val stickerW = (cardWidth + shadowPadX * 2f).roundToInt().coerceAtLeast(1)
    val stickerH = (cardHeight + shadowPadTop + shadowPadBottom).roundToInt().coerceAtLeast(1)

    val stickerBitmap = Bitmap.createBitmap(stickerW, stickerH, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(stickerBitmap)
    val cardRect = RectF(shadowPadX, shadowPadTop, shadowPadX + cardWidth, shadowPadTop + cardHeight)

    // Soft outer drop shadow (OUTER preserves crisp #80000000 translucency inside the card)
    val shadowRect = RectF(
        cardRect.left,
        cardRect.top + 8f * scale,
        cardRect.right,
        cardRect.bottom + 8f * scale
    )
    val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.argb(120, 0, 0, 0)
        maskFilter = BlurMaskFilter(22f * scale, BlurMaskFilter.Blur.OUTER)
    }
    canvas.drawRoundRect(shadowRect, cardRadius, cardRadius, shadowPaint)

    val cardFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = SHARE_CARD_FILL_COLOR.toArgb()
    }
    canvas.drawRoundRect(cardRect, cardRadius, cardRadius, cardFillPaint)

    val borderStroke = 1f * scale
    val borderRect = RectF(
        cardRect.left + borderStroke * 0.5f,
        cardRect.top + borderStroke * 0.5f,
        cardRect.right - borderStroke * 0.5f,
        cardRect.bottom - borderStroke * 0.5f
    )
    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = borderStroke
        color = SHARE_CARD_STROKE_COLOR.toArgb()
    }
    canvas.drawRoundRect(borderRect, cardRadius, cardRadius, borderPaint)

    val contentLeft = cardRect.left + cardPadH
    var cursorY = cardRect.top + cardPadTop
    val headerCenterY = cursorY + headerHeight * 0.5f
    val brandIconDrawable = ContextCompat.getDrawable(context, R.drawable.ic_music_note)?.mutate()
    if (brandIconDrawable != null) {
        DrawableCompat.setTint(brandIconDrawable, SHARE_CARD_BRAND_COLOR.toArgb())
        brandIconDrawable.setBounds(
            contentLeft.roundToInt(),
            (headerCenterY - brandIconSize * 0.5f).roundToInt(),
            (contentLeft + brandIconSize).roundToInt(),
            (headerCenterY + brandIconSize * 0.5f).roundToInt()
        )
        brandIconDrawable.draw(canvas)
    }
    val fm = brandTextPaint.fontMetrics
    val brandBaselineY = headerCenterY - (fm.ascent + fm.descent) * 0.5f
    canvas.drawText("TrebleWave", contentLeft + brandIconSize + brandGap, brandBaselineY, brandTextPaint)
    cursorY += headerHeight + headerToArtGap

    val artRect = RectF(contentLeft, cursorY, contentLeft + artSize, cursorY + artSize)
    if (safeArtwork != null && safeArtwork.width > 0 && safeArtwork.height > 0) {
        val shader = BitmapShader(safeArtwork, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        val srcW = safeArtwork.width.toFloat()
        val srcH = safeArtwork.height.toFloat()
        val artScale = max(artSize / srcW, artSize / srcH)
        val offsetX = artRect.left + (artSize - srcW * artScale) * 0.5f
        val offsetY = artRect.top + (artSize - srcH * artScale) * 0.5f
        val shaderMatrix = Matrix().apply {
            setScale(artScale, artScale)
            postTranslate(offsetX, offsetY)
        }
        shader.setLocalMatrix(shaderMatrix)
        val artPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            this.shader = shader
        }
        canvas.drawRoundRect(artRect, artCorner, artCorner, artPaint)
    } else {
        val fallbackBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb(255, 34, 34, 40)
        }
        canvas.drawRoundRect(artRect, artCorner, artCorner, fallbackBg)
        val noteDrawable = ContextCompat.getDrawable(context, R.drawable.ic_music_note)?.mutate()
        if (noteDrawable != null) {
            DrawableCompat.setTint(noteDrawable, SHARE_CARD_BRAND_COLOR.toArgb())
            val pad = (artSize * 0.30f).roundToInt()
            noteDrawable.setBounds(
                artRect.left.roundToInt() + pad,
                artRect.top.roundToInt() + pad,
                artRect.right.roundToInt() - pad,
                artRect.bottom.roundToInt() - pad
            )
            noteDrawable.draw(canvas)
        }
    }
    cursorY += artSize + artToTitleGap

    canvas.save()
    canvas.translate(contentLeft, cursorY)
    titleLayout.draw(canvas)
    canvas.translate(0f, titleLayout.height + titleToArtistGap)
    artistLayout.draw(canvas)
    canvas.restore()

    return stickerBitmap
}

/**
 * Renders the full-resolution `1080 × 1920` px Song Share Story PNG matching [SongShareCard]
 * pixel-for-pixel by compositing [renderSongShareCardStickerBitmap] centered over the blurred backdrop.
 */
internal fun renderSongShareStoryBitmap(
    context: Context,
    track: Track,
    artworkBitmap: Bitmap?,
    prebuiltBackdrop: Bitmap? = null
): Bitmap {
    val safeArtwork = ensureSoftwareBitmap(artworkBitmap)
    val sticker = renderSongShareCardStickerBitmap(context, track, safeArtwork)
    return try {
        compositeCardStickerOverStoryBackdrop(
            artworkBitmap = safeArtwork,
            stickerBitmap = sticker,
            prebuiltBackdrop = prebuiltBackdrop
        )
    } finally {
        if (!sticker.isRecycled) sticker.recycle()
    }
}

/**
 * Renders ONLY the translucent Album Share card (with soft outer drop shadow) on a transparent
 * `ARGB_8888` canvas tightly cropped to the card bounds for Instagram Stories interactive stickers.
 */
internal fun renderAlbumShareCardStickerBitmap(
    context: Context,
    payload: AlbumSharePayload,
    artworkBitmap: Bitmap?
): Bitmap {
    val outW = STORY_EXPORT_WIDTH
    val scale = outW / STORY_REF_WIDTH_DP // 3.0f
    val safeArtwork = ensureSoftwareBitmap(artworkBitmap)

    val interBold = runCatching { ResourcesCompat.getFont(context, R.font.inter_bold) }.getOrNull()
        ?: Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    val interSemiBold = runCatching { ResourcesCompat.getFont(context, R.font.inter_semibold) }.getOrNull()
        ?: Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    val interRegular = runCatching { ResourcesCompat.getFont(context, R.font.inter_regular) }.getOrNull()
        ?: Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)

    val cardWidth = outW * 0.88f
    val cardPadH = 20f * scale
    val cardPadTop = 20f * scale
    val cardPadBottom = 24f * scale
    val cardRadius = 22f * scale
    val contentWidth = (cardWidth - cardPadH * 2f).roundToInt().coerceAtLeast(1)

    val brandIconSize = 18f * scale
    val brandGap = 8f * scale
    val brandTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = interSemiBold
        textSize = 13.5f * scale
        letterSpacing = 0.01f
        color = SHARE_CARD_BRAND_COLOR.toArgb()
    }
    val headerHeight = max(brandIconSize, brandTextPaint.fontMetrics.let { it.descent - it.ascent })
    val headerToArtGap = 18f * scale
    val artSize = contentWidth.toFloat()
    val artCorner = 12f * scale
    val artToTitleGap = 20f * scale

    val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = interBold
        textSize = 22f * scale
        letterSpacing = -0.015f
        color = android.graphics.Color.WHITE
    }
    val artistPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = interRegular
        textSize = 16.5f * scale
        color = SHARE_CARD_ARTIST_COLOR.toArgb()
    }
    val metaPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = interSemiBold
        textSize = 12.5f * scale
        color = SHARE_CARD_BRAND_COLOR.toArgb()
    }

    val titleLayout = StaticLayout.Builder
        .obtain(payload.title, 0, payload.title.length, titlePaint, contentWidth)
        .setAlignment(Layout.Alignment.ALIGN_NORMAL)
        .setLineSpacing(0f, 1.16f)
        .setIncludePad(false)
        .setMaxLines(1)
        .setEllipsize(TextUtils.TruncateAt.END)
        .build()

    val artistText = payload.artistName.trim()
    val artistLayout = if (artistText.isNotEmpty()) {
        StaticLayout.Builder
            .obtain(artistText, 0, artistText.length, artistPaint, contentWidth)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(0f, 1.18f)
            .setIncludePad(false)
            .setMaxLines(1)
            .setEllipsize(TextUtils.TruncateAt.END)
            .build()
    } else null

    val metaText = payload.metadataLine?.trim().orEmpty()
    val metaLayout = if (metaText.isNotEmpty()) {
        StaticLayout.Builder
            .obtain(metaText, 0, metaText.length, metaPaint, contentWidth)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(0f, 1.15f)
            .setIncludePad(false)
            .setMaxLines(1)
            .setEllipsize(TextUtils.TruncateAt.END)
            .build()
    } else null

    val titleToArtistGap = if (artistLayout != null) 4f * scale else 0f
    val artistToMetaGap = if (metaLayout != null) 6f * scale else 0f
    val cardHeight = cardPadTop + headerHeight + headerToArtGap + artSize + artToTitleGap +
        titleLayout.height + titleToArtistGap + (artistLayout?.height ?: 0) +
        artistToMetaGap + (metaLayout?.height ?: 0) + cardPadBottom

    val shadowPadX = 28f * scale
    val shadowPadTop = 20f * scale
    val shadowPadBottom = 38f * scale
    val stickerW = (cardWidth + shadowPadX * 2f).roundToInt().coerceAtLeast(1)
    val stickerH = (cardHeight + shadowPadTop + shadowPadBottom).roundToInt().coerceAtLeast(1)

    val stickerBitmap = Bitmap.createBitmap(stickerW, stickerH, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(stickerBitmap)
    val cardRect = RectF(shadowPadX, shadowPadTop, shadowPadX + cardWidth, shadowPadTop + cardHeight)

    val shadowRect = RectF(cardRect.left, cardRect.top + 8f * scale, cardRect.right, cardRect.bottom + 8f * scale)
    val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.argb(120, 0, 0, 0)
        maskFilter = BlurMaskFilter(22f * scale, BlurMaskFilter.Blur.OUTER)
    }
    canvas.drawRoundRect(shadowRect, cardRadius, cardRadius, shadowPaint)

    val cardFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = SHARE_CARD_FILL_COLOR.toArgb()
    }
    canvas.drawRoundRect(cardRect, cardRadius, cardRadius, cardFillPaint)

    val borderStroke = 1f * scale
    val borderRect = RectF(
        cardRect.left + borderStroke * 0.5f,
        cardRect.top + borderStroke * 0.5f,
        cardRect.right - borderStroke * 0.5f,
        cardRect.bottom - borderStroke * 0.5f
    )
    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = borderStroke
        color = SHARE_CARD_STROKE_COLOR.toArgb()
    }
    canvas.drawRoundRect(borderRect, cardRadius, cardRadius, borderPaint)

    val contentLeft = cardRect.left + cardPadH
    var cursorY = cardRect.top + cardPadTop
    val headerCenterY = cursorY + headerHeight * 0.5f
    val brandIconDrawable = ContextCompat.getDrawable(context, R.drawable.ic_music_note)?.mutate()
    if (brandIconDrawable != null) {
        DrawableCompat.setTint(brandIconDrawable, SHARE_CARD_BRAND_COLOR.toArgb())
        brandIconDrawable.setBounds(
            contentLeft.roundToInt(),
            (headerCenterY - brandIconSize * 0.5f).roundToInt(),
            (contentLeft + brandIconSize).roundToInt(),
            (headerCenterY + brandIconSize * 0.5f).roundToInt()
        )
        brandIconDrawable.draw(canvas)
    }
    val fm = brandTextPaint.fontMetrics
    val brandBaselineY = headerCenterY - (fm.ascent + fm.descent) * 0.5f
    canvas.drawText("TrebleWave", contentLeft + brandIconSize + brandGap, brandBaselineY, brandTextPaint)
    cursorY += headerHeight + headerToArtGap

    val artRect = RectF(contentLeft, cursorY, contentLeft + artSize, cursorY + artSize)
    if (safeArtwork != null && safeArtwork.width > 0 && safeArtwork.height > 0) {
        val shader = BitmapShader(safeArtwork, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        val srcW = safeArtwork.width.toFloat()
        val srcH = safeArtwork.height.toFloat()
        val artScale = max(artSize / srcW, artSize / srcH)
        val offsetX = artRect.left + (artSize - srcW * artScale) * 0.5f
        val offsetY = artRect.top + (artSize - srcH * artScale) * 0.5f
        val shaderMatrix = Matrix().apply {
            setScale(artScale, artScale)
            postTranslate(offsetX, offsetY)
        }
        shader.setLocalMatrix(shaderMatrix)
        val artPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            this.shader = shader
        }
        canvas.drawRoundRect(artRect, artCorner, artCorner, artPaint)
    } else {
        val fallbackBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb(255, 34, 34, 40)
        }
        canvas.drawRoundRect(artRect, artCorner, artCorner, fallbackBg)
        val noteDrawable = ContextCompat.getDrawable(context, R.drawable.ic_music_note)?.mutate()
        if (noteDrawable != null) {
            DrawableCompat.setTint(noteDrawable, SHARE_CARD_BRAND_COLOR.toArgb())
            val pad = (artSize * 0.30f).roundToInt()
            noteDrawable.setBounds(
                artRect.left.roundToInt() + pad,
                artRect.top.roundToInt() + pad,
                artRect.right.roundToInt() - pad,
                artRect.bottom.roundToInt() - pad
            )
            noteDrawable.draw(canvas)
        }
    }
    cursorY += artSize + artToTitleGap

    canvas.save()
    canvas.translate(contentLeft, cursorY)
    titleLayout.draw(canvas)
    var dy = titleLayout.height.toFloat()
    if (artistLayout != null) {
        dy += titleToArtistGap
        canvas.save()
        canvas.translate(0f, dy)
        artistLayout.draw(canvas)
        canvas.restore()
        dy += artistLayout.height
    }
    if (metaLayout != null) {
        dy += artistToMetaGap
        canvas.save()
        canvas.translate(0f, dy)
        metaLayout.draw(canvas)
        canvas.restore()
    }
    canvas.restore()

    return stickerBitmap
}

/**
 * Renders the full-resolution `1080 × 1920` px Album Share Story PNG matching [AlbumShareCard]
 * pixel-for-pixel by compositing [renderAlbumShareCardStickerBitmap] centered over the blurred backdrop.
 */
internal fun renderAlbumShareStoryBitmap(
    context: Context,
    payload: AlbumSharePayload,
    artworkBitmap: Bitmap?,
    prebuiltBackdrop: Bitmap? = null
): Bitmap {
    val safeArtwork = ensureSoftwareBitmap(artworkBitmap)
    val sticker = renderAlbumShareCardStickerBitmap(context, payload, safeArtwork)
    return try {
        compositeCardStickerOverStoryBackdrop(
            artworkBitmap = safeArtwork,
            stickerBitmap = sticker,
            prebuiltBackdrop = prebuiltBackdrop
        )
    } finally {
        if (!sticker.isRecycled) sticker.recycle()
    }
}

/**
 * Renders ONLY the translucent Artist Share card (with soft outer drop shadow) on a transparent
 * `ARGB_8888` canvas tightly cropped to the card bounds for Instagram Stories interactive stickers.
 */
internal fun renderArtistShareCardStickerBitmap(
    context: Context,
    payload: ArtistSharePayload,
    portraitBitmap: Bitmap?,
    logoBitmap: Bitmap?
): Bitmap {
    val outW = STORY_EXPORT_WIDTH
    val scale = outW / STORY_REF_WIDTH_DP // 3.0f
    val safePortrait = ensureSoftwareBitmap(portraitBitmap)
    val safeLogo = ensureSoftwareBitmap(logoBitmap)

    val interBold = runCatching { ResourcesCompat.getFont(context, R.font.inter_bold) }.getOrNull()
        ?: Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    val interSemiBold = runCatching { ResourcesCompat.getFont(context, R.font.inter_semibold) }.getOrNull()
        ?: Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    val interRegular = runCatching { ResourcesCompat.getFont(context, R.font.inter_regular) }.getOrNull()
        ?: Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)

    val cardWidth = outW * 0.88f
    val cardPadH = 20f * scale
    val cardPadTop = 20f * scale
    val cardPadBottom = 26f * scale
    val cardRadius = 22f * scale
    val contentWidth = (cardWidth - cardPadH * 2f).roundToInt().coerceAtLeast(1)

    val brandIconSize = 18f * scale
    val brandGap = 8f * scale
    val brandTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = interSemiBold
        textSize = 13.5f * scale
        letterSpacing = 0.01f
        color = SHARE_CARD_BRAND_COLOR.toArgb()
    }
    val headerHeight = max(brandIconSize, brandTextPaint.fontMetrics.let { it.descent - it.ascent })
    val headerToPortraitGap = 22f * scale
    val portraitDiameter = contentWidth * 0.78f
    val portraitToTitleGap = 22f * scale

    val namePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = interBold
        textSize = 24f * scale
        letterSpacing = -0.015f
        color = android.graphics.Color.WHITE
    }
    val subtitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = interRegular
        textSize = 14.5f * scale
        color = SHARE_CARD_ARTIST_COLOR.toArgb()
    }

    val maxLogoW = contentWidth * 0.84f
    val maxLogoH = 54f * scale
    var logoDrawW = 0f
    var logoDrawH = 0f
    val useLogo = safeLogo != null && safeLogo.width > 0 && safeLogo.height > 0
    if (useLogo) {
        val fitScale = min(maxLogoW / safeLogo!!.width.toFloat(), maxLogoH / safeLogo.height.toFloat())
        logoDrawW = safeLogo.width * fitScale
        logoDrawH = safeLogo.height * fitScale
    }

    val nameLayout = if (!useLogo) {
        StaticLayout.Builder
            .obtain(payload.name, 0, payload.name.length, namePaint, contentWidth)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(0f, 1.15f)
            .setIncludePad(false)
            .setMaxLines(1)
            .setEllipsize(TextUtils.TruncateAt.END)
            .build()
    } else null

    val titleBlockHeight = if (useLogo) logoDrawH else (nameLayout?.height?.toFloat() ?: 0f)
    val subText = payload.subtitle?.trim().orEmpty()
    val subtitleLayout = if (subText.isNotEmpty()) {
        StaticLayout.Builder
            .obtain(subText, 0, subText.length, subtitlePaint, contentWidth)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(0f, 1.18f)
            .setIncludePad(false)
            .setMaxLines(1)
            .setEllipsize(TextUtils.TruncateAt.END)
            .build()
    } else null

    val titleToSubGap = if (subtitleLayout != null) 8f * scale else 0f
    val cardHeight = cardPadTop + headerHeight + headerToPortraitGap + portraitDiameter +
        portraitToTitleGap + titleBlockHeight + titleToSubGap +
        (subtitleLayout?.height?.toFloat() ?: 0f) + cardPadBottom

    val shadowPadX = 28f * scale
    val shadowPadTop = 20f * scale
    val shadowPadBottom = 38f * scale
    val stickerW = (cardWidth + shadowPadX * 2f).roundToInt().coerceAtLeast(1)
    val stickerH = (cardHeight + shadowPadTop + shadowPadBottom).roundToInt().coerceAtLeast(1)

    val stickerBitmap = Bitmap.createBitmap(stickerW, stickerH, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(stickerBitmap)
    val cardRect = RectF(shadowPadX, shadowPadTop, shadowPadX + cardWidth, shadowPadTop + cardHeight)

    val shadowRect = RectF(cardRect.left, cardRect.top + 8f * scale, cardRect.right, cardRect.bottom + 8f * scale)
    val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.argb(120, 0, 0, 0)
        maskFilter = BlurMaskFilter(22f * scale, BlurMaskFilter.Blur.OUTER)
    }
    canvas.drawRoundRect(shadowRect, cardRadius, cardRadius, shadowPaint)

    val cardFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = SHARE_CARD_FILL_COLOR.toArgb()
    }
    canvas.drawRoundRect(cardRect, cardRadius, cardRadius, cardFillPaint)

    val borderStroke = 1f * scale
    val borderRect = RectF(
        cardRect.left + borderStroke * 0.5f,
        cardRect.top + borderStroke * 0.5f,
        cardRect.right - borderStroke * 0.5f,
        cardRect.bottom - borderStroke * 0.5f
    )
    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = borderStroke
        color = SHARE_CARD_STROKE_COLOR.toArgb()
    }
    canvas.drawRoundRect(borderRect, cardRadius, cardRadius, borderPaint)

    val contentLeft = cardRect.left + cardPadH
    val cardCenterX = cardRect.left + cardWidth * 0.5f
    var cursorY = cardRect.top + cardPadTop
    val headerCenterY = cursorY + headerHeight * 0.5f
    val brandIconDrawable = ContextCompat.getDrawable(context, R.drawable.ic_music_note)?.mutate()
    if (brandIconDrawable != null) {
        DrawableCompat.setTint(brandIconDrawable, SHARE_CARD_BRAND_COLOR.toArgb())
        brandIconDrawable.setBounds(
            contentLeft.roundToInt(),
            (headerCenterY - brandIconSize * 0.5f).roundToInt(),
            (contentLeft + brandIconSize).roundToInt(),
            (headerCenterY + brandIconSize * 0.5f).roundToInt()
        )
        brandIconDrawable.draw(canvas)
    }
    val fm = brandTextPaint.fontMetrics
    val brandBaselineY = headerCenterY - (fm.ascent + fm.descent) * 0.5f
    canvas.drawText("TrebleWave", contentLeft + brandIconSize + brandGap, brandBaselineY, brandTextPaint)
    cursorY += headerHeight + headerToPortraitGap

    val portraitRadius = portraitDiameter * 0.5f
    val portraitCenterY = cursorY + portraitRadius
    val portraitLeft = cardCenterX - portraitRadius
    val portraitTop = cursorY
    if (safePortrait != null && safePortrait.width > 0 && safePortrait.height > 0) {
        val shader = BitmapShader(safePortrait, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        val srcW = safePortrait.width.toFloat()
        val srcH = safePortrait.height.toFloat()
        val artScale = max(portraitDiameter / srcW, portraitDiameter / srcH)
        val offsetX = portraitLeft + (portraitDiameter - srcW * artScale) * 0.5f
        val offsetY = portraitTop + (portraitDiameter - srcH * artScale) * 0.5f
        val shaderMatrix = Matrix().apply {
            setScale(artScale, artScale)
            postTranslate(offsetX, offsetY)
        }
        shader.setLocalMatrix(shaderMatrix)
        val portraitPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            this.shader = shader
        }
        canvas.drawCircle(cardCenterX, portraitCenterY, portraitRadius, portraitPaint)
    } else {
        val fallbackBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb(255, 34, 34, 40)
        }
        canvas.drawCircle(cardCenterX, portraitCenterY, portraitRadius, fallbackBg)
        val noteDrawable = ContextCompat.getDrawable(context, R.drawable.ic_music_note)?.mutate()
        if (noteDrawable != null) {
            DrawableCompat.setTint(noteDrawable, SHARE_CARD_BRAND_COLOR.toArgb())
            val iconR = (portraitRadius * 0.42f).roundToInt()
            noteDrawable.setBounds(
                cardCenterX.roundToInt() - iconR,
                portraitCenterY.roundToInt() - iconR,
                cardCenterX.roundToInt() + iconR,
                portraitCenterY.roundToInt() + iconR
            )
            noteDrawable.draw(canvas)
        }
    }
    val portraitRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1f * scale
        color = Color.White.copy(alpha = 0.16f).toArgb()
    }
    canvas.drawCircle(cardCenterX, portraitCenterY, portraitRadius - 0.5f * scale, portraitRimPaint)
    cursorY += portraitDiameter + portraitToTitleGap

    if (useLogo) {
        val logoLeft = cardCenterX - logoDrawW * 0.5f
        val logoDest = RectF(logoLeft, cursorY, logoLeft + logoDrawW, cursorY + logoDrawH)
        val logoPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(safeLogo!!, null, logoDest, logoPaint)
    } else if (nameLayout != null) {
        canvas.save()
        canvas.translate(contentLeft, cursorY)
        nameLayout.draw(canvas)
        canvas.restore()
    }
    cursorY += titleBlockHeight

    if (subtitleLayout != null) {
        cursorY += titleToSubGap
        canvas.save()
        canvas.translate(contentLeft, cursorY)
        subtitleLayout.draw(canvas)
        canvas.restore()
    }

    return stickerBitmap
}

/**
 * Renders the full-resolution `1080 × 1920` px Artist Share Story PNG matching [ArtistShareCard]
 * pixel-for-pixel by compositing [renderArtistShareCardStickerBitmap] centered over the blurred backdrop.
 */
internal fun renderArtistShareStoryBitmap(
    context: Context,
    payload: ArtistSharePayload,
    portraitBitmap: Bitmap?,
    logoBitmap: Bitmap?,
    prebuiltBackdrop: Bitmap? = null
): Bitmap {
    val safePortrait = ensureSoftwareBitmap(portraitBitmap)
    val sticker = renderArtistShareCardStickerBitmap(context, payload, safePortrait, logoBitmap)
    return try {
        compositeCardStickerOverStoryBackdrop(
            artworkBitmap = safePortrait,
            stickerBitmap = sticker,
            prebuiltBackdrop = prebuiltBackdrop
        )
    } finally {
        if (!sticker.isRecycled) sticker.recycle()
    }
}

private fun compositeCardStickerOverStoryBackdrop(
    artworkBitmap: Bitmap?,
    stickerBitmap: Bitmap,
    prebuiltBackdrop: Bitmap? = null
): Bitmap {
    val outW = STORY_EXPORT_WIDTH
    val outH = STORY_EXPORT_HEIGHT
    val scale = outW / STORY_REF_WIDTH_DP // 3.0f
    val outBitmap = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(outBitmap)

    val ownedBackdrop: Bitmap?
    val backdrop = if (prebuiltBackdrop != null &&
        !prebuiltBackdrop.isRecycled &&
        prebuiltBackdrop.width == outW &&
        prebuiltBackdrop.height == outH
    ) {
        ownedBackdrop = null
        prebuiltBackdrop
    } else {
        buildBlurredStoryBackdropBitmap(artworkBitmap, outW, outH).also { ownedBackdrop = it }
    }
    canvas.drawBitmap(backdrop, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
    ownedBackdrop?.recycle()

    val shadowPadTop = 20f * scale
    val shadowPadBottom = 38f * scale
    val cardHeight = (stickerBitmap.height - shadowPadTop - shadowPadBottom).coerceAtLeast(1f)
    val safeMarginY = 84f * scale
    val maxCardTop = (outH - cardHeight - safeMarginY).coerceAtLeast(safeMarginY)
    val cardTop = ((outH - cardHeight) * 0.5f).coerceIn(safeMarginY, maxCardTop)
    val drawLeft = (outW - stickerBitmap.width) * 0.5f
    val drawTop = cardTop - shadowPadTop
    canvas.drawBitmap(stickerBitmap, drawLeft, drawTop, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
    return outBitmap
}

internal object LyricsShareExporter {

    fun isInstagramInstalled(context: Context): Boolean {
        val pm = context.packageManager
        val pkgInstalled = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(INSTAGRAM_PACKAGE, PackageManager.PackageInfoFlags.of(0L))
            } else {
                getPackageInfoLegacy(pm, INSTAGRAM_PACKAGE)
            }
            true
        }.getOrDefault(false)
        if (!pkgInstalled) return false

        val probeIntent = Intent(INSTAGRAM_STORY_ACTION).apply {
            setPackage(INSTAGRAM_PACKAGE)
            type = "image/png"
        }
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.resolveActivity(probeIntent, PackageManager.ResolveInfoFlags.of(0L)) != null
            } else {
                resolveActivityLegacy(pm, probeIntent) != null
            }
        }.getOrDefault(true)
    }

    @Suppress("DEPRECATION")
    private fun getPackageInfoLegacy(pm: PackageManager, packageName: String) =
        pm.getPackageInfo(packageName, 0)

    @Suppress("DEPRECATION")
    private fun resolveActivityLegacy(pm: PackageManager, intent: Intent) =
        pm.resolveActivity(intent, 0)

    suspend fun exportToCacheUri(
        context: Context,
        storyBitmap: Bitmap,
        filePrefix: String = "treblewave_lyrics"
    ): Uri? = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.cacheDir, SHARED_LYRICS_CACHE_SUBDIR).apply { mkdirs() }
            // Keep cache tidy by pruning older shared card PNGs
            val now = System.currentTimeMillis()
            dir.listFiles()?.forEach { existing ->
                if (existing.isFile && now - existing.lastModified() > 5 * 60 * 1000L) {
                    runCatching { existing.delete() }
                }
            }
            val file = File(dir, "${filePrefix}_$now.png")
            FileOutputStream(file).use { out ->
                storyBitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                out.flush()
            }
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }.getOrNull()
    }

    /**
     * Shares a locked full-bleed 9:16 blurred background (`setDataAndType`) paired with a separate
     * transparent movable, pinch-to-resize, rotatable interactive sticker card (`interactive_asset_uri`)
     * directly to Instagram Stories via `ADD_TO_STORY`. Falls back cleanly to a combined single PNG
     * via the Android share sheet if Instagram is unavailable.
     */
    suspend fun shareLayeredToInstagramStories(
        context: Context,
        backgroundUri: Uri,
        stickerUri: Uri,
        fallbackFullStoryUri: suspend () -> Uri?,
        title: String,
        chooserTitle: String = "Share"
    ): Boolean {
        if (!isInstagramInstalled(context)) {
            val fallbackUri = fallbackFullStoryUri() ?: backgroundUri
            return shareImageViaSystemSheet(context, fallbackUri, title, chooserTitle)
        }
        val intent = Intent(INSTAGRAM_STORY_ACTION).apply {
            setPackage(INSTAGRAM_PACKAGE)
            setDataAndType(backgroundUri, "image/png")
            putExtra("interactive_asset_uri", stickerUri)
            putExtra("source_application", context.packageName)
            clipData = ClipData.newRawUri("TrebleWave Story Background", backgroundUri).apply {
                addItem(ClipData.Item(stickerUri))
            }
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (context !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        val launched = runCatching {
            context.grantUriPermission(
                INSTAGRAM_PACKAGE,
                backgroundUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
            context.grantUriPermission(
                INSTAGRAM_PACKAGE,
                stickerUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
            context.startActivity(intent)
            true
        }.getOrDefault(false)
        if (launched) return true
        val fallbackUri = fallbackFullStoryUri() ?: backgroundUri
        return shareImageViaSystemSheet(context, fallbackUri, title, chooserTitle)
    }

    /**
     * Shares the exported PNG URI directly to Instagram Stories via `ADD_TO_STORY`,
     * falling back cleanly to the standard Android system share sheet if Instagram is unavailable.
     */
    fun shareToInstagramStories(context: Context, uri: Uri, track: Track): Boolean {
        return shareImageToInstagramStories(
            context = context,
            uri = uri,
            title = "${track.title} — ${track.cleanArtist}",
            chooserTitle = "Share lyrics"
        )
    }

    fun shareImageToInstagramStories(
        context: Context,
        uri: Uri,
        title: String,
        chooserTitle: String = "Share"
    ): Boolean {
        if (!isInstagramInstalled(context)) {
            return shareImageViaSystemSheet(context, uri, title, chooserTitle)
        }
        val intent = Intent(INSTAGRAM_STORY_ACTION).apply {
            setPackage(INSTAGRAM_PACKAGE)
            setDataAndType(uri, "image/png")
            putExtra("source_application", context.packageName)
            clipData = ClipData.newRawUri("TrebleWave Story", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (context !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        return runCatching {
            context.grantUriPermission(
                INSTAGRAM_PACKAGE,
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
            context.startActivity(intent)
            true
        }.getOrElse {
            shareImageViaSystemSheet(context, uri, title, chooserTitle)
        }
    }

    fun shareViaSystemSheet(
        context: Context,
        uri: Uri,
        track: Track,
        chooserTitle: String = "Share lyrics"
    ): Boolean {
        return shareImageViaSystemSheet(
            context = context,
            uri = uri,
            title = "${track.title} — ${track.cleanArtist}",
            chooserTitle = chooserTitle
        )
    }

    fun shareImageViaSystemSheet(
        context: Context,
        uri: Uri,
        title: String,
        chooserTitle: String = "Share"
    ): Boolean {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TITLE, title)
            clipData = ClipData.newRawUri("TrebleWave Share", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(sendIntent, chooserTitle).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (context !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        return runCatching {
            context.startActivity(chooser)
            true
        }.getOrDefault(false)
    }

    suspend fun saveToGallery(context: Context, storyBitmap: Bitmap, track: Track): Boolean =
        saveImageToGallery(context = context, storyBitmap = storyBitmap, titleSlug = track.title)

    suspend fun saveImageToGallery(context: Context, storyBitmap: Bitmap, titleSlug: String): Boolean =
        withContext(Dispatchers.IO) {
            val safeTitle = titleSlug
                .replace(Regex("""[^A-Za-z0-9]+"""), "_")
                .trim('_')
                .take(32)
                .ifBlank { "TrebleWave" }
            val fileName = "TrebleWave_${safeTitle}_${System.currentTimeMillis()}.png"

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/TrebleWave")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val uri = runCatching {
                    resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                }.getOrNull() ?: return@withContext false

                try {
                    val saved = resolver.openOutputStream(uri)?.use { out ->
                        storyBitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                    } == true
                    if (saved) {
                        values.clear()
                        values.put(MediaStore.Images.Media.IS_PENDING, 0)
                        resolver.update(uri, values, null, null)
                        true
                    } else {
                        resolver.delete(uri, null, null)
                        false
                    }
                } catch (_: Throwable) {
                    runCatching { resolver.delete(uri, null, null) }
                    false
                }
            } else {
                saveToGalleryLegacy(context, storyBitmap, fileName)
            }
        }

    @Suppress("DEPRECATION")
    private fun saveToGalleryLegacy(context: Context, storyBitmap: Bitmap, fileName: String): Boolean {
        return runCatching {
            val picturesDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
            val appDir = File(picturesDir, "TrebleWave").apply { mkdirs() }
            val outFile = File(appDir, fileName)
            val saved = FileOutputStream(outFile).use { out ->
                storyBitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            if (saved) {
                MediaScannerConnection.scanFile(
                    context,
                    arrayOf(outFile.absolutePath),
                    arrayOf("image/png"),
                    null
                )
            }
            saved
        }.getOrDefault(false)
    }
}
