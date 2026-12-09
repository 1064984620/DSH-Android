package io.github.jackwener.dsh.core.boardwatch

import android.util.Log
import io.github.jackwener.dsh.core.data.SessionDao
import io.github.jackwener.dsh.core.session.SessionStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.File

/**
 * 二期路由（60 卡）：板文件变更 → 解析「首行 @角色」→ 向该角色会话注入一条派单消息。
 * 挂载：DshApp.onCreate 的 startup scope（main 进程，App 活着即监听）。
 * 红线（用户批）：仅板消息正文前 3 行含 @角色 时注入；注入=原文引用+「（板派单）」标记；
 * 不得注入用户未发的指令；无 @ 不注入。
 * 引擎 idle 时 store.send → prompt → cancelIdleShutdown 自动拉起（SessionStore.prompt 已核）。
 */
object BoardWatch {
    private const val TAG = "BoardWatch"
    private const val BOARD = "/sdcard/Download/外参系统/数据层/群聊板/群聊板.md"
    private val ROLES = setOf("外参", "凌越", "青萍", "常白", "混沌")
    private const val POLL_MS = 1200L
    private const val DEBOUNCE_MS = 2000L
    private const val MAX_MESSAGE = 4000

    fun start(scope: CoroutineScope, store: SessionStore, dao: SessionDao) {
        scope.launch {
            var lastMtime = 0L
            var lastBytes = 0L
            while (true) {
                delay(POLL_MS)
                val f = File(BOARD)
                if (!f.exists()) continue
                val m = f.lastModified()
                if (m == lastMtime) continue
                lastMtime = m
                delay(DEBOUNCE_MS)
                val len = f.length()
                if (len <= lastBytes) { lastBytes = len; continue }
                val tail = runCatching {
                    f.inputStream().use { it.skip(lastBytes); it.readBytes().toString(Charsets.UTF_8) }
                }.getOrElse { lastBytes = len; return@launch }
                lastBytes = len
                for (msg in splitMessages(tail)) {
                    val role = roleOf(msg) ?: continue
                    val sessionId = findSessionByTitle(dao, role) ?: continue
                    val text = "（板派单）\n$msg"
                    try {
                        store.send(sessionId, text.take(MAX_MESSAGE))
                        Log.i(TAG, "注入 $role($sessionId) ${msg.take(40)}…")
                    } catch (e: Exception) {
                        Log.w(TAG, "注入 $role 失败: ${e.message}")
                    }
                }
            }
        }
    }

    /** 板格式：## 时间 · 角色 起头；消息正文可含 "## "。切块=「## + 时间戳 + · 角色」。 */
    private fun splitMessages(raw: String): List<String> =
        ("\n" + raw).split(Regex("\\n## (?=\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2} · )"))
            .map { it.trim() }.filter { it.isNotEmpty() }

    /** 仅正文前 3 行找 @角色（首行优先）；@用户 不算。 */
    private fun roleOf(msg: String): String? {
        val head = msg.lineSequence().take(3).joinToString(" ")
        for (r in ROLES) if (head.contains("@$r")) return r
        return null
    }

    /** 会话标题=角色名自动匹配（最小开场协议下，新会话标题=首条消息前 40 字=裸角色名）。 */
    private suspend fun findSessionByTitle(dao: SessionDao, role: String): String? {
        val rows = dao.observeTopLevel().first()
        return rows.firstOrNull { it.title.trim() == role }?.id
            ?: rows.firstOrNull { it.title.trim().startsWith(role) && it.title.length <= 8 }?.id
    }
}
