# 任务与工作流彻底解耦：技术方案

> 目标：任务定义可独立配置、独立运行、独立查看结果，不依赖任何工作流/工作流实例。
> 基线：`2dev/master` @ `7b9132b58`（已恢复独立任务定义功能）
> 状态：方案设计，未实施

---

## 一、现状诊断

### 1.1 数据层：已经天然解耦（无需改表）

`t_ds_task_definition` 无 `workflow_definition_code` 字段，只有 `project_code`：

```sql
-- dolphinscheduler-dao/src/main/resources/sql/dolphinscheduler_mysql.sql:486
CREATE TABLE `t_ds_task_definition` (
  `code` bigint(20) NOT NULL,
  `project_code` bigint(20) NOT NULL,
  ...  -- 无任何 workflow 外键
)
```

`t_ds_task_instance` 的关键字段全部可空：

```sql
`workflow_instance_id` int(11) DEFAULT NULL,
`workflow_instance_name` varchar(255) DEFAULT NULL,
`project_code` bigint(20) DEFAULT NULL,
```

**结论：数据库层面已支持"无工作流的任务实例"，无需 DDL 变更。**

### 1.2 Worker 层：已解耦

`dolphinscheduler-worker` 中无任何 `getWorkflowInstanceId()` 调用，只消费 `TaskExecutionContext`。

### 1.3 Master 层：硬耦合（核心改造区）

| 耦合点 | 位置 | 性质 |
|---|---|---|
| C1 | `TaskExecution.java:70-75` | 构造函数对 `workflowExecutionGraph`/`workflowEventBus`/`workflowDefinition`/`workflowInstance` 全部 `checkNotNull` |
| C2 | `ITaskExecution.java:94-98` | 接口强制暴露 `getWorkflowEventBus()`/`getWorkflowExecutionGraph()`/`getWorkflowInstance()` |
| C3 | `TaskExecutionContextBuilder.java:150` | `create()` 强制校验 `workflowInstanceHost` |
| C4 | `TaskExecutionContextBuilder.java:94-105` | `buildProcessInstanceRelatedInfo` 是 projectCode/tenantCode/executorId/globalParams 的唯一来源 |
| C5 | `AbstractTaskInstanceFactory.java:93-107` | `injectMetadataFromWorkflowInstance` 是 projectCode/executorId/varPool/dryRun 的唯一注入点 |
| C6 | `TaskExecutionContextFactory.java:88-90, 198-217` | varPool 生成依赖 `workflowInstance.getVarPool()` 与 `workflowExecutionGraph` |
| C7 | `TaskExecutionContextFactory.java:175-180` | `curingParamsService.paramParsingPreparation` 需要 `WorkflowInstance` + `WorkflowDefinition` |
| C8 | `CuringParamsServiceImpl.java:166-323` | 深度读取 `workflowInstance.getCommandParam()/getScheduleTime()/getGlobalParams()/getCmdTypeIfComplement()` |
| C9 | `TaskExecution.compareTo:190` | 优先级排序依赖 `workflowInstance.getWorkflowInstancePriority()` |
| C10 | `CommandEngine.java:143,171-181` | 命令消费后必须解析出 `WorkflowInstance` 才能 bootstrap |

### 1.4 API 层：端点存在但为空壳

```java
// ExecutorServiceImpl.java:388-399
public void execStreamTaskInstance(...) {
    throw new ServiceException("Not supported");   // ← 唯一实现
}
```

3.2.0 时代该端点通过 `StreamingTaskTriggerRequest` → `IStreamingTaskOperator.triggerStreamingTask` 直接投递到 Master。
该链路已被两次重构拆除：
- `IStreamingTaskOperator` — DSIP-61（`9448806af`，master 线程池重构）
- `StreamingTaskTriggerRequest` — DSIP-73（`673687d54`，task-executor 统一）

**关键判断：解耦诉求与 DSIP-59 的移除决策无关，是后续架构演进留下的空洞。**

---

## 二、设计目标与原则

### 2.1 目标

1. **G1**：任务定义可创建、编辑、版本化，无需关联任何工作流。
2. **G2**：任务可"运行测试"，产生一条真实的 `TaskInstance`，在 Worker 上真实执行。
3. **G3**：任务实例可查询日志、查看状态、重跑、停止。
4. **G4**：**不创建任何 `WorkflowInstance` 记录**（这是"彻底"的判定标准）。
5. **G5**：现有工作流执行路径**零行为变更**（向后兼容红线）。

### 2.2 原则

- **不复制执行引擎**：复用现有 `TaskExecution` → 状态机 → Dispatcher → Worker 链路，只替换"上下文来源"。
- **接口隔离**：通过新增 `ITaskOnlyExecution` 抽象，让 `TaskExecution` 的两个来源（工作流驱动 / 独立驱动）共存。
- **不改 DB schema**：优先用现有可空字段 + 新增可选标记列（仅在必要时）。

---

## 三、总体架构

```
                    ┌─────────────────────────────┐
   REST API         │  POST /task-definition/{code}/run │
   (新增)           └──────────────┬──────────────┘
                                   │ 写入 t_ds_command (新 CommandType: RUN_TASK_ONLY)
                                   ▼
   ┌───────────────────────────────────────────────────────────┐
   │ Master: CommandEngine                                      │
   │   ├─ 现有分支: START_PROCESS/... → WorkflowExecution       │
   │   └─ 新增分支: RUN_TASK_ONLY    → TaskOnlyExecution        │
   └───────────────────────────┬───────────────────────────────┘
                               │
              ┌────────────────┴────────────────┐
              ▼                                 ▼
   ┌──────────────────────┐        ┌──────────────────────────┐
   │ TaskOnlyExecution    │        │ TaskExecution (现有)      │
   │ (新增, 无 workflow)   │        │ (工作流驱动, 不变)         │
   │ - 仅持有 TaskDef      │        │ - 持有完整 Workflow 上下文 │
   │ - 独立 EventBus       │        │ - 复用同一状态机           │
   └──────────┬───────────┘        └───────────┬──────────────┘
              └────────────┬───────────────────┘
                           ▼
              ┌────────────────────────────┐
              │ 共用: TaskStateMachine      │
              │      → Dispatcher → Worker  │
              └────────────────────────────┘
```

---

## 四、详细改造清单

### 阶段 0：抽象层准备（不改变任何行为）

#### T0.1 引入 `TaskRuntimeContext` 抽象

新增接口，表达"任务执行所需的最小上下文"，屏蔽工作流来源差异。

**新增** `dolphinscheduler-master/.../engine/task/execution/TaskRuntimeContext.java`：

```java
public interface TaskRuntimeContext {
    long getProjectCode();
    int getExecutorId();
    String getExecutorName();
    String getTenantCode();
    String getGlobalParams();      // 独立任务：来自任务定义或运行参数
    String getVarPool();
    Date getScheduleTime();        // 独立任务：取当前时间
    Integer getWorkflowInstanceId();   // 独立任务：返回 null
    Long getWorkflowDefinitionCode();  // 独立任务：返回 null
    int getPriority();
    boolean isDryRun();
}
```

两个实现：
- `WorkflowTaskRuntimeContext` — 包装现有 `WorkflowInstance`，**行为完全等价**（零风险）。
- `StandaloneTaskRuntimeContext` — 由 `TaskDefinition` + 运行参数构造。

**改动文件**：新增 3 个类，现有代码仅在 C4/C5 处改为接收 `TaskRuntimeContext`。

#### T0.2 `TaskExecutionContextBuilder` 解耦

- `buildProcessInstanceRelatedInfo(WorkflowInstance)` → 新增重载 `buildRuntimeContextRelatedInfo(TaskRuntimeContext)`。
- `create()` 的 `workflowInstanceHost` 校验放宽为：允许 `taskOnly` 模式下取 `masterConfig.getMasterAddress()` 作为 host（该值本来就在 T0.1 之外的 `buildWorkflowInstanceHost` 注入）。
- **保留** `workflowInstanceId=0` 语义（DB 层可空，0 表示无工作流）。

#### T0.3 `AbstractTaskInstanceFactory` 解耦

`injectMetadataFromWorkflowInstance` → 改为 `injectMetadataFromRuntimeContext`，由 `TaskRuntimeContext` 提供 projectCode/executorId/varPool/dryRun。

**验证点**：此阶段结束时，全部现有单测 + `AbstractMasterIntegrationTestCase` 必须全绿，且行为无差异。

---

### 阶段 1：新增 Command 类型与 Master 执行路径

#### T1.1 新增 `CommandType.RUN_TASK_ONLY`

```java
// dolphinscheduler-common/.../enums/CommandType.java
RUN_TASK_ONLY(14, "run a standalone task definition without workflow"),
```

注意：`t_ds_command` 表已有 `workflow_instance_id` 可空字段，无需 DDL。

#### T1.2 新增 `TaskOnlyExecution`

**新增** `dolphinscheduler-master/.../engine/task/execution/TaskOnlyExecution.java`：

```java
public class TaskOnlyExecution implements ITaskExecution {
    private final Project project;
    private final TaskDefinition taskDefinition;
    private TaskInstance taskInstance;
    private TaskExecutionContext taskExecutionContext;
    private final WorkflowEventBus taskEventBus;   // 独立实例，不挂 workflow
    // getWorkflowInstance() 返回 null
    // getWorkflowExecutionGraph() 返回 null（或空实现 NoopExecutionGraph）
}
```

关键设计：
- **不实现** `getWorkflowInstance()` 的 `checkNotNull` 语义 → 改为 `@Nullable`，并同步修改 `ITaskExecution` 接口。
- 状态机复用：`TaskSubmittedStateAction` → `TaskDispatchStateAction` → `TaskRunningStateAction` → `TaskSuccessStateAction` 全部无需改动，因为它们只操作 `taskInstance`。
- `compareTo` 的 `workflowInstance.getWorkflowInstancePriority()` 改为可空回退到 `taskDefinition.getTaskPriority()`。

#### T1.3 `CommandEngine` 增加分支

```java
// CommandEngine.java 命令分发处
case RUN_TASK_ONLY:
    handleRunTaskOnly(command);   // 不走 WorkflowExecution，直接构建 TaskOnlyExecution
    break;
```

`handleRunTaskOnly` 职责：
1. 按 `command.getTaskDefinitionCode()` 加载 `TaskDefinition` + `Project`。
2. 构造 `StandaloneTaskRuntimeContext`。
3. 创建 `TaskOnlyExecution`，`initializeFirstRunTaskInstance()`。
4. 发布 `TaskStartLifecycleEvent` 进入现有状态机。
5. 任务终态时**不**回写 `WorkflowInstance` 状态（`TaskOnlyExecution` 没有 workflowInstance）。

#### T1.4 生命周期事件隔离

现有 `TaskSuccessLifecycleEventHandler` 等会回调 `workflowExecution`。需增加判断：

```java
if (taskExecution instanceof TaskOnlyExecution) {
    // 仅记录任务终态，不触发 workflow 状态流转
    return;
}
```

**这是最容易出错的地方**，必须逐个 handler 审查。

---

### 阶段 2：参数解析解耦

#### T2.1 `CuringParamsServiceImpl` 增加独立任务重载

现有 `paramParsingPreparation(TaskInstance, AbstractParameters, WorkflowInstance, String, String)` 深度依赖 workflow。

**新增**重载：

```java
Map<String, Property> paramParsingPreparationForStandaloneTask(
        TaskInstance taskInstance,
        AbstractParameters baseParam,
        Project project,
        Map<String, String> startParams);   // 直接来自 API
```

内部复用现有 `buildBusinessParams` 逻辑，但：
- `system.workflow.instance.id` → 填 `"0"`
- `system.workflow.definition.code` → 填 `"0"`
- `system.schedule.time` → 取当前时间或用户指定
- `globalParams` → 来自 `TaskDefinition` 的 `taskParams` 中 `varPool`/`localParams`，或 API 传入

**影响面**：`CuringParamsServiceImplTest` 需补充新重载的用例。

#### T2.2 varPool 生成简化

`generateTaskInstanceVarPool` 在独立任务场景下退化为：

```java
return VarPoolUtils.deserializeVarPool(
    Optional.ofNullable(taskDefinition.getVarPool()).orElse("[]"));
```

即：不依赖前驱节点，只用任务定义自身的 varPool。

---

### 阶段 3：API 层

#### T3.1 新增运行端点

```
POST /projects/{projectCode}/task-definition/{code}/run
Body: {
  "version": 1,
  "startParams": "{\"k\":\"v\"}",     // 可选
  "workerGroup": "default",            // 可选，默认取任务定义
  "environmentCode": -1,               // 可选
  "dryRun": 0                          // 可选
}
Response: { "taskInstanceId": 12345 }
```

#### T3.2 实现 `execTaskInstance`（替换空壳）

```java
// ExecutorServiceImpl.java
public void execTaskInstance(User loginUser, long projectCode, long taskDefinitionCode,
                             int version, ..., Map<String, String> startParams) {
    // 1. 校验项目权限 + 任务定义存在且属于该项目
    // 2. 校验任务定义状态（是否允许运行）
    // 3. 组装 Command(cmdType=RUN_TASK_ONLY, taskDefinitionCode, taskDefinitionVersion, ...)
    // 4. commandService.insertCommand(command)
    // 5. Master 消费
}
```

**复用** `CommandService.insertCommand`，不需要新的投递机制（这是相比 3.2.0 的 RPC 直投更简洁的做法）。

#### T3.3 保留 `execStreamTaskInstance` 兼容

现有空壳端点继续返回"不支持"，或标记 `@Deprecated`。不破坏现有调用方。

---

### 阶段 4：前端改造

#### T4.1 任务定义页去工作流化

| 文件 | 改动 |
|---|---|
| `use-task.ts:45` | 去掉 `processDefinitionCode` 必填，创建时走 `createTaskDefinition`（非 `saveSingle`） |
| `use-table.ts:95-103` | 工作流名称/状态列改为可空显示（`-`） |
| `use-table.ts:169,230` | 删除/发布操作去掉"依赖工作流"校验 |
| `use-start.tsx:108` | 启动弹窗不再查询工作流全局参数 |
| `start-modal.tsx` | 启动参数改为任务自身参数 |

#### T4.2 新增"运行测试"入口

在任务定义列表操作列增加"运行"按钮 → 调用 T3.1 端点 → 跳转任务实例详情。

#### T4.3 任务实例页兼容

`t_ds_task_instance.workflow_instance_id` 为空时，列表展示 `-`，点击不跳转工作流实例详情。

---

### 阶段 5：测试与验证

| 层级 | 内容 |
|---|---|
| 单测 | `TaskExecutionContextFactoryTest` 新增独立任务用例；`CuringParamsServiceImplTest` 新增重载用例 |
| 集成 | 新增 `TaskOnlyExecutionIntegrationTest`（`AbstractMasterIntegrationTestCase`），验证：提交 → 派发 → 成功 → 无 workflowInstance 记录 |
| 回归 | 全量 `dolphinscheduler-master` 测试套件必须全绿（G5 红线） |
| E2E | 手动：创建任务 → 运行 → 查看日志 → 重跑 |
| 数据校验 | 运行后 `select count(*) from t_ds_workflow_instance` 增量为 0 |

---

## 五、风险与对策

| 风险 | 等级 | 对策 |
|---|---|---|
| R1 生命周期 handler 误触发 workflow 流转 | **高** | 阶段 1.4 逐个 handler 审查 + 集成测试覆盖 |
| R2 `CuringParamsServiceImpl` 隐藏依赖 | **高** | 先写重载 + 单测，再切换调用方 |
| R3 `compareTo` 排序 NPE | 中 | 可空回退 + 单测 |
| R4 任务组/告警/超时链路遗漏 | 中 | 任务组 ID、告警组 ID 从 `TaskDefinition` 取（已有字段） |
| R5 与未来上游重构冲突 | 中 | 改动集中在新增类，尽量少改现有类签名 |
| R6 失败重试/失败转移语义 | 中 | 独立任务不支持 failover（无 workflow），重试走 `RetryTaskInstanceFactory` |

---

## 六、工作量估算

| 阶段 | 内容 | 人日 |
|---|---|---|
| 阶段 0 | 抽象层（TaskRuntimeContext 等） | 4-5 |
| 阶段 1 | Command + TaskOnlyExecution + handler 隔离 | 6-8 |
| 阶段 2 | 参数解析解耦 | 3-4 |
| 阶段 3 | API 层 | 2-3 |
| 阶段 4 | 前端 | 3-4 |
| 阶段 5 | 测试与回归 | 5-6 |
| **合计** | | **23-30 人日** |

> 不含：产品设计评审、UI 视觉稿、文档、社区 PR 评审周期。

---

## 七、建议的落地顺序

1. **先做垂直切片**：阶段 0 + 阶段 1 最小闭环（一个 SHELL 任务能跑通），验证架构可行性。**约 8-10 人日。**
2. 切片验证通过后，补齐阶段 2/3/4。
3. 最后做全量回归 + 文档。

**里程碑 M1（可演示）**：通过 API 提交一个独立 SHELL 任务，在 Worker 上执行成功，`t_ds_workflow_instance` 无新增记录。
**里程碑 M2（可用）**：UI 上可创建任务、点运行、看日志、重跑。

---

## 八、待确认事项

1. **独立任务是否需要调度（cron）**？若需要，要接入 `scheduler-plugin`，工作量 +5 人日。
2. **独立任务的并发控制**：是否复用任务组（`task_group_id`）机制？建议复用。
3. **是否需要"任务版本"概念**：现有 `TaskDefinitionLog` 已支持，独立运行时可指定 version。
4. **告警**：独立任务失败是否发告警？建议支持，复用 `warningGroupId`。
