package dev.tilenote.app.recording

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import java.io.File
import java.util.UUID

/**
 * Records a voice note straight into app-private media storage. The caller owns the
 * lifecycle: start, then either stop (keeps the file on success) or cancel (deletes it).
 * No background service, no cloud, no upload.
 */
class VoiceNoteRecorder(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var output: File? = null
    private var startedAt = 0L

    val isRecording: Boolean get() = recorder != null

    val elapsedMs: Long
        get() = if (isRecording) System.currentTimeMillis() - startedAt else 0L

    /** Starts a new recording. Throws when the microphone is unavailable. */
    fun start() {
        check(recorder == null) { "A recording is already running." }
        val dir = File(context.filesDir, "media").apply { mkdirs() }
        val file = File(dir, "voice-${UUID.randomUUID()}.m4a")
        val created = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
        try {
            created.setAudioSource(MediaRecorder.AudioSource.MIC)
            created.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            created.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            created.setAudioSamplingRate(44_100)
            created.setAudioEncodingBitRate(96_000)
            created.setOutputFile(file.absolutePath)
            created.prepare()
            created.start()
        } catch (error: Exception) {
            created.release()
            file.delete()
            throw error
        }
        recorder = created
        output = file
        startedAt = System.currentTimeMillis()
    }

    /**
     * Stops and returns the file with its measured duration. Returns null (and deletes the
     * file) when the recorder produced nothing usable, e.g. a tap shorter than the codec
     * needs.
     */
    fun stop(): Pair<File, Long>? {
        val active = recorder ?: return null
        val file = output
        val duration = elapsedMs
        recorder = null
        output = null
        startedAt = 0L
        try {
            active.stop()
        } catch (error: RuntimeException) {
            active.release()
            file?.delete()
            throw error
        }
        active.release()
        if (file == null || !file.exists() || file.length() < 512L) {
            file?.delete()
            return null
        }
        return file to duration
    }

    fun cancel() {
        val active = recorder
        val file = output
        recorder = null
        output = null
        startedAt = 0L
        if (active != null) {
            try {
                active.stop()
            } catch (_: RuntimeException) {
                Unit
            }
            active.release()
        }
        file?.delete()
    }
}
