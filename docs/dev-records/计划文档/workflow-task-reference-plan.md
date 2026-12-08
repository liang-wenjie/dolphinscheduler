# 工作流引用任务中心任务：执行计划（方案 B）

> 分支：`feature/v3.6.0-task-workflow-decoupling`
> 记录时间：2026-12-07
> 关联文档：[任务与工作流彻底解耦：技术方案](./task-workflow-decoupling-plan.md)、[DEVLOG](../../../DEVLOG.md)

## 一、目标

工作流创建时，可以直接把任务中心里**已单独创建**的任务作为 DAG 节点使用，不必只能在工作流内"现建现用"。

判定标准：

1. DAG 侧栏能选到任务中心的任务，选中后正常生成节点、可连线、可保存。
2. 引用节点在工作流内**只读**（参数不可改），改参数回任务中心。
3. 任务中心改任务、升版本，**不自动影响**已有工作流；需要用户显式升级。
4. 任务在任意工作流里还被引用时，**不允许删除**。
5. 工作流保存/编辑不再反写任务定义（解除"任务只属于一个工作流"的隐式所有权）。

## 二、方案选型

| 方案 | 做法 | 结论 |
| --- | --- | --- |
| A：只在工作流内建（现状） | 不动，任务随工作流创建 | 不满足目标，且任务中心孤立任务无法被复用 |
| **B：关系级引用（采用）** | 关系表记录被引用任务的 `(code, version)`；任务归任务中心所有，工作流只引用 | 复用与解耦都成立，改动集中在关系表 + 保存链路 + 前端入口 |

选 B 的理由：数据层本来就已解耦（`t_ds_task_definition` 无工作流字段，绑定只存在 `t_ds_workflow_task_relation`），B 是在既有模型上补齐"引用"语义，不需要新表、不需要改调度执行链路。

另一条被否掉的思路：**不落 `reference_flag`，用"该任务被多个工作流引用"启发式判断只读**。否掉原因——只被一个工作流引用时无法区分"工作流内建"和"引用"，语义不稳定，且批量升级后状态会漂移。

## 三、语义定义（实现即以此为准）

- **引用节点只读**：DAG 里不可改参数；工作流只维护连线、坐标、启停（flag）。
- **版本钉住**：关系里存 `(postTaskCode, postTaskVersion)`，任务中心升版本不自动生效。
- **显式升级**：任务中心"引用方"列表勾选后批量升级；已上线工作流升级立即切版本，需二次确认。
- **删除保护**：先查引用（抛"被工作流引用"），再查独立定时（抛"存在定时"），都为空才删定义与历史版本。
- **删除工作流版本**：只清理"已无任何关系引用"的任务定义，不再连坐删除共享任务。
- **不内联定义**：前端提交时只发引用节点的关系，不发其任务定义 JSON（避免敏感参数 `******` 掩码被 create 路径 `requireNoPlaceholder` 拒绝），由后端按钉住版本从任务日志补全。

## 四、改造清单

### 阶段 1：数据模型（已完成 ✅）

- [x] `WorkflowTaskRelation` / `WorkflowTaskRelationLog` 新增 `reference_flag`（`isReferenceFlag()`），构造函数分别置 `false` / 从 log 复制
- [x] `WorkflowTaskRelationMapper.xml`、`WorkflowTaskRelationLogMapper.xml` 的 `baseSql` 与 `batchInsert` 补列
- [x] 建表脚本：`dolphinscheduler_{mysql,postgresql,h2}.sql`
- [x] 升级脚本：`sql/upgrade/3.6.0_schema/{mysql,postgresql}/dolphinscheduler_ddl.sql`
- [ ] H2 无升级脚本：持久化 H2 库需手工执行（见第七节）

### 阶段 2：保存链路支持引用（已完成 ✅）

- [x] `WorkflowTaskRelationDao(.queryByTaskCode)` — 查当前版本里出现该任务的关系（引用方查询的基础）
- [x] `WorkflowDefinitionServiceImpl.mergeReferencedTaskDefinitions` — 解析关系 JSON → 收集未提交的 code → **按关系钉住的版本**取 `TaskDefinitionLog` 补全 → 校验存在性与同项目
- [x] `createWorkflowDefinition` / `updateWorkflowDefinition` / `WorkflowInstanceServiceImpl.updateWorkflowInstance` 接入 merge
- [x] `generateTaskRelationList` 增加跨合并列表的重名校验
- [x] `generateTaskDefinitionList` 允许空列表（全引用工作流合法）

### 阶段 3：解除所有权耦合（已完成 ✅）

- [x] 删除任务：先查引用 → 再查独立定时 → 才删
- [x] 编辑/切版本任务：删掉对"第一个引用工作流"的 `updateDag` 反写，删掉 `isTaskOnline` 在线拦截
- [x] `TaskDefinitionLogServiceImpl` 精简为只删关系日志，不再级联删任务日志
- [x] `deleteTaskByWorkflowDefinitionCode`：按版本关系收集 code，逐个判断"无关系且无独立定时"才删任务

### 阶段 4：引用方查询与批量升级（已完成 ✅）

- [x] `TaskDefinitionReference` DTO（含 `isUpgradable()`）
- [x] `queryTaskDefinitionReferences` / `upgradeTaskDefinitionReferences`
- [x] `GET /projects/{projectCode}/task-definition/{code}/references`
- [x] `POST /projects/{projectCode}/task-definition/{code}/references/upgrade`
- [x] 新状态码 `TASK_DEFINITION_REFERENCED_BY_WORKFLOW`、`TASK_DEFINITION_HAS_SCHEDULE`

### 阶段 5：前端入口（已完成 ✅）

- [x] **"当前节点设置"弹窗内新增 Tab**：`新建节点` / `引用已有任务`（仅新建节点时出现，编辑已有节点不出现）
- [x] `reference-task-panel.tsx`：分页选任务中心任务（名称/版本/类型），引用页签下隐藏"确定/运行"，选中即落节点
- [x] `use-task-edit`：`appendReferenceTask` / `discardPendingTask` / `isReferenceTask` / `taskModalReadonly` / `taskIsNew`，引用节点确认时只更新连线
- [x] `use-business-mapper`：连线上携带 `referenceFlag`
- [x] 保存时过滤引用任务定义，只保留关系
- [x] 任务中心表格"引用方"弹窗（勾选批量升级，在线工作流二次确认）
- [x] i18n（en_US / zh_CN）

> 入口演进：最初做的是 DAG 侧栏"引用任务"按钮 + 独立弹窗；按用户反馈改为"当前节点设置"弹窗内的 Tab，两种方式是同一处的二选一，侧栏独立入口已移除。

### 阶段 6：待办（未完成 ⬜）

- [ ] 端到端运行验证（见第五节，目前只做了编译与类型检查）
- [ ] 流式任务页（`stream-task.tsx` + `use-stream-table`）也接入"引用方"入口
- [ ] 引用节点在 DAG 上的视觉区分（当前只做只读，样式未区分）
- [ ] 单测：`mergeReferencedTaskDefinitions` 的版本钉住与跨项目拒绝
- [ ] 提交拆分与 PR（见第六节）

## 五、验证计划

已完成：

| 项 | 命令 | 结果 |
| --- | --- | --- |
| 后端编译 | `mvnw -o -pl dolphinscheduler-dao,dolphinscheduler-service,dolphinscheduler-api -DskipTests -Dspotless.check.skip=true compile` | BUILD SUCCESS |
| 后端格式 | `mvnw -o -pl dolphinscheduler-api -DskipTests spotless:check` | BUILD SUCCESS |
| 前端类型 | `cd dolphinscheduler-ui && npx vue-tsc --noEmit` | exit 0 |
| 前端产物 | `npm run build:prod` + 镜像到 `...-bin/ui` | 成功，入口 hash 更新为 `index.ea9ed421.js` |

前端验证的两种方式（务必先看清看的是源码还是打包产物，standalone 从 `...-bin/ui` 读静态资源）：

1. **热更新**：`cd dolphinscheduler-ui && npm run dev` → `http://localhost:5173`（已代理 `/dolphinscheduler` 到 `127.0.0.1:12345`）。
2. **更新 standalone**：`npm run build:prod` → `robocopy dolphinscheduler-ui\dist dolphinscheduler-dist\target\apache-dolphinscheduler-dev-SNAPSHOT-bin\ui /MIR` → 浏览器 Ctrl+Shift+R。以 `index.html` 里的 `assets/index.<hash>.js` 是否与 `dist` 一致作为校验。

待做的端到端（建议按此顺序跑，每步都要有可观察结果）：

1. **建任务**：任务中心建任务 A（SHELL，`echo A`），记下 code。
2. **引用保存**：新建工作流 → 拖任意任务类型到画布，弹出的"当前节点设置"里切到 **引用已有任务** 页签 → 选 A（预期：占位空节点被替换成 A 的节点）→ 再拖一个本地任务 B 补齐参数 → 连线 A→B → 保存。预期：保存成功；工作流详情里 A 的参数与任务中心一致；`t_ds_workflow_task_relation` 里 A 的行 `reference_flag=1`。
3. **只读校验**：DAG 双击 A，预期参数表单只读且没有页签；双击 B 可正常编辑。
4. **钉版本**：任务中心把 A 改成 `echo A2`（产生 v2）→ 回工作流详情，预期 A 仍是 v1，运行日志输出 `A`。
5. **显式升级**：任务中心 A 的"引用方"弹窗 → 勾选该工作流 → 升级 → 再运行，预期输出 `A2`；工作流版本 +1。
6. **删除保护**：任务中心删 A，预期报"被工作流引用"；把 A 从工作流删掉并保存后再删，预期成功。
7. **在线工作流升级**：工作流上线后再升级引用，预期弹二次确认，确认后立即切版本。

## 六、提交拆分建议

按仓库约定 `[Type-ISSUE_ID][Scope] Subject`，建议拆 4 个提交（同一模块同一关注点，便于 review）：

1. `[Feature-XXXX][DAO] Add reference_flag to workflow task relation`
2. `[Feature-XXXX][API] Support referencing task definitions in workflow DAG`
3. `[Feature-XXXX][API] Decouple task definition ownership from a single workflow`
4. `[Feature-XXXX][UI] Allow referencing task center tasks as DAG nodes`

> 需要先有 GitHub issue ID 才能提交（`Chore` 除外）。

## 七、风险与对策

| 风险 | 影响 | 对策 |
| --- | --- | --- |
| 存量库未执行 DDL | 读写关系表报列不存在 | 升级必须执行 `3.6.0_schema` DDL；H2 手工加列 |
| 引用任务被内联提交 | 敏感参数掩码导致 create 失败 | 前端保存时过滤引用任务定义，后端 merge 兜底 |
| 钉版本被静默升级 | 工作流行为在产品无感知的情况下改变 | merge 严格按关系里的版本取日志；只有显式升级接口改版本 |
| `saveTaskDefine` 误判"内容有变化" | 每次保存都 bump 任务版本 | `TaskDefinition.equals` 只比内容字段（不含时间/操作人），已确认不会误 bump |
| 在线工作流升级立即生效 | 影响正在运行的业务 | UI 二次确认（`reference_online_warning`） |
| H2 手工加列遗漏 | 本地 standalone 起不来 | DEVLOG 写明 SQL |

## 八、待确认事项

1. 引用节点是否需要视觉区分（虚线边框/角标），还是仅靠"只读"即可？
2. 全引用工作流（没有任何内建任务）是否允许直接上线？当前实现是允许的。
3. 批量升级是否要支持"全部升级"一键操作（当前是勾选）。