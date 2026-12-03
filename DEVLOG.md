# 开发日志 (DEVLOG)

记录本仓库的功能开发与定制改动，按时间倒序排列。

---

## 2026-11-20 — 前端内嵌模式（`?embed=1`）

### 背景

需要将 DolphinScheduler UI 内嵌到第三方系统中，隐藏顶部菜单栏，只展示下方内容区并全屏铺满。

### 方案

采用 URL 查询参数 `?embed=1` 作为开关，前端布局层读取该参数动态隐藏顶部栏（`NLayoutHeader` / `NavBar`），并让内容区从 `top: 65px` 上移到 `top: 0`。为应对 history 路由下页面内跳转丢失 query 的问题，在全局路由守卫中自动延续该参数。

### 改动文件

| 文件                                                | 改动                                                                                                                                            |
| --------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------- |
| `dolphinscheduler-ui/src/layouts/content/index.tsx` | 新增响应式 `embedMode = computed(() => route.query.embed === '1')`；`embed=1` 时不渲染 `NLayoutHeader`，内容 layout 的 `top` 由 `65px` 改为 `0` |
| `dolphinscheduler-ui/src/router/index.ts`           | `beforeEach` 守卫中：一旦进入 embed 模式（当前或来源 URL 带 `embed=1`），后续跳转自动补上该参数；安全中心重定向分支同样保留该参数               |

### 使用方式

history 路由，生产 base 为 `/dolphinscheduler/ui/`，URL 中不带 `#`：

```html
<!-- 首页，隐藏顶部栏 -->
<iframe src="https://your-host/dolphinscheduler/ui/?embed=1"></iframe>

<!-- 直达指定页面 -->
<iframe
  src="https://your-host/dolphinscheduler/ui/projects/123/workflow-definition?embed=1"
></iframe>
```

侧边栏在 embed 模式下仍保留（本次需求仅隐藏顶部栏）。

### 内嵌集成注意事项

- **登录态**：请求拦截器注入 `sessionId` header 与 `language` cookie；iframe 同源时 cookie 自动带上，跨域需后端配置 `SameSite=None; Secure` 并放行 CORS，或由宿主系统完成单点登录注入。
- **401/504 跳转**：`service.ts` 中未登录会跳转 `/login`，在 iframe 内会把子页面切到登录页；无感登录场景需改造为通知宿主。
- **反向代理**：需同时转发 `/dolphinscheduler/ui/**` 与 `/dolphinscheduler/**`。
- **frame 嵌入限制**：网关若设置 `X-Frame-Options: DENY/SAMEORIGIN` 或 CSP `frame-ancestors`，iframe 会被浏览器拒绝，需在代理层放行宿主域名。

### 验证

- `vue-tsc --noEmit`：通过（exit 0）
- `prettier --check`（两个改动文件）：通过
- 本地 Vite dev server（`http://localhost:5173/`）+ CDP 实测：
  - 从 `/?embed=1` 进入后 URL 变为 `/home?embed=1`，证明路由守卫生效；
  - embed 模式 DOM 中无 `NLayoutHeader` 节点，内容区从顶部开始渲染；
  - 两种模式截图像素对比确认顶部栏被移除。

---

## 2026-11-20 — 三节点生产集群升级部署（含 embed 前端）

- 依据 `DEPLOY.md` 将当前 `2dev/master`（`f01c94fe`）构建发行包并升级 `bigdata01/02/03` 三节点集群。
- 构建：`mvnw package -Pstaging`（JDK 8），包大小 1,450,640,523 字节，SHA-256 `6cb873e609e7866fe436b81181aa05f8341b5389ef49e103bdd372f50fe556dc`。
- 流程：数据库备份 → 停服 → 分发校验 → 覆盖部署（保留配置） → schema 升级（幂等跳过） → 启动验收。
- 升级前实测集群状态与文档有出入：服务实际由 root 启动（非 dolphinscheduler 用户），已在 `DEPLOY.md` 中修正启停方式。
- **踩坑与修复**：
  1. 首次上传时远端已有旧包，断点续传生成损坏混合包（大小相同、哈希不符），删除后重传并逐台校验通过；
  2. 构建包内 alert-server 主 jar 被打成旧版（引用已删除的 `BaseHeartBeatTask`），导致 Alert 启动崩溃；用 dist stage 中的正确 jar 覆盖后恢复。详情见 `DEPLOY.md`「构建缺陷」章节。
- 验收：三台 Master/Worker 全部 RUNNING，bigdata01 的 API/Alert RUNNING，端口 12345/5678/1234/50052/50053 正常监听，`actuator/health` 返回 `UP` 且 db 组件 `UP`；生产 UI 已包含 embed 逻辑（HTTP 200）。

## 2026-11-20 — 仓库基础整理

- 合并 `2dev/feat/add-schedule-interval`（interval 定时触发功能，11 个 commit）到 `2dev/master`。
- 拉取并合并最新 `origin/dev`（约 100 个 commit，420 文件变更）到 `2dev/master`，无内容冲突。
- `.gitignore` 移除 `!.idea/icon.png`、`!.idea/vcs.xml` 例外，完整忽略 `.idea/`，并从索引取消跟踪这两个 IDE 配置文件。
