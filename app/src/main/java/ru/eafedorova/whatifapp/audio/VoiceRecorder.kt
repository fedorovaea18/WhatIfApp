package ru.eafedorova.whatifapp.audio

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import androidx.annotation.RequiresApi
import java.io.File

class VoiceRecorder(private val context: Context) {

    private var mediaRecorder: MediaRecorder? = null
    private var currentFile: File? = null
    private var isPaused = false

    fun start(): File? {
        try {
            currentFile = File(context.cacheDir, "record_${System.currentTimeMillis()}.m4a")
            android.util.Log.d("VoiceRecorder", "start: file=${currentFile?.absolutePath}")

            mediaRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }

            mediaRecorder?.setAudioSource(MediaRecorder.AudioSource.MIC)
            mediaRecorder?.setOutputFormat(MediaRecorder.OutputFormat.AAC_ADTS)
            mediaRecorder?.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            mediaRecorder?.setAudioChannels(1)
            mediaRecorder?.setAudioSamplingRate(44100)
            mediaRecorder?.setAudioEncodingBitRate(64000)
            mediaRecorder?.setOutputFile(currentFile?.absolutePath)

            mediaRecorder?.prepare()
            mediaRecorder?.start()
            isPaused = false

            android.util.Log.d("VoiceRecorder", "started OK")
            return currentFile
        } catch (e: Exception) {
            android.util.Log.e("VoiceRecorder", "start error", e)
            return null
        }
    }

    fun stop(): File? {
        try {
            if (isPaused) {
                mediaRecorder?.resume()
                isPaused = false
            }
            mediaRecorder?.stop()
            android.util.Log.d("VoiceRecorder", "stopped OK")
        } catch (e: Exception) {
            android.util.Log.e("VoiceRecorder", "stop error", e)
        }
        try {
            mediaRecorder?.release()
        } catch (e: Exception) {
            e.printStackTrace()
        }
        mediaRecorder = null

        val exists = currentFile?.exists() == true
        val size = currentFile?.length() ?: 0L
        android.util.Log.d("VoiceRecorder", "file exists=$exists size=$size path=${currentFile?.absolutePath}")

        return if (exists && size > 0L) {
            currentFile
        } else {
            currentFile?.delete()
            currentFile = null
            null
        }
    }

    fun cancel() {
        try {
            if (isPaused) {
                mediaRecorder?.resume()
                isPaused = false
            }
            mediaRecorder?.stop()
            mediaRecorder?.release()
        } catch (e: Exception) {
            e.printStackTrace()
        } finally {
            mediaRecorder = null
            currentFile?.delete()
            currentFile = null
            isPaused = false
        }
    }

    fun getAmplitude(): Int {
        return try {
            mediaRecorder?.maxAmplitude ?: 0
        } catch (e: Exception) {
            0
        }
    }

    @RequiresApi(Build.VERSION_CODES.N)
    fun pause() {
        try {
            mediaRecorder?.pause()
            isPaused = true
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    @RequiresApi(Build.VERSION_CODES.N)
    fun resume() {
        try {
            mediaRecorder?.resume()
            isPaused = false
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}