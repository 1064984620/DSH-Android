package io.github.jackwener.dsh.feature.voice

/**
 * B9④ KWS 引擎接口：唤醒回调/开关/关键词。
 * 换引擎（openWakeWord 等）只换实现，App 壳不动。
 */
interface KwsEngine {
    /** 开始监听；回调给出命中的关键词（去抖由调用方做）。失败返回 false。 */
    fun start(onWake: (keyword: String) -> Unit): Boolean
    fun stop()
    val isRunning: Boolean
}
