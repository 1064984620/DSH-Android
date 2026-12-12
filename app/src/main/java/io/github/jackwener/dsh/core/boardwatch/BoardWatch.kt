package io.github.jackwener.dsh.core.boardwatch

import android.content.SharedPreferences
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
 * 红线（用户批）：仅板消息正文首行含 @角色 时注入；注入=原文引用+「（板派单）」标记；
 * 不得注入用户未发的指令；无 @ 不注入。
 * r35 修复（2026-12-10 外参 · 06:2x 旧单重放事故）：lastMtime/lastBytes 原只存内存，
 * 进程重启即清零 → 重启后把整块板文件当新内容全量重放（去重后 16 条历史旧单漏进五会话）。
 * 修法=状态持久化到 SharedPreferences，启动载入、每次变更后落盘；板文件在进程死亡期被改
 * 也能按 saved bytes 续读。回滚=删 prefs 三处（载入/保存/挂载参数）。
 */
object BoardWatch {
    private const val TAG = "BoardWatch"
    private const val PREFS = "boardwatch-state"
    private const val BOARD = "/sdcard/Download/外参系统/记忆系统/数据层/群聊板/群聊板.md"
    private val ROLES = setOf("外参", "凌越", "青萍", "常白", "混沌")
    private const val POLL_MS = 1200L
    private const val DEBOUNCE_MS = 2000L
    private const val MAX_MESSAGE = 4000

    fun start(scope: CoroutineScope, store: SessionStore, dao: SessionDao, prefs: SharedPreferences) {
        scope.launch {
            var firstBoot = !prefs.contains("mtime")   // 首启=无持久基线：跳过全部历史，防新会话被整板重放（凌越 06:34 查漏采纳）
            var lastMtime = prefs.getLong("mtime", 0L)
            var lastBytes = prefs.getLong("bytes", 0L)
            while (true) {
                delay(POLL_MS)
                val f = File(BOARD)
                if (!f.exists()) continue
                val m = f.lastModified()
                if (m == lastMtime) continue
                lastMtime = m
                delay(DEBOUNCE_MS)
                val len = f.length()
                if (firstBoot) {
                    firstBoot = false
                    lastBytes = len
                    save(prefs, lastMtime, lastBytes)
                    continue
                }
                if (len <= lastBytes) { lastBytes = len; save(prefs, lastMtime, lastBytes); continue }
                val tail = runCatching {
                    f.inputStream().use { it.skip(lastBytes); it.readBytes().toString(Charsets.UTF_8) }
                }.getOrElse { lastBytes = len; save(prefs, lastMtime, lastBytes); return@launch }
                lastBytes = len
                save(prefs, lastMtime, lastBytes)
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

    private fun save(prefs: SharedPreferences, mtime: Long, bytes: Long) {
        prefs.edit().putLong("mtime", mtime).putLong("bytes", bytes).apply()
    }

    /** 板格式：## 时间 · 角色 起头；消息正文可含 "## "。切块=「## + 时间戳 + · 角色」。 */
    private fun splitMessages(raw: String): List<String> =
        ("\n" + raw).split(Regex("\\n## (?=\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2} · )"))
            .map { it.trim() }.filter { it.isNotEmpty() }

    /** 仅正文首行找 @角色（55 卡口径；r34 的"前 3 行"会误注入正文提及的 @角色，凌越 06:35 自回响反馈）。
     *  r36-headline-fix：r35 取的是切块首行=时间戳头行（永不含 @）→ 派单全失效 [据:38C 验收 ②]；
     *  改为跳过时间戳头行、取正文首行（空行滤除后 lines[1]）。 */
    private fun roleOf(msg: String): String? {
        val lines = msg.lineSequence().filter { it.isNotBlank() }.toList()
        if (lines.size < 2) return null
        val head = lines[1]   // lines[0]=时间戳头行；lines[1]=正文首行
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
