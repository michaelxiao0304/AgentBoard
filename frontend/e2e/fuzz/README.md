# 看板随机乱点（性质测试）框架

借鉴 [bombadil](https://github.com/antithesishq/bombadil) 的性质测试模型：**property（不变量）+ action generator（动作生成器）+ fuzz → reproduce → shrink → inspect** 工作流。

## 组成

| 文件 | 职责 |
|---|---|
| `fuzz.mjs` | 主入口：随机生成动作流、逐步校验不变量、撞破后自动缩减并产出报告 |
| `replay.mjs` | 按动作列表精确重放，用于验证缩减结果是否稳定复现 |
| `selftest.mjs` | **检测器自检**：故意注入每类违规，验证不变量确实会报警（防止假阴性） |
| `lib/random.mjs` | 确定性随机源（mulberry32），同种子同序列 |
| `lib/browser.mjs` | 复用本机已缓存的 Chrome for Testing（`playwright-core`，不下载浏览器） |
| `lib/actions.mjs` | 动作生成器与执行器：点击、连击、双击、切标签、输入怪字符、按键、滚动、悬停、提交、改视口、开任务抽屉、定向 Esc 探针 |
| `lib/properties.mjs` | 不变量提取器与判定规则（页内求值） |
| `lib/session.mjs` | 会话与逐步校验（`evaluateStep` 为主循环与重放共用，避免两套逻辑漂移） |
| `lib/shrink.mjs` | delta debugging 缩减器（几何阶梯前缀裁剪 + ddmin，且只认同一性质） |
| `lib/chaos.mjs` | **状态扰动器**：定期经 API 制造「待认领/已认领/执行中/待人工答复」任务，保证高风险界面路径持续可达 |

## 底线不变量

| id | 含义 | 级别 |
|---|---|---|
| `no-blank-screen` | 页面不得白屏或空壳（根节点、主内容区都需有内容） | critical |
| `no-uncaught-error` | 不得出现未捕获异常或错误浮层 | critical |
| `unexpected-navigation` | 交互过程不得触发整页导航（状态会丢失） | critical |
| `single-dialog` | 同一时刻最多一个业务弹窗（嵌套契约编辑器除外） | critical |
| `no-duplicate-dialog` | 同名弹窗不得叠加出两份 | critical |
| `no-duplicate-cards` | 同一实体不得同时渲染两份卡片（智能体/任务/消息） | critical |
| `no-duplicate-create` | 一次提交不得新建多条记录 | critical |
| `list-matches-api` | 页面卡片集合必须与后端实体一致（不多不少） | critical |
| `single-toast-region` | toast 容器不得重复 | high |
| `max-toast-count` | toast 数量有上限（≤5） | medium |
| `single-view-visible` | 三个视图不得同时可见 | high |
| `escape-closes-overlay` | Escape 必须关闭当前弹层（弹窗或抽屉） | high |
| `no-duplicate-ids` | DOM id 不得重复 | medium |
| `no-horizontal-overflow` | 不得出现横向溢出（装饰性玻璃画布除外，见下） | medium |

判定口径说明：
- 玻璃引擎（第三方 `liquid-glass`）在视口缩放瞬间可能短暂让装饰画布越界，且应用根容器 `overflow-hidden` 会裁掉它、不产生文档滚动——这类越界不计入违规。
- 菜单展开时按 Escape 先关菜单，属分层 UI 的正确行为，不计入违规。

## 使用

```bash
# 启动被测实例（隔离环境，避免污染开发数据）
cd backend && mvn -q -s .mvn/settings.xml spring-boot:run \
  -Dspring-boot.run.arguments="--server.port=8081 --spring.datasource.url=jdbc:h2:file:./data/fuzz"
cd frontend && npm run build && BOARD_API_TARGET=http://localhost:8081 npx vite preview --port 5175

# 检测器自检（改动判定逻辑后必跑）
npm run test:fuzz:selftest -- --url http://localhost:5175

# 运行随机乱点
npm run test:fuzz -- --url http://localhost:5175 --api http://localhost:8081 --steps 1000 --seed 20261218

# 重放缩减后的动作序列
npm run test:fuzz:replay -- --url http://localhost:5175 --actions e2e/fuzz/artifacts/<run>/minimal-actions.json
```

参数：`--steps` 步数、`--seed` 随机种子、`--url` 被测地址、`--api` 被测后端、`--out` 产物目录、`--no-shrink` 跳过缩减、`--headed` 显示浏览器窗口、`--settle` 每步结算等待毫秒。

## 产物

`e2e/fuzz/artifacts/<seed>-<timestamp>/`

- `violation.json` — 违规详情与完整随机序列
- `minimal-actions.json` — 缩减后的最小动作序列
- `report.md` — 人读报告（最小复现步骤 + 原始序列 + 重放命令）
- `violation.png` — 违规瞬间截图
- `clean-run.json` — 无违规时的完整记录

## 已验证的检出能力

变异测试：在修复版上重新注入缺陷后，框架于第 71 步命中 `escape-closes-overlay`，并把 71 步随机操作自动缩减为 **2 步**复现（① 点任务卡打开抽屉 → ② 按 Escape）；修复后同一序列重放不再复现。
