---
name: memory-distill
description: Use when ending a topic, when the user asks 提炼/总结/归档/记忆, or during the weekly review — to turn a conversation into topic cards, verbatim sparks, facts, decisions and terms with provenance. Not for reading long transcripts (use grep/read on index first).
---

# memory-distill — 会话提炼流程

## 何时用
- 用户说"提炼/总结/归档/记下来"
- 一个话题结束（主动问一句）
- 每周复盘时批量处理上周会话

## 步骤
0. **重导当前会话**：`node /sdcard/Download/外参系统/tools/export-session.mjs`（保持数据层为最新快照）。
1. **定范围**：确认要提炼的会话（session id 或 话题范围），别默认全量。
2. **读原料**：优先用已有索引定位；需要原文时按行号局部读。
   本地会话解压示例：`node -e 'const z=require("zlib"),f=require("fs");process.stdout.write(z.zstdDecompressSync(f.readFileSync(process.argv[1])).toString())' <session.v4.jsonl.zstd>`
3. **按去向判定抽取**（一份内容可产出多种资产）：
   - 反复用到的流程 → 技能候选（/sdcard/Download/外参系统/数字资产层/candidates/）
   - 事实/偏好/状态 → facts（带 source+date+confidence）
   - 决策+理由 → decisions（带复查条件）
   - 概念/方法 → methods 或 kbase
   - 未决事项 → open-loops
   - 自定义术语 → /sdcard/Download/外参系统/知识库层/术语表.md（原词+定义+来源+对齐状态）
   - 用户原话 → 火花摘录（逐字，不改写）
4. **去重/冲突**：与已有条目比对；冲突标 [conflict]，不覆盖。
5. **写索引**：更新 /sdcard/Download/外参系统/知识库层/记忆索引.md（一行一条）。
6. **质检**：每条都有来源？置信度标了？敏感信息剔除了？

## 纪律
- 无来源不写；推断不写成事实；用户原话不改写。
- 不写账号/密码/住址/证件。
- 卡片 = 主题脉络 + 核心资产 + 火花 + 对接 + 待办（参考 cards/会话卡-外参诞生史.md）。
- 一次只提炼一个话题；批量时逐份处理，最后统一归并。
