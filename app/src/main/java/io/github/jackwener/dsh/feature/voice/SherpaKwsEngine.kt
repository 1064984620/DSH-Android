package io.github.jackwener.dsh.feature.voice

import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.util.Log
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.KeywordSpotter
import com.k2fsa.sherpa.onnx.KeywordSpotterConfig
import com.k2fsa.sherpa.onnx.OnlineModelConfig
import com.k2fsa.sherpa.onnx.OnlineTransducerModelConfig
import kotlin.concurrent.thread

/**
 * B6 唤醒：sherpa-onnx zipformer-wenetspeech-3.3M（assets/kws，Apache-2.0）。
 * 红线（86 卡八节）：音频仅内存滑窗，不落盘不上传。
 */
class SherpaKwsEngine(private val context: Context) : KwsEngine {
    private var spotter: KeywordSpotter? = null
    @Volatile private var running = false
    @Volatile private var recorder: AudioRecord? = null
    override val isRunning get() = running

    override fun start(onWake: (String) -> Unit): Boolean {
        if (running) return true
        val kws = try {
            KeywordSpotter(
                assetManager = context.assets,
                config = KeywordSpotterConfig(
                    featConfig = FeatureConfig(sampleRate = SAMPLE_RATE, featureDim = 80),
                    modelConfig = OnlineModelConfig(
                        transducer = OnlineTransducerModelConfig(
                            encoder = "kws/encoder-epoch-99-avg-1-chunk-16-left-64.onnx",
                            decoder = "kws/decoder-epoch-99-avg-1-chunk-16-left-64.onnx",
                            joiner = "kws/joiner-epoch-99-avg-1-chunk-16-left-64.onnx",
                        ),
                        tokens = context.assets.open("kws/tokens.txt").bufferedReader().use { it.readText() },
                    ),
                ),
            )
        } catch (e: Throwable) { Log.w(TAG, "init failed", e); return false }
        spotter = kws
        val stream = kws.createStream(KWS_KEYWORDS)
        val rec = try {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION, SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, SAMPLE_RATE * 4,
            ).also { if (it.state != AudioRecord.STATE_INITIALIZED) { it.release(); throw IllegalStateException("mic not ready") } }
        } catch (e: Throwable) { Log.w(TAG, "audio init failed", e); kws.release(); spotter = null; return false }
        recorder = rec
        running = true
        thread(name = "kws-loop") {
            val buf = ShortArray(SAMPLE_RATE / 10) // 100ms
            rec.startRecording()
            try {
                while (running) {
                    val n = rec.read(buf, 0, buf.size)
                    if (n > 0) {
                        val floats = FloatArray(n) { i -> buf[i] / 32768f }
                        stream.acceptWaveform(floats, SAMPLE_RATE)
                        while (kws.isReady(stream)) {
                            val kw = kws.getResult(stream).keyword
                            kws.reset(stream)
                            if (kw.isNotEmpty()) onWake(kw)
                        }
                    }
                }
            } catch (e: Throwable) { Log.w(TAG, "loop error", e) }
            runCatching { rec.stop() }
            rec.release()
        }
        return true
    }

    override fun stop() {
        running = false
        recorder = null
        spotter?.release()
        spotter = null
    }

    companion object {
        private const val TAG = "SherpaKws"
        private const val SAMPLE_RATE = 16000
        /** 主唤醒词「你好凌越」+备选「小凌小凌」并挂（误唤醒两词合计口径，86 卡 B6）。 */
        const val KWS_KEYWORDS = "n ǐ h ǎo l íng y uè @你好凌越/x iǎo l íng x iǎo l íng @小凌小凌"
    }
}
