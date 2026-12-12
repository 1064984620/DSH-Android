package io.github.jackwener.dsh

import android.annotation.SuppressLint
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * 会议模式群聊会话栏（D2 · 114 卡）：WebView + assets/board 静态前端。
 * 打开方式：主界面侧栏「会议栏」（r33 起）；dsh-android://board 深链保留。
 * 数据源 = 群聊板文件：只读 + 追加，与引擎 board_say 同格式、同文件。
 *
 * r33（115 卡）：①键盘让位（系统边衬区：顶部状态栏、底部 IME）②板文件变更推送（零轮询）
 * ③桥加 boardFinish 供页面 ← 按钮返回。
 */
class BoardActivity : ComponentActivity() {

    private val boardFile = File("/sdcard/Download/外参系统/记忆系统/数据层/群聊板/群聊板.md")
    private val handler = Handler(Looper.getMainLooper())
    private var web: WebView? = null
    private var lastMtime = 0L
    private val poller = object : Runnable {
        override fun run() {
            val m = if (boardFile.exists()) boardFile.lastModified() else 0L
            if (m != lastMtime) {
                lastMtime = m
                web?.evaluateJavascript("window.__boardChanged && window.__boardChanged()", null)
            }
            handler.postDelayed(this, 1200)
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val w = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
        }
        w.addJavascriptInterface(BoardBridge(), "dsh")
        w.loadUrl("file:///android_asset/board/index.html")
        web = w
        val root = FrameLayout(this)
        root.addView(w, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        // r33：edge-to-edge 下 adjustResize 不再缩小窗口，须手动消费边衬区——
        // 顶部让出状态栏（治标题被状态栏压住），底部让出 IME（治键盘盖住输入框）。
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            v.setPadding(0, bars.top, 0, maxOf(bars.bottom, ime.bottom))
            insets
        }
        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        lastMtime = 0L
        handler.removeCallbacks(poller)
        handler.post(poller)
    }

    override fun onPause() {
        handler.removeCallbacks(poller)
        super.onPause()
    }

    inner class BoardBridge {
        /** 读最近 n 条发言（格式与 board.mjs「看」一致；上限 50 条）。 */
        @JavascriptInterface
        fun boardRead(n: Int): String {
            if (!boardFile.exists()) return ""
            val msgs = boardFile.readText().split("\n## ").filter { it.isNotBlank() }
            val take = msgs.takeLast(n.coerceIn(1, 50))
            return "## " + take.joinToString("\n## ")
        }

        /** 追加一条发言（格式与 board.mjs「说」一致）。 */
        @JavascriptInterface
        fun boardSay(role: String, text: String): String {
            val r = role.ifBlank { "用户" }
            val t = text.trim().trimEnd()
            if (t.isBlank()) return "空消息，未发送"
            val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("Asia/Shanghai")
            }
            val line = "\n## ${fmt.format(Date())} · $r\n\n$t\n"
            boardFile.parentFile?.mkdirs()
            boardFile.appendText(line)
            return "已发到群聊板"
        }

        /** 页内 ← 按钮：关闭会议栏回主界面。 */
        @JavascriptInterface
        fun boardFinish() {
            runOnUiThread { finish() }
        }
    }
}
