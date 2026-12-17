package com.example.util

import android.content.Context
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.util.Log
import java.io.File
import java.util.UUID

open class AudioRecorderManager(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var player: MediaPlayer? = null
    private var currentFilePath: String? = null
    private var cachedDurationMs: Long = 0L
    private var currentSpeed: Float = 1.0f

    var isRecording: Boolean = false
        protected set
    var isPaused: Boolean = false
        protected set

    open fun startRecording(): Result<String> = runCatching {
        stopPlayback()
        releaseRecorder()
        val audioDir = File(context.filesDir, "audio_notes").apply { mkdirs() }
        val file = File(audioDir, "rec_${UUID.randomUUID().toString().take(8)}.m4a")
        val mediaRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
        mediaRecorder.apply {
            setAudioSource(MediaRecorder.AudioSource.MIC)
            setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            setAudioEncodingBitRate(96_000)
            setAudioSamplingRate(44_100)
            setOutputFile(file.absolutePath)
            prepare()
            start()
        }
        recorder = mediaRecorder
        currentFilePath = file.absolutePath
        isRecording = true
        isPaused = false
        file.absolutePath
    }.onFailure {
        Log.e("AudioRecorderManager", "Failed to start recording", it)
        releaseRecorder()
    }

    open fun pauseRecording(): Boolean {
        if (!isRecording || isPaused) return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            runCatching {
                recorder?.pause()
                isPaused = true
                true
            }.getOrDefault(false)
        } else {
            false
        }
    }

    open fun resumeRecording(): Boolean {
        if (!isRecording || !isPaused) return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            runCatching {
                recorder?.resume()
                isPaused = false
                true
            }.getOrDefault(false)
        } else {
            false
        }
    }

    open fun stopRecording(): String? {
        val path = currentFilePath
        runCatching {
            recorder?.stop()
        }
        releaseRecorder()
        return path
    }

    open fun sampleNormalizedAmplitude(): Float {
        if (!isRecording || isPaused) return 0f
        val maxAmp = runCatching { recorder?.maxAmplitude ?: 0 }.getOrDefault(0)
        return (maxAmp / 16000f).coerceIn(0.05f, 1f)
    }

    open fun playFile(
        filePath: String,
        startPositionMs: Long = 0L,
        speed: Float = 1.0f,
        onCompleted: () -> Unit
    ): Result<Unit> = runCatching {
        stopPlayback()
        currentSpeed = speed.coerceIn(0.5f, 2.5f)
        val mediaPlayer = MediaPlayer().apply {
            setDataSource(filePath)
            prepare()
            cachedDurationMs = duration.toLong().coerceAtLeast(0L)
            if (startPositionMs > 0L) {
                val target = startPositionMs.coerceIn(0L, cachedDurationMs.coerceAtLeast(startPositionMs))
                seekTo(target.toInt())
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && currentSpeed != 1.0f) {
                runCatching {
                    playbackParams = playbackParams.setSpeed(currentSpeed)
                }
            }
            setOnCompletionListener {
                onCompleted()
            }
            start()
        }
        player = mediaPlayer
    }

    open fun pausePlayback(): Boolean {
        return runCatching {
            val p = player ?: return false
            if (p.isPlaying) {
                p.pause()
                true
            } else {
                false
            }
        }.getOrDefault(false)
    }

    open fun resumePlayback(): Boolean {
        return runCatching {
            val p = player ?: return false
            if (!p.isPlaying) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    runCatching {
                        p.playbackParams = p.playbackParams.setSpeed(currentSpeed)
                    }
                }
                p.start()
                true
            } else {
                true
            }
        }.getOrDefault(false)
    }

    open fun seekTo(positionMs: Long): Boolean {
        return runCatching {
            val p = player ?: return false
            val maxDur = p.duration.toLong().takeIf { it > 0L } ?: Long.MAX_VALUE
            val clamped = positionMs.coerceIn(0L, maxDur).toInt()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                p.seekTo(clamped.toLong(), MediaPlayer.SEEK_CLOSEST)
            } else {
                p.seekTo(clamped)
            }
            true
        }.getOrDefault(false)
    }

    open fun setPlaybackSpeed(speed: Float): Boolean {
        currentSpeed = speed.coerceIn(0.5f, 2.5f)
        val p = player ?: return true
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            runCatching {
                val wasPlaying = p.isPlaying
                p.playbackParams = p.playbackParams.setSpeed(currentSpeed)
                if (!wasPlaying && p.isPlaying) {
                    p.pause()
                }
                true
            }.getOrDefault(false)
        } else {
            false
        }
    }

    open fun getCurrentPositionMs(): Long {
        return runCatching {
            player?.currentPosition?.toLong()?.coerceAtLeast(0L) ?: 0L
        }.getOrDefault(0L)
    }

    open fun getDurationMs(): Long {
        return runCatching {
            player?.duration?.toLong()?.takeIf { it > 0L } ?: cachedDurationMs
        }.getOrDefault(cachedDurationMs)
    }

    open fun isPlaying(): Boolean {
        return runCatching { player?.isPlaying == true }.getOrDefault(false)
    }

    open fun stopPlayback() {
        runCatching {
            player?.stop()
        }
        runCatching {
            player?.release()
        }
        player = null
        cachedDurationMs = 0L
    }

    open fun releaseRecorder() {
        runCatching { recorder?.release() }
        recorder = null
        isRecording = false
        isPaused = false
    }

    open fun releaseAll() {
        releaseRecorder()
        stopPlayback()
    }
}
