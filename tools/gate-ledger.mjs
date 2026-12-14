#!/usr/bin/env node
// gate-ledger.mjs v0.1（2026-12-14 外参 · 未核草稿，待凌越在构建机实测）
// 用途：出包闸门——本次构建动过的类，必须在 134 卡「当批回填段」里登记对应补丁号/批次号。
// 用法：node gate-ledger.mjs --repo <仓库路径> --base <基线 tag/commit> --batch r45 --card <134 卡路径>
// 退出码：0 通过；1 未登记（打印缺哪类）；2 用法/环境错误。
// 判据（可跑的三条）：
//   A  js/patches 工作区必须干净（git status --porcelain 为空）；
//   B  diff 里出现的每个 js/patches/NN-*.patch，其编号 NN 必须出现在当批段文本里；
//   C  app/**/*.kt 或 assets/** 有改动时，当批段必须出现对应类词（UI/app/资源/资产 任一）。
// 自检：node gate-ledger.mjs --selftest

import { execFileSync } from 'node:child_process'
import { readFileSync } from 'node:fs'

const CLASSES = [
  { id: 'engine', prefixes: ['js/patches/', 'js/engine/', 'js/packages/'], words: ['引擎', 'patch'] },
  { id: 'app', prefixes: ['app/'], words: ['UI', 'app', 'App'] },
  { id: 'assets', prefixes: ['assets/', 'app/src/main/assets/'], words: ['资源', '资产'] },
  { id: 'ci', prefixes: ['.github/'], words: ['CI', 'workflow'] },
]

export function classify(diffLines) {
  const hits = new Map() // classId -> Set(path)
  for (const line of diffLines) {
    const p = line.split('\t').pop()?.trim()
    if (!p || p === 'path' || line.startsWith('status')) continue
    for (const c of CLASSES) {
      if (c.prefixes.some(pre => p.startsWith(pre))) {
        if (!hits.has(c.id)) hits.set(c.id, new Set())
        hits.get(c.id).add(p)
      }
    }
  }
  return hits
}

export function patchNumbers(paths) {
  return [...paths].map(p => (p.match(/(\d{2})-[^/]+\.patch$/) ?? [])[1]).filter(Boolean)
}

// 当批段：从含 batch 关键词的标题行起，到下一个 "## " 标题前
export function batchSection(card, batch) {
  const lines = card.split('\n')
  const start = lines.findIndex(l => l.startsWith('## ') && l.includes(batch))
  if (start < 0) return null
  let end = lines.length
  for (let i = start + 1; i < lines.length; i++) if (lines[i].startsWith('## ')) { end = i; break }
  return lines.slice(start, end).join('\n')
}

export function check(diffLines, card, batch) {
  const errors = []
  const hits = classify(diffLines)
  const sec = batchSection(card, batch)
  if (sec === null) { errors.push(`134 卡里找不到当批段「${batch}」`); return { errors, hits } }
  const secLower = sec.toLowerCase()
  for (const [id, paths] of hits) {
    const c = CLASSES.find(x => x.id === id)
    if (id === 'engine') {
      // 登记段必须以行首编号列出补丁（"28 user-stop..."），不能靠正文里顺带出现一个数字。
      const listed = new Set([...sec.matchAll(/^\s*(\d{2})\s+\S/gm)].map(m => m[1]))
      for (const n of patchNumbers(paths)) {
        if (!listed.has(n)) errors.push(`补丁 ${n} 没在「${batch}」段以行首编号登记`)
      }
    } else {
      const ok = c.words.some(w => secLower.includes(w.toLowerCase()))
      if (!ok) errors.push(`改动类 ${id} 没在「${batch}」段出现对应词（${c.words.join('/')}）`)
    }
  }
  return { errors, hits }
}

function selftest() {
  const diffLines = [
    'status\t+add\t-del\tpath',
    'added\t86\t0\tjs/patches/25-net-egress-whitelist.patch',
    'added\t100\t0\tapp/src/main/java/io/github/jackwener/dsh/BoardActivity.kt',
    'modified\t5\t1\tapp/src/main/assets/kernel/AGENTS.md',
  ]
  const card = '## r44 回填\n资源类 B1/B4；UI 类 B7（本节故意不写补丁号）\n## r50 回填\n25 已登记，UI/资源均登记'
  const a = check(diffLines, card, 'r44')
  const b = check(diffLines, card, 'r50')
  const ok = a.errors.length > 0 && a.errors.some(e => e.includes('25')) && b.errors.length === 0
  console.log(ok ? 'SELFTEST OK' : 'SELFTEST FAIL')
  if (!ok) console.log(JSON.stringify({ a: a.errors, b: b.errors }, null, 2))
  return ok
}

function main() {
  const argv = process.argv.slice(2)
  if (argv.includes('--selftest')) process.exit(selftest() ? 0 : 1)
  const arg = k => { const i = argv.indexOf('--' + k); return i >= 0 ? argv[i + 1] : undefined }
  const repo = arg('repo'), base = arg('base'), batch = arg('batch'), cardPath = arg('card')
  if (!repo || !base || !batch || !cardPath) {
    console.error('用法: node gate-ledger.mjs --repo <path> --base <tag> --batch r45 --card <134.md>')
    process.exit(2)
  }
  try {
    const dirty = execFileSync('git', ['-C', repo, 'status', '--porcelain', 'js/patches'], { encoding: 'utf8' }).trim()
    if (dirty) { console.error('闸门A失败: js/patches 工作区不干净\n' + dirty); process.exit(1) }
    const diff = execFileSync('git', ['-C', repo, 'diff', '--stat', `${base}..HEAD`], { encoding: 'utf8' })
    const card = readFileSync(cardPath, 'utf8')
    const { errors, hits } = check(diff.split('\n'), card, batch)
    console.log('改动类:', [...hits.keys()].join(', ') || '无')
    if (errors.length) { console.error('闸门B/C失败:\n- ' + errors.join('\n- ')); process.exit(1) }
    console.log('闸门通过')
  } catch (e) {
    console.error('闸门环境错误: ' + (e.stderr?.toString() || e.message))
    process.exit(2)
  }
}

if ((process.argv[1] ?? '').endsWith('gate-ledger.mjs')) main()
