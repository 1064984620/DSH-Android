package io.github.jackwener.dsh

import android.annotation.SuppressLint
import android.os.Bundle
import android.webkit.JavascriptInterface
import android.webkit.WebView
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * 会议模式群聊会话栏（D2 · 114 卡）：WebView + assets/board 静态前端。
 * 打开方式：dsh-android://board（app_open_link 可调，后续可挂快捷方式）。
 * 数据源 = 群聊板文件：只读 + 追加，与引擎 board_say 同格式、同文件。
 */
class BoardActivity : ComponentActivity() {

    private val boardFile = File("/sdcard/Download/外参系统/数据层/群聊板/群聊板.md")

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val web = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
        }
        web.addJavascriptInterface(BoardBridge(), "dsh")
        web.loadUrl("file:///android_asset/board/index.html")
        setContentView(web)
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
    }
}
