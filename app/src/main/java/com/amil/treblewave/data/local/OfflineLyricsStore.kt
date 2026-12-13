package com.amil.treblewave.data.local

import android.content.Context
import com.amil.treblewave.domain.model.SyncedLyricLine
import com.amil.treblewave.domain.model.SyncedLyricWord
import com.amil.treblewave.domain.model.TrackLyrics
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import java.io.File

/**
 * Persists synced and plain lyrics alongside downloaded tracks in `filesDir/offline_lyrics/`
 * so offline playback always displays lyrics without requiring an internet connection.
 */
class OfflineLyricsStore(context: Context) {

    private val lyricsDir: File = File(context.applicationContext.filesDir, "offline_lyrics").apply {
        if (!exists()) mkdirs()
    }

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private fun fileFor(videoId: String): File {
        val safeName = videoId.replace(Regex("""[^A-Za-z0-9_\-]"""), "_")
        return File(lyricsDir, "$safeName.json")
    }

    fun hasLyrics(videoId: String): Boolean {
        if (videoId.isBlank()) return false
        val f = fileFor(videoId)
        return f.exists() && f.length() > 8L
    }

    fun save(videoId: String, lyrics: TrackLyrics) {
        if (videoId.isBlank() || lyrics.isEmpty) return
        runCatching {
            if (!lyricsDir.exists()) lyricsDir.mkdirs()
            val obj = buildJsonObject {
                put("videoId", videoId)
                lyrics.plainLyrics?.let { put("plainLyrics", it) }
                lyrics.source?.let { put("source", it) }
                putJsonArray("syncedLines") {
                    for (line in lyrics.syncedLines) {
                        addJsonObject {
                            put("timeMs", line.timeMs)
                            put("text", line.text)
                            line.endTimeMs?.let { put("endTimeMs", it) }
                            if (line.isNativeSyllableSynced) {
                                put("nativeSyllable", true)
                            }
                            if (line.words.isNotEmpty()) {
                                putJsonArray("words") {
                                    for (word in line.words) {
                                        addJsonObject {
                                            put("t", word.text)
                                            put("s", word.startTimeMs)
                                            put("e", word.endTimeMs)
                                            put("sp", word.isSpaceAfter)
                                        }
                                    }
                                }
                            }
                            line.backgroundText?.takeIf { it.isNotBlank() }?.let { put("bgText", it) }
                            line.backgroundStartTimeMs?.let { put("bgStart", it) }
                            line.backgroundEndTimeMs?.let { put("bgEnd", it) }
                            if (line.isOppositeVoice) {
                                put("oppositeVoice", true)
                            }
                            if (line.backgroundWords.isNotEmpty()) {
                                putJsonArray("bgWords") {
                                    for (word in line.backgroundWords) {
                                        addJsonObject {
                                            put("t", word.text)
                                            put("s", word.startTimeMs)
                                            put("e", word.endTimeMs)
                                            put("sp", word.isSpaceAfter)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            val encoded = json.encodeToString(JsonObject.serializer(), obj)
            val target = fileFor(videoId)
            val tmp = File(lyricsDir, "${target.name}.tmp")
            tmp.writeText(encoded, Charsets.UTF_8)
            if (!tmp.renameTo(target)) {
                target.writeText(encoded, Charsets.UTF_8)
                tmp.delete()
            }
        }
    }

    fun load(videoId: String): TrackLyrics? {
        if (videoId.isBlank()) return null
        val file = fileFor(videoId)
        if (!file.exists() || file.length() <= 8L) return null
        return runCatching {
            val raw = file.readText(Charsets.UTF_8)
            val obj = json.parseToJsonElement(raw).jsonObject
            val plain = obj["plainLyrics"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            val source = obj["source"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            fun parseWordsArray(arr: JsonArray?): List<SyncedLyricWord> {
                return arr?.mapNotNull { wElem ->
                    val wObj = wElem as? JsonObject ?: return@mapNotNull null
                    val wText = wObj["t"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                    val wStart = wObj["s"]?.jsonPrimitive?.longOrNull ?: return@mapNotNull null
                    val wEnd = wObj["e"]?.jsonPrimitive?.longOrNull ?: (wStart + 250L)
                    val wSpace = wObj["sp"]?.jsonPrimitive?.booleanOrNull ?: true
                    SyncedLyricWord(
                        text = wText,
                        startTimeMs = wStart,
                        endTimeMs = wEnd.coerceAtLeast(wStart + 40L),
                        isSpaceAfter = wSpace
                    )
                }.orEmpty()
            }
            val synced = (obj["syncedLines"] as? JsonArray)?.mapNotNull { elem ->
                val lineObj = elem as? JsonObject ?: return@mapNotNull null
                val timeMs = lineObj["timeMs"]?.jsonPrimitive?.longOrNull
                    ?: lineObj["startTimeMs"]?.jsonPrimitive?.longOrNull
                    ?: return@mapNotNull null
                val text = lineObj["text"]?.jsonPrimitive?.contentOrNull ?: ""
                val endTimeMs = lineObj["endTimeMs"]?.jsonPrimitive?.longOrNull
                val isNative = lineObj["nativeSyllable"]?.jsonPrimitive?.booleanOrNull == true
                val words = if (isNative) parseWordsArray(lineObj["words"] as? JsonArray) else emptyList()
                val bgWords = if (isNative) parseWordsArray(lineObj["bgWords"] as? JsonArray) else emptyList()
                val bgText = lineObj["bgText"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                val bgStart = lineObj["bgStart"]?.jsonPrimitive?.longOrNull
                val bgEnd = lineObj["bgEnd"]?.jsonPrimitive?.longOrNull
                val isOppositeVoice = lineObj["oppositeVoice"]?.jsonPrimitive?.booleanOrNull == true
                SyncedLyricLine(
                    timeMs = timeMs,
                    text = text,
                    endTimeMs = endTimeMs,
                    words = words,
                    isNativeSyllableSynced = isNative && words.isNotEmpty(),
                    backgroundText = bgText,
                    backgroundWords = bgWords,
                    backgroundStartTimeMs = bgStart,
                    backgroundEndTimeMs = bgEnd,
                    isOppositeVoice = isOppositeVoice
                )
            }.orEmpty()
            TrackLyrics(
                videoId = videoId,
                syncedLines = synced,
                plainLyrics = plain,
                source = source
            ).takeIf { !it.isEmpty }
        }.getOrNull()
    }

    fun delete(videoId: String) {
        if (videoId.isBlank()) return
        runCatching {
            val file = fileFor(videoId)
            if (file.exists()) file.delete()
        }
    }

    fun clearAll() {
        runCatching {
            lyricsDir.listFiles()?.forEach { it.delete() }
        }
    }
}
