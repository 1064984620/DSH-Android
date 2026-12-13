---
name: changbai-image
description: Use when 常白 needs images (配图/封面/图标) — 即梦 Seedream 文生图/图生图 via tools/seedream-gen.sh；红线：图生图必须用户授权后才可调用。触发放首位：任何"要一张图/配图"的请求。
---
# changbai-image · 常白生图技能（43 卡执行件 · 外参 2026-12-12）

即梦 Seedream 文生图/图生图：常白创作配图时调用本技能；脚本=tools/seedream-gen.sh（bash 壳+node 传输，零新依赖）。


- 常白产物料需要配图（小说封面/引导图/白标图标/悬浮球图标等）
- 用户点名要图
- 不用时=静默，不预生成

## 前置
1 Key 文件已就位：/sdcard/Download/外参系统/资产/凭据/seedream-key（600 权限，用户提供）——脚本读取，**Key 永不进卡/板/母带/会话输出**
2 生图落位：/sdcard/Download/外参系统/资产/常白生图/YYYYMMDD/<任务名>.png（资产非母带；7 天未引用由常白清理）

## 用法
```
文生图：sh tools/seedream-gen.sh "<提示词>" [宽x高] [任务名]
图生图：sh tools/seedream-gen.sh "<提示词>" [宽x高] <参考图路径> <任务名> --authorized
缺省 1024x1024；模型 doubao-seedream-5-5-261028，response_format=url
```

## 红线（A3 硬规则）
- 参考图=用户照片改图：**必须先问用户、拿到明确授权**，才允许加 --authorized 调用
- 无授权=脚本直接拒绝（exit 3），不得绕过
- 生图结果不进母带、不挂记忆；提示词若含用户隐私须先脱敏

## 错误处理
- 无 Key 文件 → exit 2，提示用户提供（不猜 Key）
- 接口失败 → 打印 HTTP 码与官方错误信息，不重试超过 1 次
- 网络失败 → 报错即停，不静默

## 验收断言（43 卡 A1-A4）
```
A1 首图生成成功且落位 资产/常白生图/YYYYMMDD/ ✓（Key 到位后实测）
A2 Key 文件 600 权限且不出现在任何卡/记忆/会话输出中（脚本只读不打印）
A3 图生图=先问授权再调用（脚本机械闸 --authorized）
A4 qp-check 8/8 不受影响（本件纯文件层，无引擎改动）
```

## 未核项
1 图生图 image 字段=数组 data URI（[`data:image/jpeg;base64,…`]），已实测核 [据:凌越 20:5x 修复实测]
2 ark.cn-beijing.volces.com 免费额度与 50 IPM 限流实际值
3 注：bash 工具的 node/curl 出网不走引擎白名单 dispatcher（独立进程）——白名单覆盖面盲区已记 134 卡相关，此处不依赖加域
