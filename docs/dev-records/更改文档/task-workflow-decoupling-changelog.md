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

### 已知限制 / 后续工作

- 独立任务目前只支持当前版本（未实现 `TaskDefinitionLog` 历史版本执行）
- 前端尚未改造（任务定义页仍显示工作流列、启动弹窗仍查工作流全局参数）
- 独立任务注册表的清理依赖终态事件；异常中断路径需进一步压测
- 未做端到端实跑验证（需要带插件 classpath 的 standalone 环境）
