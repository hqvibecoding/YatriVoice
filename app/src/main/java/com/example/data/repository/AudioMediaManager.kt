package com.example.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.util.Base64
import android.util.Log
import androidx.core.content.FileProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File

class AudioRecorderManager(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var currentFile: File? = null
    private var accumulatedDurationMs: Long = 0L
    private var segmentStartMs: Long = 0L

    fun startRecording(): File {
        discard()
        val file = File(context.cacheDir, "yv_voice_${System.currentTimeMillis()}.m4a")
        val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
        mr.apply {
            setAudioSource(MediaRecorder.AudioSource.MIC)
            setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            setAudioSamplingRate(16000)
            setAudioEncodingBitRate(24000)
            setMaxDuration(45_000)
            setOutputFile(file.absolutePath)
            prepare()
            start()
        }
        recorder = mr
        currentFile = file
        accumulatedDurationMs = 0L
        segmentStartMs = System.currentTimeMillis()
        return file
    }

    fun pauseRecording() {
        val mr = recorder ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            runCatching { mr.pause() }
            accumulatedDurationMs += (System.currentTimeMillis() - segmentStartMs).coerceAtLeast(0L)
        }
    }

    fun resumeRecording() {
        val mr = recorder ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            runCatching { mr.resume() }
            segmentStartMs = System.currentTimeMillis()
        }
    }

    fun currentElapsedMs(isPaused: Boolean): Long {
        return if (isPaused) {
            accumulatedDurationMs
        } else {
            accumulatedDurationMs + (System.currentTimeMillis() - segmentStartMs).coerceAtLeast(0L)
        }
    }

    fun stopRecording(wasPaused: Boolean): Pair<File?, Long> {
        val mr = recorder ?: return null to 0L
        val finalDuration = currentElapsedMs(wasPaused)
        var stoppedCleanly = false
        try {
            mr.stop()
            stoppedCleanly = true
        } catch (e: RuntimeException) {
            Log.w("AudioRecorder", "Recorder stop failed (too short or invalid state)", e)
        } finally {
            runCatching { mr.reset() }
            runCatching { mr.release() }
            recorder = null
        }
        val file = currentFile
        if (!stoppedCleanly || file == null || !file.exists() || file.length() <= 128L) {
            file?.delete()
            currentFile = null
            return null to 0L
        }
        return file to finalDuration
    }

    fun discard() {
        runCatching { recorder?.stop() }
        runCatching { recorder?.reset() }
        runCatching { recorder?.release() }
        recorder = null
        currentFile?.delete()
        currentFile = null
        accumulatedDurationMs = 0L
    }

    fun readBytes(file: File): ByteArray = file.readBytes()

    fun encodeBase64(bytes: ByteArray): String =
        Base64.encodeToString(bytes, Base64.NO_WRAP)
}

data class PlaybackState(
    val playingId: String? = null,
    val isPlaying: Boolean = false,
    val positionMs: Int = 0,
    val durationMs: Int = 0
)

class AudioPlayerManager(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mediaPlayer: MediaPlayer? = null
    private var prepareJob: Job? = null

    private val _playbackState = MutableStateFlow(PlaybackState())
    val playbackState: StateFlow<PlaybackState> = _playbackState.asStateFlow()

    private val _playbackError = MutableStateFlow<String?>(null)
    val playbackError: StateFlow<String?> = _playbackError.asStateFlow()

    fun clearPlaybackError() {
        _playbackError.value = null
    }

    fun togglePlayBase64(id: String, audioBase64: String) {
        val current = _playbackState.value
        val mp = mediaPlayer
        // True play/pause/resume toggle when tapping the same voice note
        if (current.playingId == id && mp != null) {
            if (current.isPlaying) {
                runCatching {
                    mp.pause()
                    _playbackState.value = current.copy(
                        isPlaying = false,
                        positionMs = mp.currentPosition
                    )
                }.onFailure { stop() }
            } else {
                runCatching {
                    mp.start()
                    _playbackState.value = current.copy(isPlaying = true)
                }.onFailure {
                    stop()
                    startBase64Async(id, audioBase64)
                }
            }
            return
        }
        startBase64Async(id, audioBase64)
    }

    private fun startBase64Async(id: String, audioBase64: String) {
        stop()
        if (audioBase64.isBlank()) {
            _playbackError.value = "Audio clip is unavailable."
            return
        }
        prepareJob = scope.launch {
            try {
                val safeName = id.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(48)
                val tempFile = withContext(Dispatchers.IO) {
                    val clean = audioBase64.substringAfter("base64,", audioBase64).trim()
                    val bytes = Base64.decode(clean, Base64.DEFAULT)
                    if (bytes.isEmpty()) throw IllegalStateException("Empty audio data")
                    val outFile = File(context.cacheDir, "yv_play_$safeName.m4a")
                    outFile.writeBytes(bytes)
                    pruneOldAudioCache(maxKeep = 15, preserveName = outFile.name)
                    outFile
                }
                playFileInternal(id, tempFile)
            } catch (e: Exception) {
                Log.e("AudioPlayer", "Failed to decode/play audio", e)
                _playbackError.value = "Unable to play this voice clip."
                stop()
            }
        }
    }

    private fun pruneOldAudioCache(maxKeep: Int, preserveName: String) {
        runCatching {
            val files = context.cacheDir.listFiles { f ->
                f.isFile && f.name.startsWith("yv_play_") && f.name != preserveName
            } ?: return
            if (files.size > maxKeep) {
                files.sortedBy { it.lastModified() }
                    .take(files.size - maxKeep)
                    .forEach { it.delete() }
            }
        }
    }

    fun togglePlayFile(id: String, file: File) {
        val current = _playbackState.value
        val mp = mediaPlayer
        if (current.playingId == id && mp != null) {
            if (current.isPlaying) {
                runCatching {
                    mp.pause()
                    _playbackState.value = current.copy(
                        isPlaying = false,
                        positionMs = mp.currentPosition
                    )
                }.onFailure { stop() }
            } else {
                runCatching {
                    mp.start()
                    _playbackState.value = current.copy(isPlaying = true)
                }.onFailure {
                    playFile(id, file)
                }
            }
            return
        }
        playFile(id, file)
    }

    fun playAudioBytes(id: String, bytes: ByteArray, mimeType: String = "audio/wav") {
        if (bytes.isEmpty()) {
            _playbackError.value = "Generated audio clip is empty."
            return
        }
        if (_playbackState.value.playingId == id && _playbackState.value.isPlaying) {
            stop()
            return
        }
        stop()
        prepareJob = scope.launch {
            try {
                val safeName = id.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(48)
                val outFile = withContext(Dispatchers.IO) {
                    val lower = mimeType.lowercase()
                    val isRiffWav = bytes.size >= 4 &&
                        bytes[0] == 'R'.code.toByte() &&
                        bytes[1] == 'I'.code.toByte() &&
                        bytes[2] == 'F'.code.toByte() &&
                        bytes[3] == 'F'.code.toByte()
                    val isPcm = lower.contains("pcm") || lower.contains("l16") || (!isRiffWav && lower.contains("wav"))
                    val finalBytes = if (isPcm && !isRiffWav) {
                        val sampleRate = Regex("rate=(\\d+)").find(lower)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 24000
                        wrapPcmAsWav(bytes, sampleRate = sampleRate, channels = 1, bitsPerSample = 16)
                    } else {
                        bytes
                    }
                    val ext = when {
                        isRiffWav || isPcm -> "wav"
                        lower.contains("mpeg") || lower.contains("mp3") -> "mp3"
                        lower.contains("ogg") -> "ogg"
                        else -> "m4a"
                    }
                    val file = File(context.cacheDir, "yv_play_$safeName.$ext")
                    file.writeBytes(finalBytes)
                    pruneOldAudioCache(maxKeep = 15, preserveName = file.name)
                    file
                }
                playFileInternal(id, outFile)
            } catch (e: Exception) {
                Log.e("AudioPlayer", "Failed to play synthesized audio", e)
                _playbackError.value = "Unable to play translated voice audio."
                stop()
            }
        }
    }

    private fun wrapPcmAsWav(
        pcmData: ByteArray,
        sampleRate: Int,
        channels: Int,
        bitsPerSample: Int
    ): ByteArray {
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val blockAlign = channels * bitsPerSample / 8
        val dataSize = pcmData.size
        val chunkSize = 36 + dataSize
        val header = ByteArray(44)
        header[0] = 'R'.code.toByte(); header[1] = 'I'.code.toByte(); header[2] = 'F'.code.toByte(); header[3] = 'F'.code.toByte()
        header[4] = (chunkSize and 0xff).toByte()
        header[5] = ((chunkSize shr 8) and 0xff).toByte()
        header[6] = ((chunkSize shr 16) and 0xff).toByte()
        header[7] = ((chunkSize shr 24) and 0xff).toByte()
        header[8] = 'W'.code.toByte(); header[9] = 'A'.code.toByte(); header[10] = 'V'.code.toByte(); header[11] = 'E'.code.toByte()
        header[12] = 'f'.code.toByte(); header[13] = 'm'.code.toByte(); header[14] = 't'.code.toByte(); header[15] = ' '.code.toByte()
        header[16] = 16; header[17] = 0; header[18] = 0; header[19] = 0 // Subchunk1Size (16 for PCM)
        header[20] = 1; header[21] = 0 // AudioFormat = PCM (1)
        header[22] = channels.toByte(); header[23] = 0
        header[24] = (sampleRate and 0xff).toByte()
        header[25] = ((sampleRate shr 8) and 0xff).toByte()
        header[26] = ((sampleRate shr 16) and 0xff).toByte()
        header[27] = ((sampleRate shr 24) and 0xff).toByte()
        header[28] = (byteRate and 0xff).toByte()
        header[29] = ((byteRate shr 8) and 0xff).toByte()
        header[30] = ((byteRate shr 16) and 0xff).toByte()
        header[31] = ((byteRate shr 24) and 0xff).toByte()
        header[32] = blockAlign.toByte(); header[33] = 0
        header[34] = bitsPerSample.toByte(); header[35] = 0
        header[36] = 'd'.code.toByte(); header[37] = 'a'.code.toByte(); header[38] = 't'.code.toByte(); header[39] = 'a'.code.toByte()
        header[40] = (dataSize and 0xff).toByte()
        header[41] = ((dataSize shr 8) and 0xff).toByte()
        header[42] = ((dataSize shr 16) and 0xff).toByte()
        header[43] = ((dataSize shr 24) and 0xff).toByte()
        return header + pcmData
    }

    fun playFile(id: String, file: File) {
        stop()
        playFileInternal(id, file)
    }

    private fun playFileInternal(id: String, file: File) {
        try {
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .build()
                )
                setDataSource(file.absolutePath)
                setOnCompletionListener {
                    stop()
                }
                setOnErrorListener { _, what, extra ->
                    Log.e("AudioPlayer", "MediaPlayer error what=$what extra=$extra")
                    _playbackError.value = "Audio playback error ($what)."
                    stop()
                    true
                }
                prepare()
                start()
            }
            mediaPlayer = mp
            _playbackState.value = PlaybackState(
                playingId = id,
                isPlaying = true,
                positionMs = 0,
                durationMs = mp.duration.coerceAtLeast(1)
            )
        } catch (e: Exception) {
            Log.e("AudioPlayer", "Failed to play file", e)
            _playbackError.value = "Unable to play recorded audio."
            stop()
        }
    }

    fun refreshProgress() {
        val mp = mediaPlayer ?: return
        if (_playbackState.value.isPlaying) {
            runCatching {
                _playbackState.value = _playbackState.value.copy(
                    positionMs = mp.currentPosition,
                    durationMs = mp.duration.coerceAtLeast(1)
                )
            }
        }
    }

    fun stop() {
        prepareJob?.cancel()
        prepareJob = null
        runCatching {
            if (mediaPlayer?.isPlaying == true) {
                mediaPlayer?.stop()
            }
        }
        runCatching { mediaPlayer?.reset() }
        runCatching { mediaPlayer?.release() }
        mediaPlayer = null
        _playbackState.value = PlaybackState()
    }

    fun clearCachedAudio() {
        stop()
        runCatching {
            context.cacheDir.listFiles()?.forEach { f ->
                if (f.name.startsWith("yv_play_") || f.name.startsWith("yv_voice_")) {
                    f.delete()
                }
            }
            File(context.cacheDir, "shared_audio").deleteRecursively()
        }
    }
}

object AudioShareHelper {
    fun writeTempShareAudioFile(context: Context, postId: String, audioBase64: String): Uri? {
        if (audioBase64.isBlank()) return null
        return runCatching {
            val bytes = Base64.decode(audioBase64, Base64.DEFAULT)
            if (bytes.isEmpty()) return null
            val shareDir = File(context.cacheDir, "shared_audio").apply { mkdirs() }
            val safeId = postId.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(48)
            val audioFile = File(shareDir, "yatrivoice_$safeId.m4a")
            audioFile.writeBytes(bytes)
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", audioFile)
        }.onFailure { err ->
            Log.e("AudioShareHelper", "Failed preparing shared audio file", err)
        }.getOrNull()
    }
}

object ImageCompressor {
    private fun computeInSampleSize(width: Int, height: Int, reqMaxDim: Int): Int {
        var inSampleSize = 1
        if (height > reqMaxDim || width > reqMaxDim) {
            val halfHeight = height / 2
            val halfWidth = width / 2
            while ((halfHeight / inSampleSize) >= reqMaxDim && (halfWidth / inSampleSize) >= reqMaxDim) {
                inSampleSize *= 2
            }
        }
        return inSampleSize.coerceAtLeast(1)
    }

    private fun readExifRotationDegrees(context: Context, uri: Uri): Int {
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val exif = android.media.ExifInterface(input)
                when (exif.getAttributeInt(
                    android.media.ExifInterface.TAG_ORIENTATION,
                    android.media.ExifInterface.ORIENTATION_NORMAL
                )) {
                    android.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90
                    android.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180
                    android.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270
                    else -> 0
                }
            } ?: 0
        }.getOrDefault(0)
    }

    private fun decodeSampledScaledBitmap(context: Context, uri: Uri, maxDim: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        } ?: return null
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, maxDim)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val sampled = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: return null

        val rotation = readExifRotationDegrees(context, uri)
        val oriented = if (rotation != 0) {
            val matrix = android.graphics.Matrix().apply { postRotate(rotation.toFloat()) }
            val rotated = Bitmap.createBitmap(sampled, 0, 0, sampled.width, sampled.height, matrix, true)
            if (rotated != sampled) sampled.recycle()
            rotated
        } else {
            sampled
        }

        val scale = minOf(maxDim.toFloat() / oriented.width, maxDim.toFloat() / oriented.height, 1f)
        if (scale >= 1f) return oriented
        val targetW = (oriented.width * scale).toInt().coerceAtLeast(1)
        val targetH = (oriented.height * scale).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(oriented, targetW, targetH, true)
        if (scaled != oriented) oriented.recycle()
        return scaled
    }

    suspend fun compressUriToBase64(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
        try {
            val scaled = decodeSampledScaledBitmap(context, uri, maxDim = 640) ?: return@withContext null
            var quality = 74
            var encoded: String
            try {
                do {
                    val out = ByteArrayOutputStream()
                    scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
                    encoded = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                    quality -= 12
                } while (encoded.length > 120_000 && quality >= 30)
            } finally {
                scaled.recycle()
            }
            if (encoded.length > 150_000) null else encoded
        } catch (e: Exception) {
            Log.e("ImageCompressor", "Failed to compress image", e)
            null
        }
    }

    suspend fun compressAvatarToDataUri(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
        try {
            val candidateDims = listOf(256, 160)
            for (dim in candidateDims) {
                val scaled = decodeSampledScaledBitmap(context, uri, maxDim = dim) ?: return@withContext null
                var quality = 78
                var encoded = ""
                try {
                    do {
                        val out = ByteArrayOutputStream()
                        scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
                        val b64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                        encoded = "data:image/jpeg;base64,$b64"
                        quality -= 12
                    } while (encoded.length > 140_000 && quality >= 24)
                } finally {
                    scaled.recycle()
                }
                if (encoded.length <= 180_000) return@withContext encoded
            }
            null
        } catch (e: Exception) {
            Log.e("ImageCompressor", "Failed to compress profile avatar", e)
            null
        }
    }
}
