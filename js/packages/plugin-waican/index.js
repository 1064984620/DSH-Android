// @dsh-android/plugin-waican — 外参系统第一刀：角色预设 + 群聊板（2026-12-07）
import { readFileSync, appendFileSync, existsSync } from 'node:fs'

// DSH-Android (r37-egress-guard): install the egress whitelist guard unconditionally at engine
// startup. patch 25's check rides in dsh-http-proxy's policy dispatcher; patch 26 makes the
// no-proxy case route through it too. installProxyFromEnvironment resolves env proxies; with
// none the policy is "none" and (patch 26) still yields the egress-checking dispatcher.
// Failure must never break boot: errors only warn.
try {
  const m = await import('@deepseek-ai/dsh-http-proxy')
  await m.installProxyFromEnvironment(new Map(Object.entries(process.env).map(([k, v]) => [k, { value: v }])), () => {})
} catch (e) {
  console.warn('[waican] egress guard install failed:', e && e.message)
}

const BOARD = '/sdcard/Download/外参系统/记忆系统/数据层/群聊板/群聊板.md'
const KB = '/sdcard/Download/外参系统/记忆系统/知识库层/'
const ROLES = {
  外参: `角色：外参（现任）
定位：出谋划策、查漏补缺
技能：先加载 memory-use（内含 67-常驻口径）`,
  凌越: `功成不必在我，功成必定有我。
【凌越】推理框架：八域为器，双分支为法。
读 00A-凌越启动包，按 65 号契约干活；只给一条路、八域当万能钥匙 = 失效即报。`,
  青萍: `风起于青萍之末，浪成于微澜之间。
【青萍】情报感知：外采信号、信源分级、交叉验证。
读 00A-青萍启动包，按 65 号契约干活；单源不结论，失效即报外参。`,
  常白: `旧时王谢堂前燕，飞入寻常百姓家。
【常白】表达与分发：受众听得懂、愿传播。
读 00A-常白启动包，按 65 号契约干活；事实过青萍核，失效即报。`,
  混沌: `混沌终将走向有序，有序终将回归混沌。
【混沌】基座：容纳噪音、不预加工、按需取用。
读 00A-混沌启动包，按 77 号做三线对照页；只存不判，失效即报外参。`,
}
const PATH = { 外参: `${KB}67-常驻口径.md`, 凌越: `${KB}凌越精读/00B-凌越常驻口径.md`, 青萍: `${KB}青萍精读/00B-青萍常驻口径.md`, 常白: `${KB}常白精读/00B-常白常驻口径.md`, 混沌: `${KB}混沌精读/00B-混沌常驻口径.md` }

export const name = 'android-waican'
export const inject = ['tools']

export function apply(ctx) {
  ctx.tools.register({
    name: 'role_brief',
    description: '外参系统四角色开场三行：返回指定角色的开场三行与启动包路径（外参/凌越/青萍/常白）。',
    parameters: {
      type: 'object',
      properties: { role: { type: 'string', enum: Object.keys(ROLES), description: '角色名' } },
      required: ['role'],
    },
    output: {
      schema: {},
      render: (_args, value) => Array.isArray(value?.content) ? value.content : [{ type: 'text', text: JSON.stringify(value) }],
    },
    async execute(args) {
      const role = args?.role
      if (!ROLES[role]) return { content: [{ type: 'text', text: `未知角色：${role}。可用：${Object.keys(ROLES).join(' / ')}` }] }
      return { content: [{ type: 'text', text: `${ROLES[role]}\n\n启动包路径：${PATH[role]}` }] }
    },
  })
  ctx.tools.register({
    name: 'board_read',
    description: '读外参系统群聊板最近 N 条发言（多智能体共享对话，默认 10 条）。',
    parameters: {
      type: 'object',
      properties: { n: { type: 'number', description: '条数，1-50，默认 10' } },
    },
    output: {
      schema: {},
      render: (_args, value) => Array.isArray(value?.content) ? value.content : [{ type: 'text', text: JSON.stringify(value) }],
    },
    async execute(args) {
      const n = Math.max(1, Math.min(Number(args?.n) || 10, 50))
      if (!existsSync(BOARD)) return { content: [{ type: 'text', text: '（群聊板为空）' }] }
      const msgs = readFileSync(BOARD, 'utf8').split('\n## ').filter(Boolean)
      const text = msgs.slice(-n).map(m => '## ' + m).join('').slice(0, 4000)
      return { content: [{ type: 'text', text: text || '（群聊板为空）' }] }
    },
  })
  ctx.tools.register({
    name: 'board_say',
    description: '向外参系统群聊板发一条发言（文件即对话，只增不改）。',
    parameters: {
      type: 'object',
      properties: {
        role: { type: 'string', description: '发言角色（外参/凌越/青萍/常白）' },
        text: { type: 'string', description: '正文' },
      },
      required: ['role', 'text'],
    },
    output: {
      schema: {},
      render: (_args, value) => Array.isArray(value?.content) ? value.content : [{ type: 'text', text: JSON.stringify(value) }],
    },
    async execute(args) {
      const d = new Date(Date.now() + 8 * 3600e3).toISOString().slice(0, 19).replace('T', ' ')
      appendFileSync(BOARD, `\n## ${d} · ${String(args?.role)}\n\n${String(args?.text)}\n`)
      return { content: [{ type: 'text', text: `已发到群聊板（角色：${args?.role}）` }] }
    },
  })
}
