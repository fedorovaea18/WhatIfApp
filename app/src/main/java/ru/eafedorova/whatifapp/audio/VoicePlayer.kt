package ru.eafedorova.whatifapp.audio

import android.media.AudioAttributes
import android.media.MediaPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

class VoicePlayer {

    private var player: MediaPlayer? = null
    private var currentPath: String? = null

    private var playbackStartTime = 0L

    private val _position = MutableStateFlow(0)
    val position: StateFlow<Int> = _position.asStateFlow()

    private val _duration = MutableStateFlow(0)
    val duration: StateFlow<Int> = _duration.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private var progressJob: Job? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    fun play(filePath: String, onComplete: () -> Unit = {}) {
        android.util.Log.d("VoicePlayer", "play called: $filePath, currentPath=$currentPath")

        if (currentPath == filePath && player != null) {
            if (_isPlaying.value) return
            try {
                player?.start()
                playbackStartTime = System.currentTimeMillis()
                _isPlaying.value = true
                startProgressUpdates()
            } catch (e: Exception) {
                android.util.Log.e("VoicePlayer", "resume same file error", e)
                releasePlayer()
                onComplete()
            }
            return
        }

        releasePlayer()

        val file = File(filePath)
        android.util.Log.d("VoicePlayer", "file exists=${file.exists()}, size=${file.length()}")

        if (!file.exists() || file.length() == 0L) {
            android.util.Log.e("VoicePlayer", "file does not exist or is empty")
            onComplete()
            return
        }

        val mp = MediaPlayer().apply {
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
        }
        player = mp
        currentPath = filePath

        mp.setOnCompletionListener {
            android.util.Log.d("VoicePlayer", "onCompletion at pos=${mp.currentPosition}")
            releasePlayer()
            onComplete()
        }

        mp.setOnErrorListener { _, what, extra ->
            android.util.Log.e("VoicePlayer", "onError what=$what extra=$extra")
            releasePlayer()
            onComplete()
            true
        }

        _position.value = 0
        _duration.value = 0
        _isPlaying.value = true

        try {
            mp.setDataSource(filePath)
            val retriever = android.media.MediaMetadataRetriever()
            try {
                retriever.setDataSource(filePath)
                val dur = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)
                android.util.Log.d("VoicePlayer", "retriever duration=$dur")
            } catch (e: Exception) {
                android.util.Log.e("VoicePlayer", "retriever error", e)
            } finally {
                retriever.release()
            }
            mp.prepareAsync()
            mp.setOnPreparedListener { prepared ->
                android.util.Log.d("VoicePlayer", "prepared, duration=${prepared.duration}")
                try {
                    prepared.start()
                    playbackStartTime = System.currentTimeMillis()
                    _duration.value = prepared.duration
                    _position.value = 0
                    startProgressUpdates()
                } catch (e: Exception) {
                    android.util.Log.e("VoicePlayer", "start after prepare error", e)
                    releasePlayer()
                    onComplete()
                }
            }
        } catch (e: Exception) {
            android.util.Log.e("VoicePlayer", "play error", e)
            releasePlayer()
            onComplete()
        }
    }

    fun pause() {
        val mp = player ?: return
        if (mp.isPlaying) {
            mp.pause()
            _isPlaying.value = false
            stopProgressUpdates()
        }
    }

    fun resume() {
        val mp = player ?: return
        if (!mp.isPlaying) {
            mp.start()
            _isPlaying.value = true
            startProgressUpdates()
        }
    }

    fun stop() {
        android.util.Log.d("VoicePlayer", "stop() called")
        releasePlayer()
    }

    fun isCurrentFile(filePath: String): Boolean = currentPath == filePath

    private fun releasePlayer() {
        android.util.Log.d("VoicePlayer", "releasePlayer() called, currentPath=$currentPath")
        stopProgressUpdates()
        val mp = player
        player = null
        currentPath = null
        if (mp != null) {
            try {
                if (mp.isPlaying) mp.stop()
            } catch (_: IllegalStateException) {
            }
            try {
                mp.reset()
            } catch (_: IllegalStateException) {
            }
            mp.release()
        }
        _isPlaying.value = false
        _position.value = 0
        _duration.value = 0
    }

    private fun startProgressUpdates() {
        stopProgressUpdates()
        progressJob = scope.launch {
            while (true) {
                val mp = player ?: break
                if (!mp.isPlaying && _position.value > 0) {
                    break
                }
                val elapsed = (System.currentTimeMillis() - playbackStartTime).toInt()
                val pos = elapsed.coerceAtMost(_duration.value)
                _position.value = pos
                android.util.Log.d("VoicePlayer", "progress elapsed=$elapsed pos=$pos duration=${_duration.value}")
                delay(100)
            }
        }
    }

    private fun stopProgressUpdates() {
        progressJob?.cancel()
        progressJob = null
    }
}