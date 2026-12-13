package io.github.jackwener.dsh.core.platform

import android.content.Context
import android.os.Environment
import java.io.File

/**
 * B8 包内内核（新用户开箱）：
 * assets/kernel 最小件 → dsh-home（AGENTS+skills）与共享区骨架（启动包/卡/宣传文案）。
 * 判据：dsh-home/AGENTS.md 不存在才拷贝；自用（已有文件）自动跳过，只补缺。
 * 拷贝失败不阻断启动（runCatching）。
 */
object KernelInstaller {
    private val SHARED = Environment.getExternalStorageDirectory()

    /** assets/kernel 相对路径 → 共享区目标（知识库层 之下；AGENTS/skills 走 dsh-home）。 */
    private val NAME = mapOf(
        "卡/19-三定律.md" to "外参精读/19-外参三定律与治理原则.md",
        "卡/65-接口.md" to "外参精读/65-按需加载映射.md",
        "卡/67-口径.md" to "外参精读/67-常驻口径.md",
        "启动包/凌越-00A.md" to "凌越精读/00A-凌越启动包-一页.md",
        "启动包/凌越-00B.md" to "凌越精读/00B-凌越常驻口径.md",
        "启动包/凌越-00C.md" to "凌越精读/00C-凌越种子-v1.md",
        "启动包/青萍-00A.md" to "青萍精读/00A-青萍启动包-一页.md",
        "启动包/外参-39.md" to "外参精读/39-启动包-一页.md",
        "启动包/常白-00A.md" to "常白精读/00A-常白启动包-一页.md",
        "启动包/常白-00O.md" to "常白精读/00O-出厂台词与引导页-常白-v1.md",
        "宣传文案-四角色.md" to "宣传文案-四角色.md",
    )

    private fun target(dshHome: File, asset: String): File = when {
        asset == "AGENTS.md" -> File(dshHome, "AGENTS.md")
        asset.startsWith("skills/") -> File(dshHome, "skills/" + asset.removePrefix("skills/"))
        else -> File(SHARED, "Download/外参系统/记忆系统/知识库层/" + (NAME[asset] ?: asset))
    }

    fun ensure(context: Context) {
        val dshHome = File(context.filesDir, "dsh-home")
        if (File(dshHome, "AGENTS.md").exists()) return
        runCatching {
            val assets = context.assets
            val queue = ArrayDeque<String>()
            queue.add("kernel")
            var copied = 0
            while (queue.isNotEmpty()) {
                val dir = queue.removeFirst()
                for (name in assets.list(dir).orEmpty()) {
                    val p = "$dir/$name"
                    val children = assets.list(p)
                    if (!children.isNullOrEmpty()) { queue.add(p); continue }
                    val out = target(dshHome, p.removePrefix("kernel/"))
                    out.parentFile?.mkdirs()
                    assets.open(p).use { i -> out.outputStream().use { i.copyTo(it) } }
                    copied++
                }
            }
        }
    }
}
