# 开发日志 (DEVLOG)

记录本仓库的功能开发与定制改动，按时间倒序排列。

---

## 2026-12-07 — 任务中心引入「前置任务」：与「上游任务」彻底区分

### 语义区别（先看这一段）

| 概念 | 归属 | 运行时含义 |
| --- | --- | --- |
| 上游任务 | 工作流 DAG（`t_ds_workflow_task_relation` 的入边） | 只有在一个工作流里才有意义；单任务运行不存在"上游" |
| **前置任务** | 任务自身（`t_ds_task_pre_task`） | 运行该任务前必须先按顺序串行跑完的前置任务；**不依赖工作流**，单任务运行同样生效，任一前置任务失败则本任务不执行 |

因此任务列表删掉了「工作流名称」「工作流状态」两列（它们描述的其实是"这个任务被哪个工作流用了"，属于引用关系，已由「引用方」弹窗承担），原来借用的「上游任务」列改为「前置任务」列，数据源也从关系表换成前置任务配置表。

### 数据模型

| 位置 | 改动 |
| --- | --- |
| `t_ds_task_pre_task`（新增） | `id / project_code / task_code / pre_task_code / sort_order / create_time / update_time`，唯一键 `(task_code, pre_task_code)`，`sort_order` 决定串行顺序 |
| `sql/dolphinscheduler_{mysql,postgresql,h2}.sql` | 追加建表语句 |
| `sql/upgrade/3.6.0_schema/{mysql,postgresql}/dolphinscheduler_ddl.sql` | 追加 `CREATE TABLE IF NOT EXISTS` |

**不做版本钉住**：一条配置只记 `pre_task_code`，运行时与展示都解析该前置任务的**最新版本**（与"引用任务钉版本"是两种不同的取舍）；因此不需要改 `t_ds_task_definition` / `_log` 的版本复制逻辑。

### 后端改动

| 文件 | 改动 |
| --- | --- |
| `dao/entity/TaskPreTask.java`、`dao/mapper/TaskPreTaskMapper.java`、`dao/repository/TaskPreTaskDao(.java/Impl)`（新建） | 实体 + `BaseMapper` + DAO：`queryByTaskCode` / `queryByTaskCodes` / `updateByTaskCode`（先删后按顺序重写 `sortOrder`）/ `deleteByPreTaskCode` |
| `api/dto/task/TaskPreTaskVO.java`（新建） | `code / name / version / taskType` |
| `dao/entity/TaskMainInfo.java` | 新增 `List<String> preTaskNames`，列表接口统一填充（`fillPreTaskNames`），原 `upstreamTaskMap` 保留但前端不再使用 |
| `api/enums/Status.java` | 新增 `TASK_PRE_TASK_CYCLE(1403006)`、`TASK_PRE_TASK_INVALID(1403007)` |
| `api/service/TaskDefinitionService(+Impl)` | `queryTaskPreTasks` / `updateTaskPreTasks`（同项目、不能选自身、去重，保存前沿前置链 BFS 防环）/ `fillPreTaskNames`；`deleteTaskDefinitionByCode` 里清理"自己的配置"与"别人指向自己的配置" |
| `api/controller/TaskDefinitionController.java` | 新增 `GET|PUT /projects/{projectCode}/task-definition/{code}/pre-tasks`，PUT body 为裸数组 `[taskCode...]` |

### 运行时（关键）

前置任务放在**任务离开 master 前往 worker 的同一个出口**，也就是 `TaskSubmittedStateAction.onDispatchEvent`：

- `ITaskExecution` 新增 `isPreTasksPrepared()` / `markPreTasksPrepared()`（默认 `true`，`TaskExecution` 与 `TaskOnlyExecution` 持有真实标志位）；
- 未准备好的任务被拦在 `SUBMITTED_SUCCESS`，不派发；
- `TaskPreTaskChainRunner`（新建）按 `sort_order` 串行启动前置任务，每个前置任务都用**与单任务运行完全相同的 `TaskOnlyExecution` + 伪 `TaskOnlyWorkflowExecution`** 路径执行（因此前置任务实例是独立实例，`workflow_instance_id = 0`，不会挂到工作流实例下，也不进 DAG 画布）；
- 前置任务终结时由 `AbstractTaskStateAction.finishStandaloneTask` 回调 `TaskOnlyExecution.notifyCompletion`，成功则推进下一个，全部成功后重新发布 `DISPATCH` 让本任务继续派发；
- 任一前置任务失败 → 对本任务发布 `TaskFailedLifecycleEvent`，工作流里表现为该节点失败（区分条件分支的原有逻辑不变）；
- 前置任务继承本任务的 executor、租户、优先级；**dryRun 也会继承**（干跑任务不会真跑前置任务）。

### 前端改动

| 文件 | 改动 |
| --- | --- |
| `task/definition/use-table.ts` | 删除「工作流名称」「工作流状态」两列；「上游任务」列改为「前置任务」（`[i] 名称` 逐行 + 行内「配置」入口） |
| `task/definition/components/pre-task-modal.tsx`（新建） | 前置任务配置弹窗：多选（排除自身）+ 有序列表上移/下移，`Modal width='720px'` |
| `task/definition/batch-task.tsx` | 挂载弹窗，`onRefresh` 时一并关闭 |
| `task/components/node/detail-modal.tsx` | 任务编辑弹窗顶部同样提供「前置任务」配置条（新建任务时提示"任务保存后才能配置前置任务"） |
| `service/modules/task-definition/index.ts` | 新增 `queryTaskPreTasks` / `updateTaskPreTasks` |
| `locales/{zh_CN,en_US}/project.ts` | 新增 `pre_tasks / pre_task_config / pre_task_empty / pre_task_select / pre_task_tip / pre_task_saved / pre_task_save / pre_task_no_self / pre_task_move_up / pre_task_move_down / pre_task_save_first` |

### 验证

- `mvnw -o -pl dolphinscheduler-master compile/package`：通过
- `vue-tsc --noEmit && vite build`：通过
- 接口：`PUT .../ui_flow_task/pre-tasks` body `[ui_demo_task]` → `code=0`；`GET` 返回 `[{code,name,version,taskType}]`；列表接口该行 `preTaskNames=["ui_demo_task"]`
- 校验：选自身 → `1403007`；A→B 与 B→A 互指 → `1403006`
- 运行态（本机 standalone，dryRun 规避本机 shell/sudo 无法执行的问题）：
  - 单任务运行 `ui_flow_task`：`ui_demo_task` 实例 20:10:25.356 成功 → `ui_flow_task` 实例 20:10:25.793 才开始执行；
  - 工作流 `ref-e2e-1796637224370` 启动：节点 `ui_flow_task` 先被拦下（日志 `is waiting for its pre tasks before dispatch`），前置任务实例 20:14:20.922 成功 → 节点实例 20:14:21.35 执行；
  - 前置任务失败时（本机 shell 必然失败）：本任务不派发并直接置失败，链不继续。
- 本机限制：Windows + standalone 上 SHELL 任务因 `/tmp` 与 `sudo` 行为必然失败，因此**成功链只能用 dryRun 验证**，真实脚本执行未在本机跑通。

### 已知取舍 / 待办

- 前置任务失败信息目前只写 master 日志，任务实例上没有失败原因字段可落；如需在看板展示原因，需要给实例加备注字段；
- 被拦在 `SUBMITTED_SUCCESS` 期间，本任务对调度器而言是"已提交未派发"，此时 kill/暂停本任务不会连带停止正在跑的前置任务；
- 前置任务实例独立成 standalone 实例，工作流实例详情页看不到它，只能去任务实例页看。

### 2026-12-08 补丁：清理「前置任务」重名冲突

任务编辑弹窗底部原本还有一个叫「前置任务」的下拉框，那不是本功能，而是 DolphinScheduler 的 DAG 上游节点选择器（`node/fields/use-pre-tasks.ts`，`field: 'preTasks'`，选项来自 `taskStore.getPreTaskOptions`，仅在工作流内有意义）。两个同名概念出现在同一个弹窗里，必须拆开：

| 处理 | 文件 | 说明 |
| --- | --- | --- |
| 任务中心隐藏 DAG 上游字段 | `node/use-task.ts` | `from === 1`（任务定义）时从表单 json 里过滤掉 `preTasks` 字段（递归处理 `children`），任务定义本来就没有 DAG，这个框在任务中心永远是空选项 |
| DAG 上游字段改名 | `locales/{zh_CN,en_US}/project.ts` | `project.node.pre_tasks` 由「前置任务 / Pre tasks」改为「上游任务 / Upstream Tasks」，只影响工作流节点编辑器里的那一栏 |
| 前置任务配置条下移到表单底部 | `node/detail-modal.tsx` | 从弹窗顶部移到 `<Detail/>` 之后（即原来 DAG 上游字段所在位置），并加一行说明："前置任务配置在任务自身：运行时先按顺序串行执行，任一失败则本任务不执行；与工作流里的上游节点无关" |
| 修复嵌套弹窗不加载已选值 | `node/detail-modal.tsx`、`definition/components/pre-task-modal.tsx` | JSX 里 `v-model:show={ref}` 编译成 `show: k` + `onUpdate:show: l => k = l`（传的是 ref 对象、赋值给局部变量），导致从编辑弹窗打开时内层弹窗收不到 `show` 变化、已配置的前置任务显示为「暂无前置任务」；改为显式 `show={preTaskModalRef.value}` + `onUpdate:show`，`watch` 改为监听 `[props.show, props.row?.taskCode]` 并 `immediate: true` |

验证（dev server 直连 12345）：任务编辑弹窗里 `.pre-tasks-model` 数量为 0；底部出现「前置任务 [1] ui_demo_task」+ 说明文字 + 「配置」；点「配置」弹出前置任务弹窗，已选列表正常回显，共发出两次 `GET .../pre-tasks`（一次编辑弹窗自身、一次配置弹窗）。

### 2026-12-08 补丁二：彻底移除表单里的「上游任务」字段

既然任务已经与工作流解耦，任务配置里就不该再出现"工作流的节点"信息，因此把 DAG 节点表单里那个 `preTasks` 下拉框整个删掉，连线只能在画布上画：

| 文件 | 改动 |
| --- | --- |
| `node/fields/use-pre-tasks.ts` | **删除**（字段定义） |
| `node/fields/index.ts` | 移除 `usePreTasks` 导出 |
| `node/tasks/use-*.ts`（37 个任务类型） | 移除 `Fields.usePreTasks()` 调用 |
| `node/use-task.ts` | 去掉上一版的 `withoutPreTasks` 过滤（字段已不存在），**保留 `model.preTasks = taskStore.getPreTasks`**：`formatData` 仍靠它生成 `upstreamCodes`，保存工作流时边不会丢 |
| `locales/{zh_CN,en_US}/project.ts` | 删除 `project.node.pre_tasks`（已无引用） |

保存链路没变：画布连线 → `taskStore.getPreTasks` → `model.preTasks` → `upstreamCodes` → `t_ds_workflow_task_relation`。表单里不再有手动改上游的入口，避免与画布连线不一致。

### 2026-12-08 补丁三：前置任务的「被引用」列表 + 删除保护

前置任务是"别人指向我"的关系，一个任务可能被多个任务当前置任务用。之前删除任务只会清理自己配置的前置任务，别人指向它的配置会被静默删掉 —— 于是那些任务的运行链突然断了一环，还查不出原因。现在把这条反向关系显式化，并在删除时拦住：

| 层 | 改动 |
| --- | --- |
| 状态码 | `Status.TASK_DEFINITION_REFERENCED_BY_PRE_TASK(1403008)`："任务定义已被任务 {0} 用作前置任务，请先解除这些任务的前置任务配置" |
| DAO | `TaskPreTaskDao.queryByPreTaskCode(long)`（按引用方维度查，`sort_order` + `id` 升序） |
| Service | `deleteTaskDefinitionByCode` 在"独立定时"检查之后、真正删除之前，若存在指向该任务的前置配置则**直接抛错阻断**（错误信息里带引用方任务名）；新增 `queryPreTaskReferences(loginUser, projectCode, taskCode)` 返回 `List<TaskPreTaskVO>`（`code / name / version / taskType`） |
| 接口 | `GET /projects/{projectCode}/task-definition/{code}/pre-task-references` |
| 前端 | 复用已有的「引用方」弹窗（任务行操作列末尾的链接图标），在"引用该任务的工作流"表格下方增加一句"被以下任务用作前置任务（N）"+ 逐行 `[i] 名称 (类型 v版本)`；无引用时显示"没有被其他任务用作前置任务"；有引用时补一行说明"Why 不能删、怎么解除" |
| 文案 | 弹窗标题由「引用该任务的工作流」改为「任务引用关系 / Task references」；新增 `pre_task_referenced_by / _none / _tip` |

删除顺序是刻意的：先已有的「独立定时」（`1403005`）→ 再「被前置引用」（`1403008`）→ 最后真正删除。所以一个既有定时又被前置引用的任务，用户先看到的是"先删定时"，改完定时后第二次删除才会提示被前置引用，不会一次抛两个原因。

验证：

| 场景 | 结果 |
| --- | --- |
| `GET .../ui_demo_task/pre-task-references` | `[{code:191421611695072, name:"ui_flow_task", version:3, taskType:"SHELL"}]` |
| H2 造临时任务 `zz_probe_target`，被 `zz_probe_owner` 当前置任务，`DELETE .../zz_probe_target` | `code=1403008`，消息点名 `zz_probe_owner`，任务仍在 |
| 解除那条前置配置后再删除 | `code=0`，删除成功（确认不会误拦） |
| UI（无头浏览器）：任务 `ui_demo_task` 打开引用弹窗 | 显示「被以下任务用作前置任务（1）」+「[1] ui_flow_task (SHELL v3)」+ 不允许删除的说明 |
| UI：任务 `zz_probe_target` 点删除并确认 | 顶部报错 `The task definition is used as a pre-task by other tasks zz_probe_owner...`，行仍在 |
| 临时数据 | 验证后已从 H2 清掉，库里只剩演示数据 `ui_flow_task → ui_demo_task` |

取舍：反向列表目前只放在「引用方」弹窗里，没有在列表行上再挂一个"被引用数"标记 —— 前置任务列已经显示"我依赖谁"，反向信息属于低频确认，放弹窗里更省视线。删除时是后端强校验（前端不预检），因此无论从 UI、API 还是脚本删除，都绕不过这道闸。

校验说明：本轮 `mvnw -o -pl dolphinscheduler-dao,dolphinscheduler-service,dolphinscheduler-api install`（跳过 spotless）+ `vue-tsc --noEmit` + `npm run build:prod` 均通过；本轮改动仍未 `git commit`，提交前需跑一次 `./mvnw spotless:apply`。

---

## 2026-12-07 — 工作流直接引用任务中心的任务（方案 B：关系级引用）

### 背景

任务定义已与工作流解耦（`t_ds_task_definition` 不再持有工作流字段，绑定只存在于 `t_ds_workflow_task_relation`）。但前端仍只能在 DAG 里"现建现用"任务，任务中心里单独创建的任务无法被工作流使用；同时后端存在三处"任务只属于一个工作流"的隐式假设，导致编辑/删除任务会反写某个工作流的 DAG。

本次实现"工作流创建时可直接把任务中心的任务作为节点"，采用关系级引用语义：任务本身仍归任务中心所有，工作流只在关系表里引用它的某个版本。

### 语义

- **引用节点只读**：DAG 里引用节点的参数不可编辑，改参数要回任务中心改；工作流内只维护它的连线、位置、启停（flag）。
- **版本钉住**：关系里记录被引用任务的 `(code, version)`，任务中心升级版本不会自动影响已保存的工作流。
- **显式升级**：任务中心提供"引用方"列表，勾选后批量把指定工作流的引用升级到最新版本；对已上线工作流升级会立即切版本，UI 需二次确认。
- **删除保护**：任务仍被任一工作流引用时不允许删除，提示引用它的工作流；无引用时才真正删除定义与历史版本。
- **保存时不内联定义**：前端只提交引用节点的关系，不提交其任务定义 JSON（避免敏感参数掩码 `******` 被 create 路径拒绝），由后端从 DB 按钉住的版本补全。

### 数据模型

| 位置 | 改动 |
| --- | --- |
| `t_ds_workflow_task_relation` / `_log` | 新增 `reference_flag`（MySQL `tinyint(2) NOT NULL DEFAULT '0'`，PG `int NOT NULL DEFAULT '0'`，H2 `tinyint(2) NOT NULL DEFAULT 0`），标记该关系指向的是引用节点 |
| `sql/upgrade/3.6.0_schema/{mysql,postgresql}/dolphinscheduler_ddl.sql` | 追加两条 `ALTER TABLE ... ADD COLUMN reference_flag` |
| H2 | 无升级脚本，持久化 H2 库需手工加列（见文末） |

### 后端改动

| 文件 | 改动 |
| --- | --- |
| `dao/entity/WorkflowTaskRelation.java`、`WorkflowTaskRelationLog.java` | 新增 `referenceFlag` 字段（`isReferenceFlag()`），两个构造函数分别置 `false` / 从 log 复制 |
| `dao/mapper/WorkflowTaskRelationMapper.xml`、`WorkflowTaskRelationLogMapper.xml` | `baseSql` 与 `batchInsert` 补 `reference_flag` |
| `dao/repository/WorkflowTaskRelationDao(.java/Impl)` | 新增 `queryByTaskCode(taskCode)`，查询当前版本里出现该任务（前驱或后继）的关系 |
| `api/service/impl/WorkflowDefinitionServiceImpl.java` | 新增 `mergeReferencedTaskDefinitions`：解析关系 JSON，收集不在提交列表里的任务 code，按关系钉住的版本（`postTaskVersion`/`preTaskVersion`）从任务定义/日志补齐；校验存在性与同项目。`create/update` 均在工作流 DAG 生成前后调用；`generateTaskRelationList` 增加跨合并列表的重名校验；`generateTaskDefinitionList` 允许空列表（全引用工作流） |
| `api/service/impl/WorkflowInstanceServiceImpl.java` | `updateWorkflowInstance` 解析关系前先合并引用任务定义 |
| `api/service/impl/TaskDefinitionLogServiceImpl.java` | 精简为只删关系日志，不再级联删任务日志 |
| `api/service/impl/TaskDefinitionServiceImpl.java` | 删除任务前先查引用（有引用抛 `TASK_DEFINITION_REFERENCED_BY_WORKFLOW`）、再查独立定时（`TASK_DEFINITION_HAS_SCHEDULE`）；移除编辑/切版本时反写工作流 DAG 的逻辑与在线拦截；删除工作流某版本时，仅删除不再被任何关系引用的任务定义 |
| `api/service/impl/TaskDefinitionServiceImpl.java`（新增接口） | `queryTaskDefinitionReferences`：列引用方工作流及其钉住版本；`upgradeTaskDefinitionReferences`：按选择把引用改写到最新版本 |
| `api/controller/TaskDefinitionController.java` | 新增 `GET /{code}/references`、`POST /{code}/references/upgrade` |
| `api/dto/task/TaskDefinitionReference.java`（新建） | 引用方 DTO（工作流 code/名称/版本、钉住版本、最新版本、发布状态、`isUpgradable()`） |
| `api/enums/Status.java` | 新增 `TASK_DEFINITION_REFERENCED_BY_WORKFLOW`、`TASK_DEFINITION_HAS_SCHEDULE` |

### 前端改动

| 文件 | 改动 |
| --- | --- |
| `task/components/node/detail-modal.tsx` | "当前节点设置"弹窗内新增 Tab：`新建节点` / `引用已有任务`；仅在新建节点时可切换，引用页签下隐藏"确定/运行"按钮，选中即落节点 |
| `task/components/node/reference-task-panel.tsx`（新建） | 分页选择任务中心的任务（名称/版本/类型），选中后 emit code |
| `dag/index.tsx` | 收到引用选择后拉任务详情、丢弃新建节点的占位节点、把引用任务加入画布；保存时过滤掉引用任务的定义、只保留关系；`TaskModal` 对引用节点只读 |
| `dag/use-task-edit.ts` | `appendReferenceTask`、`discardPendingTask`、`isReferenceTask`、`taskModalReadonly`、`taskIsNew`、`referenceTaskCodes`；引用节点确认时只更新连线；关系带 `referenceFlag` |
| `dag/use-business-mapper.ts`、`dag/types.ts` | 连线上携带 `referenceFlag`，`TaskDefinition` 增加 `reference` |
| `service/modules/task-definition/index.ts` | 新增 `queryTaskDefinitionReferences`、`upgradeTaskDefinitionReferences` |
| `task/definition/use-table.ts`、`components/references-modal.tsx`（新建）、`batch-task.tsx` | 任务列表新增"引用方"入口：列出引用工作流、勾选批量升级（在线工作流升级需二次确认） |
| `locales/{en_US,zh_CN}/project.ts` | 新增 21 个文案 key |

### 验证

- `mvnw -o -pl dolphinscheduler-dao,dolphinscheduler-service,dolphinscheduler-api compile`：通过（BUILD SUCCESS）
- `vue-tsc --noEmit`：通过（exit 0）
- 运行态（本机 standalone + 持久化 H2）：
  - `GET /projects/{code}/task-definition` 返回 `taskName/taskCode/taskVersion/taskType`，与前端列定义一致；
  - `GET /projects/{code}/task-definition/{code}/references` 返回 `{"code":0,"msg":"success","data":[]}`（此前该路由不存在，被静态资源兜底返回 index.html，表现为"点按钮没反应"）；
  - `POST /projects/{code}/task-definition/{code}/references/upgrade` 路由存在，body 为裸数组 `[workflowDefinitionCode...]`（不是对象包装）。
- 端到端（Playwright headless 驱动 12345 上的真实页面跑通）：
  - 工作流创建页拖入 SHELL 节点 →「当前节点设置」出现 `新建节点 / 引用已有任务` 两个 Tab；切到引用页签后列表正确显示 `ui_flow_task / 3 / SHELL`；
  - 选中"引用任务"后节点直接落画布（占位空节点被丢弃），保存成功（`POST /workflow-definition` 201），前端没有提交被引用任务的定义；
  - 落库结果：`t_ds_workflow_task_relation` 中 `post_task_code=191421611695072, post_task_version=3, reference_flag=1`，即"关系级引用 + 版本钉住"生效；
  - 任务中心点「引用该任务的工作流」弹窗正常打开并展示 `ref-e2e-*` 这条引用方记录。
- 仍未跑完整端到端：建任务 → Tab 引用保存 → 只读校验 → 钉版本 → 显式升级 → 删除保护 → 在线升级二次确认。

### 引用方弹窗增强（上游任务 + 版本号样式）

任务中心「引用该任务的工作流」弹窗补齐了"这个引用节点在工作流里接在哪"的信息，并把列样式改成与任务列表一致。

| 位置 | 改动 |
| --- | --- |
| `api/dto/task/TaskDefinitionReference.java` | 新增 `List<String> upstreamTaskNames`：被引用节点在该工作流版本里的直接上游任务名 |
| `api/service/impl/TaskDefinitionServiceImpl.java` | `queryTaskDefinitionReferences` 改为**按工作流分组**（同一任务在一个工作流里可能有多条入边关系，原先会返回重复行），组内用 `queryWorkflowTaskRelationsByWorkflowDefinitionCode(code, version)` 取同版本全部关系，筛出 `post_task_code = 该任务 && pre_task_code != 0` 的前驱，去重排序后解析成任务名 |
| `ui/components/modal/index.tsx` | 新增可选 `width` 属性（默认空，保持各弹窗原有 33% 宽度），引用方表格 6 列需要更宽，传 `width='860px'` |
| `ui/task/definition/components/references-modal.tsx` | 列改为：勾选 / 工作流（`COLUMN_WIDTH_CONFIG['name']`，超出 tooltip）/ 工作流版本（`v1`）/ 任务版本（`v3`，可升级时 `v3 → v4`）/ 上游任务（`[1] 任务名` 逐行，空则 `-`）/ 状态（`已上线` 蓝色 info、`已下线` 红色 error 标签）——版本 `v{n}`、上游任务 `[i] 名称`、状态标签配色均与任务列表 `task/definition/use-table.ts` 完全一致 |

验证：`GET /projects/191410838363936/task-definition/191421611695072/references` 返回单条记录；无头浏览器打开弹窗显示 `ref-e2e-1796637224370 | v1 | v3 | - | 已下线`。

> 注意：曾为验证"上游任务"列，直接在 H2 里给测试工作流 `ref-e2e-1796637224370` 插了一条关系 `ui_demo_task → ui_flow_task`，但工作流本身并没有这个节点，弹窗会因此显示 `[1] ui_demo_task`——这是假数据造成的假象，已删除。**上游任务列只读关系表，不校验该前驱任务是否真的属于该工作流版本**，所以人工改库或历史脏数据会直接反映到界面上。

### 前端查看改动的两种方式（重要）

本地 standalone 的前端是**打包产物**：进程从 `dolphinscheduler-dist/target/apache-dolphinscheduler-dev-SNAPSHOT-bin/ui` 读取静态资源，源码改动不重新构建是看不到的（`standalone-server/ui` 是另一份副本，实际不生效，可一并同步以免混淆）。

1. **热更新（推荐日常改前端）**：`cd dolphinscheduler-ui && npm run dev`，访问 `http://localhost:5173`。`vite.config.ts` 已把 `/dolphinscheduler` 代理到 `.env.development` 里的 `http://127.0.0.1:12345`，改完即刷新可见，无需打包。
2. **更新 standalone 页面**：`cd dolphinscheduler-ui && npm run build:prod`，然后把 `dolphinscheduler-ui/dist` 镜像到 `dolphinscheduler-dist/target/apache-dolphinscheduler-dev-SNAPSHOT-bin/ui`（`robocopy dist <bin>/ui /MIR`），浏览器 **Ctrl+Shift+R** 强刷。校验方式：`http://127.0.0.1:12345/dolphinscheduler/ui/index.html` 里的 `assets/index.<hash>.js` 应与 `dist/index.html` 一致。

本次即因直接看 12345 的旧产物（14:15 构建）而误以为"前端没有变化"，重新构建部署后入口 hash 由 `index.a506e6c9.js` 变为 `index.ea9ed421.js`。

> 页面入口提示：Tab 只在**新建节点**时出现（从右侧任务类型拖一个到画布后弹出的"当前节点设置"）；双击画布上已有节点是编辑模式，不显示 Tab。

> 字段名坑：任务列表接口 `GET /projects/{projectCode}/task-definition` 返回 `PageInfo<TaskMainInfo>`，字段是 `taskName / taskCode / taskVersion / taskType`（不是 `name / code / version`）；筛选参数是 `searchTaskName`（`TaskDefinitionListReq` 原先只声明了 `searchVal`，已补 `searchTaskName` / `searchWorkflowName`）。

> **Naive UI Dialog 坑（"点了没反应"的真凶）**：本项目的 `App` 没有注册 `<n-dialog-provider />`，任何组件里调用 `useDialog()` 都会在 setup 阶段抛 `[naive/use-dialog]: No outer <n-dialog-provider /> founded.`。因为这个错误发生在渲染期，表现为**页面看起来正常、但后续点击全部无反应**（父级 render 抛错后不再更新）。
> 本次 `references-modal.tsx` 一开始用 `useDialog()` 做"在线工作流升级"的二次确认，正是这个原因让任务中心整页点不动。现已改为**再嵌一个 `<Modal>` 做二次确认**；需要全局提示仍用 `window.$message`。新增弹窗组件时不要用 `useDialog` / `useMessage` 的 hook 版本。

### 部署注意事项

- 存量库升级需执行 `3.6.0_schema` 下的 DDL；**H2 没有升级脚本**，若使用持久化 H2（本地 standalone 的 `data/` 目录），需手工执行：
  `ALTER TABLE t_ds_workflow_task_relation ADD COLUMN reference_flag tinyint(2) NOT NULL DEFAULT 0;`
  `ALTER TABLE t_ds_workflow_task_relation_log ADD COLUMN reference_flag tinyint(2) NOT NULL DEFAULT 0;`
- 关系表 `reference_flag` 只影响前端"是否只读"的判定，不影响调度执行；老数据默认 `0`，行为与之前一致。

### 本地 standalone 部署（2026-12-07 16:4x 实测）

发布包里改后端 jar 后重启即可生效，顺序与坑：

1. `mvnw -o -pl dolphinscheduler-dao,dolphinscheduler-service,dolphinscheduler-api -DskipTests install`，把三个 `*-dev-SNAPSHOT.jar` 覆盖到 `<bin>/libs/`（旧件留 `.bak-<时间戳>`）。
2. **H2 手工加列**：`java -cp libs/h2-2.2.220.jar org.h2.tools.Shell -url "jdbc:h2:file:<bin>/data/dolphinscheduler;MODE=MySQL;DATABASE_TO_LOWER=true" -user sa -password "" -sql "ALTER TABLE ..."`。列名在 `INFORMATION_SCHEMA.COLUMNS` 里是小写（`DATABASE_TO_LOWER=true`），用大写去查会查不到。
3. **`registry-jdbc` 插件 jar 必须是源码构建的版本**：发布包里自带的 `libs/dolphinscheduler-registry-jdbc-dev-SNAPSHOT.jar` 是旧构建，`jdbcRegistryDataSource` 没有 `@ConditionalOnProperty(registry.hikari-config.jdbc-url)` 守卫，在没有 hikari 配置时会 `new HikariDataSource(null)` 直接 NPE 启动失败。重新构建该模块并覆盖（本次备份为 `.bak-20261207-1658`）后，jdbc registry 复用主数据源即可正常启动。
4. 启动：不要把 `-D` 参数写成不带引号的形式；PowerShell 下 `-Dxxx=true` 必须加引号。可用下面的等价命令（比 `start-standalone-persistent.ps1` 少了 registry 清理步骤）：
   `java -cp "<bin>\standalone-server\conf;<bin>\standalone-server\libs\*;<bin>\libs\*;<task-shell shade jar>" org.apache.dolphinscheduler.StandaloneServer`
   若沿用脚本，注意它内部用 `-sql 'DELETE FROM a; DELETE FROM b;'` 一次清两张 registry 表，在 H2 2.2.x 上会报 `Feature not supported`（分两条执行即可）。
5. 前端：`npm run build:prod` + `robocopy dist <bin>/ui /MIR`，入口 hash 本次为 `index.33eeddc9.js`。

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
