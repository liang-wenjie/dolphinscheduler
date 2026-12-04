# 变更记录：任务与工作流彻底解耦（垂直切片 + cron 支持）

## [Unreleased] — feature/v3.6.0-task-workflow-decoupling

### 目标

任务定义可独立配置、独立运行、独立调度（cron），不创建任何工作流实例。

### Added

- **执行内核抽象**（`dolphinscheduler-master`）
  - `TaskRuntimeContext` 接口：任务执行所需的最小运行时上下文
  - `WorkflowTaskRuntimeContext`：包装现有 `WorkflowInstance`，行为等价
  - `StandaloneTaskRuntimeContext`：由 `TaskDefinition` + 运行参数构造，无工作流字段
  - `TaskOnlyExecution`：独立任务执行体，复用现有任务状态机/派发器/Worker
  - `TaskOnlyWorkflowExecution`：轻量 `IWorkflowExecution` 适配器，让独立任务复用 master 事件循环
  - `TaskOnlyExecutionFactory` / `TaskOnlyExecutionRegistry`：创建与登记独立任务
- **新命令类型**：`CommandType.RUN_TASK_ONLY(14)`
- **参数解析**：`CuringParamsService.paramParsingPreparationForStandaloneTask`
- **API**：`POST /projects/{projectCode}/task-definition/{code}/run`，`ExecutorService.runTaskDefinition`
- **cron 调度**：`ScheduleTargetType` 枚举；`ProcessScheduleTask` 支持任务调度分流
- **单元测试**：`TaskRuntimeContextTest`

### Changed

- `TaskExecutionContextBuilder` 新增 `buildRuntimeContextRelatedInfo(TaskRuntimeContext)`
- `AbstractTaskInstanceFactory` 新增 `injectMetadataFromRuntimeContext`
- `FirstRunTaskInstanceFactory` 支持 `withRuntimeContext`
- `TaskExecutionContextFactory` / `TaskExecutionContextCreateRequest` 支持独立任务上下文、独立 varPool 与参数解析
- `ITaskExecution` 新增 `isStandalone()` / `getPriority()`；`getWorkflowInstance()` 变为 `@Nullable`
- `AbstractTaskStateAction` 在独立任务终态跳过 DAG 流转与 varPool 合并，并注销事件总线
- `TaskSubmittedStateAction` / `TaskDispatchStateAction` 对独立任务跳过工作流暂停/停止与 failover 逻辑
- `CommandEngine` 新增 `RUN_TASK_ONLY` 分支；`bootstrapError` 跳过工作流实例状态回写
- `WorkflowEventBusCoordinator` slot 计算使用 `Math.abs` 以兼容负的伪工作流实例 id

### 数据库（3 方言 + 升级脚本）

- `t_ds_command`：新增 `task_definition_code`、`task_definition_version`（NOT NULL DEFAULT 0）
- `t_ds_schedules`：`workflow_definition_code` 改为可空；新增 `task_definition_code`、`task_definition_version`、`schedule_target_type`；新增 `uniq_task_definition_code` 唯一索引
- 新增 `sql/upgrade/3.6.0_schema/{mysql,postgresql}/dolphinscheduler_ddl.sql`
- `Command` 实体新增两个字段；`Schedule` 实体新增 3 个字段与 `ScheduleTargetType`

### 设计约束

- **不创建工作流实例**：`TaskOnlyWorkflowExecution` 的伪 `WorkflowInstance` 只在内存中，id 为负数，绝不入库
- **向后兼容红线**：工作流驱动路径全部通过 `WorkflowTaskRuntimeContext` 保持行为等价；`isStandalone()` 分支均为新增逻辑
- **API 异步语义**：`runTaskDefinition` 返回 command id，任务实例由 master 异步创建

### 第二轮：前端 + 调度 API 补全

- **前端**（任务定义页彻底去工作流化）
  - `service/modules/task-definition`：新增 `runTaskDefinition` API 与 `TaskRunReq` 类型
  - `service/modules/schedules`：新增 `createTaskSchedule` API 与 `CreateTaskScheduleReq` 类型
  - `use-task.ts`：创建任务改走 `save`（不带 `processDefinitionCode`），不再依赖工作流
  - `use-table.ts`：工作流列对独立任务显示 `-`；操作列新增「运行测试」「定时」按钮
  - 新增 `components/run-standalone-modal.tsx`（独立运行弹窗）与 `components/task-timing-modal.tsx`（cron 定时弹窗，复用 `Crontab` 组件）
  - `batch-task.tsx` 接入两个新弹窗
  - `locales/{zh_CN,en_US}/project.ts` 新增 `run_standalone` 等文案
- **后端调度 API 补全**
  - `SchedulerService.insertTaskSchedule` / `SchedulerServiceImpl`：为独立任务创建调度
  - `SchedulerController`：新增 `POST /projects/{projectCode}/schedules/task-definition/{taskCode}`
  - `ScheduleDao.queryByTaskDefinitionCode` + `ScheduleDaoImpl` 实现
- **验证**：UI `vite build` 成功；`vue-tsc --noEmit` 0 错误；后端 6 模块全量编译成功；Spotless 通过

### 第三轮：端到端测试发现并修复的运行时 bug

1. **workerGroup 为 null 导致派发 NPE**：`AbstractTaskInstanceFactory.injectMetadataFromRuntimeContext` 在 runtimeContext 无 workerGroup 时会把 taskInstance.workerGroup 设为 null，`WorkerGroupDispatcherCoordinator` 用其作 ConcurrentHashMap key 触发 NPE。改为总是回退到全局默认 worker group。
2. **command 无限重复消费**：独立任务路径绕过了 `WorkflowExecutionFactory`（那里会删除 command），导致同一 RUN_TASK_ONLY command 被反复消费、反复创建任务实例。改为在 `bootstrapTaskOnlyExecution` 中通过事务显式删除 command。
3. **Worker 回调找不到执行体**：`TaskExecutorEventListenerImpl.getTaskExecution` 只按 workflowInstanceId 查 `workflowRepository`，独立任务 workflowInstanceId=0 查不到。改为先按 taskInstanceId 查 `TaskOnlyExecutionRegistry`。
4. **standalone 模式未注册任务插件**：`StandaloneServer.main` 未调用 `TaskPluginManager.loadTaskPlugin()`（api/master/worker 的 main 才有），导致 standalone 下所有任务插件（含 SHELL）都不可用。已在 StandaloneServer 中补上调用，**顺带修复了 standalone 模式的历史缺陷**。

端到端验证（standalone + shell 插件）结果：
- 独立任务创建成功（无工作流绑定，workflowInstanceId=0）
- `POST /projects/{pc}/executors/task-definition/{code}/run` 返回成功
- Master 消费 command 恰好 1 次（无限循环已修复）
- 任务派发到 Worker 执行（host 正确设置）
- Worker 回调后任务状态流转为终态 FAILURE（本机 `sudo -u` 不兼容导致 shell 执行失败，属 Windows 环境限制）
- `POST /projects/{pc}/schedules/task-definition/{taskCode}` 创建独立任务 cron 调度成功（scheduleTargetType=TASK）

### 第四轮：任务定时栏

- **后端**：`ScheduleVO` 增加 `scheduleTargetType`/`taskDefinitionCode`/`taskDefinitionVersion`/`taskDefinitionName`；新增 `GET /projects/{projectCode}/schedules/task-definition` 查询独立任务调度列表
- **前端**：`service/modules/schedules` 增加 `queryTaskSchedules`；新增 `views/projects/task/definition/task-timing.tsx`，在任务定义页增加「任务定时」Tab，展示任务调度的 crontab/起止时间/状态/worker 组/租户，支持上线、下线、删除
- 验证：`vue-tsc --noEmit` 0 错误；`vite build` 成功；后端模块编译通过

### 第五轮：standalone 数据持久化（运行配置，非源码）

- 问题：standalone 默认 `jdbc:h2:mem:`，进程重启后项目和任务全部丢失
- 修复（运行目录配置）：
  - `application.yaml`：H2 URL 改为 `jdbc:h2:file:./data/dolphinscheduler`，并设置 `spring.sql.init.mode: never`（DB 已初始化，重启不再执行 schema 脚本，避免清空数据）
  - 启动脚本 `run-with-shell-win.sh`：启动前用 `CleanRegistry`（Java JDBC 小程序）清理 `t_ds_jdbc_registry_*` 表——JDBC registry 的 EPHEMERAL 节点属于上一次 JVM 的 owner id，重启后新进程无法更新，必须先清理
  - schema 脚本幂等化：DROP 注释、CREATE 加 IF NOT EXISTS、INSERT 注释（仅在需要重新初始化 DB 时使用）
- 验证：连续两次强杀进程后重启，两个测试项目（PERSIST_CHECK / PERSIST_CHECK_2）均保留

> 注意：这些是**运行目录**的配置改动（target 下），不在 git 版本控制中；如需提交到源码，应修改 `dolphinscheduler-standalone-server/src/main/resources/application.yaml` 的 H2 URL 与 registry 策略。

### 已知限制 / 后续工作

- 独立任务目前只支持当前版本（未实现 `TaskDefinitionLog` 历史版本执行）
- 全局定时页筛选仍未加任务维度（独立任务调度请在「任务定义 → 任务定时」Tab 查看）
- 独立任务注册表的清理依赖终态事件；异常中断路径需进一步压测
- 未做端到端实跑验证（需要带插件 classpath 的 standalone 环境）
