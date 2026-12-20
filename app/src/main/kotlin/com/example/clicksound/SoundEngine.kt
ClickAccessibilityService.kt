package com.example.clicksound

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.util.Log
import java.io.File
import kotlin.math.sin

class SoundEngine private constructor(context: Context) {

    companion object {
        private const val TAG = "SoundEngine"
        const val DIR_NAME = "click_sounds"
        const val PREFS_NAME = "click_sound_prefs"
        const val KEY_ENABLED = "enabled"
        const val KEY_VOLUME = "volume"
        const val KEY_RANDOM = "random"
        const val KEY_SELECTED = "selected_file"
        const val KEY_OVERLAP = "overlap"

        @Volatile
        private var instance: SoundEngine? = null

        fun getInstance(context: Context): SoundEngine {
            return instance ?: synchronized(this) {
                instance ?: SoundEngine(context.applicationContext).also {
                    instance = it
                }
            }
        }
    }

    private val appContext: Context = context.applicationContext
    private val lock = Any()
    private val defaultFile = File(appContext.filesDir, "builtin_default.wav")

    private var soundPool: SoundPool = createSoundPool()
    private val fileToSoundId = mutableMapOf<String, Int>()
    private val loadedIds = mutableSetOf<Int>()
    private var lastStreamId = 0
    private var pendingPreviewPath: String? = null

    init {
        reloadSounds()
    }

    private fun createSoundPool(): SoundPool {
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val pool = SoundPool.Builder()
            .setMaxStreams(8)
            .setAudioAttributes(attrs)
            .build()

        pool.setOnLoadCompleteListener { _, sampleId, status ->
            synchronized(lock) {
                if (status == 0) {
                    loadedIds.add(sampleId)

                    val pending = pendingPreviewPath
                    if (pending != null && fileToSoundId[pending] == sampleId) {
                        val vol = getVolume()
                        val overlap = isOverlapEnabled()
                        if (!overlap && lastStreamId != 0) {
                            soundPool.stop(lastStreamId)
                        }
                        lastStreamId = soundPool.play(sampleId, vol, vol, 1, 0, 1f)
                        pendingPreviewPath = null
                    }
                } else {
                    Log.w(TAG, "sound load failed: $sampleId status=$status")
                }
            }
        }
        return pool
    }

    private fun getSoundDir(): File {
        return File(appContext.filesDir, DIR_NAME).apply { mkdirs() }
    }

    private fun getVolume(): Float {
        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getInt(KEY_VOLUME, 100).coerceIn(0, 100) / 100f
    }

    private fun isOverlapEnabled(): Boolean {
        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_OVERLAP, false)
    }

    private fun ensureDefaultWav() {
        if (!defaultFile.exists() || defaultFile.length() <= 44L) {
            generateDefaultWav(defaultFile)
        }
    }

    private fun generateDefaultWav(file: File) {
        val sampleRate = 22050
        val durationMs = 40
        val numSamples = sampleRate * durationMs / 1000
        val dataSize = numSamples * 2
        val totalSize = 44 + dataSize
        val wav = ByteArray(totalSize)

        fun writeIntLE(offset: Int, value: Int) {
            wav[offset] = (value and 0xFF).toByte()
            wav[offset + 1] = ((value shr 8) and 0xFF).toByte()
            wav[offset + 2] = ((value shr 16) and 0xFF).toByte()
            wav[offset + 3] = ((value shr 24) and 0xFF).toByte()
        }

        fun writeShortLE(offset: Int, value: Int) {
            wav[offset] = (value and 0xFF).toByte()
            wav[offset + 1] = ((value shr 8) and 0xFF).toByte()
        }

        wav[0] = 'R'.code.toByte()
        wav[1] = 'I'.code.toByte()
        wav[2] = 'F'.code.toByte()
        wav[3] = 'F'.code.toByte()
        writeIntLE(4, 36 + dataSize)
        wav[8] = 'W'.code.toByte()
        wav[9] = 'A'.code.toByte()
        wav[10] = 'V'.code.toByte()
        wav[11] = 'E'.code.toByte()

        wav[12] = 'f'.code.toByte()
        wav[13] = 'm'.code.toByte()
        wav[14] = 't'.code.toByte()
        wav[15] = ' '.code.toByte()
        writeIntLE(16, 16)
        writeShortLE(20, 1)
        writeShortLE(22, 1)
        writeIntLE(24, sampleRate)
        writeIntLE(28, sampleRate * 2)
        writeShortLE(32, 2)
        writeShortLE(34, 16)

        wav[36] = 'd'.code.toByte()
        wav[37] = 'a'.code.toByte()
        wav[38] = 't'.code.toByte()
        wav[39] = 'a'.code.toByte()
        writeIntLE(40, dataSize)

        val freq = 1200.0
        for (i in 0 until numSamples) {
            val t = i.toDouble() / sampleRate
            val env = 1.0 - (i.toDouble() / numSamples) * 0.6
            val sample = (sin(2.0 * Math.PI * freq * t) * 12000 * env).toInt()
            writeShortLE(44 + i * 2, sample)
        }

        file.parentFile?.mkdirs()
        file.writeBytes(wav)
    }

    private fun loadFileLocked(file: File) {
        if (!file.exists()) return
        val id = soundPool.load(file.absolutePath, 1)
        fileToSoundId[file.absolutePath] = id
    }

    fun getUserFiles(): List<File> {
        val dir = getSoundDir()
        return dir.listFiles()
            ?.filter {
                it.isFile && it.extension.lowercase() in listOf("wav", "mp3", "ogg")
            }
            ?.sortedBy { it.name.lowercase() }
            ?: emptyList()
    }

    fun reloadSounds() {
        synchronized(lock) {
            soundPool.release()
            soundPool = createSoundPool()
            fileToSoundId.clear()
            loadedIds.clear()
            lastStreamId = 0
            pendingPreviewPath = null

            ensureDefaultWav()

            val userFiles = getUserFiles()
            for (file in userFiles) {
                loadFileLocked(file)
            }
            loadFileLocked(defaultFile)
        }
    }

    fun playClickSound() {
        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(KEY_ENABLED, true)) return

        val random = prefs.getBoolean(KEY_RANDOM, true)
        val selectedPath = prefs.getString(KEY_SELECTED, null)
        val overlap = prefs.getBoolean(KEY_OVERLAP, false)
        val vol = getVolume()

        synchronized(lock) {
            val userFiles = getUserFiles()
            val userPaths = userFiles.map { it.absolutePath }

            var targetId: Int? = null

            if (!random && selectedPath != null && selectedPath in userPaths) {
                val id = fileToSoundId[selectedPath]
                if (id != null && id in loadedIds) {
                    targetId = id
                }
            }

            if (targetId == null) {
                val candidates = if (userPaths.isNotEmpty()) {
                    userPaths
                } else {
                    listOf(defaultFile.absolutePath)
                }

                val readyPaths = candidates.filter { path ->
                    val id = fileToSoundId[path]
                    id != null && id in loadedIds
                }

                if (readyPaths.isNotEmpty()) {
                    val pick = if (random) readyPaths.random() else readyPaths.first()
                    targetId = fileToSoundId[pick]
                }
            }

            if (targetId != null) {
                if (!overlap && lastStreamId != 0) {
                    soundPool.stop(lastStreamId)
                }
                lastStreamId = soundPool.play(targetId, vol, vol, 1, 0, 1f)
            }
        }
    }

    fun previewFile(file: File) {
        val vol = getVolume()
        val overlap = isOverlapEnabled()
        synchronized(lock) {
            val id = fileToSoundId[file.absolutePath]
            if (id != null && id in loadedIds) {
                if (!overlap && lastStreamId != 0) {
                    soundPool.stop(lastStreamId)
                }
                lastStreamId = soundPool.play(id, vol, vol, 1, 0, 1f)
            } else {
                pendingPreviewPath = file.absolutePath
                loadFileLocked(file)
            }
        }
    }

    fun previewDefault() {
        ensureDefaultWav()
        synchronized(lock) {
            if (fileToSoundId[defaultFile.absolutePath] == null) {
                loadFileLocked(defaultFile)
            }
        }
        previewFile(defaultFile)
    }

    fun deleteUserFile(file: File): Boolean {
        if (!file.exists() || !file.delete()) return false

        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs.getString(KEY_SELECTED, null) == file.absolutePath) {
            prefs.edit().remove(KEY_SELECTED).apply()
        }

        reloadSounds()
        return true
    }
}