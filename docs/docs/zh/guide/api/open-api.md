# API 调用

## 背景

一般都是通过页面来创建项目、流程等，但是与第三方系统集成就需要通过调用 API 来管理项目、流程。

## 操作步骤

### 创建 token

1. 登录调度系统，点击 "安全中心"，再点击左侧的 "令牌管理"，点击 "令牌管理" 创建令牌。

![create-token](../../../../img/new_ui/dev/security/create-token.png)

2. 选择 "失效时间" (Token 有效期)，选择 "用户" (以指定的用户执行接口操作)，点击 "生成令牌" ，拷贝 Token 字符串，然后点击 "提交" 。

![token-expiration](../../../../img/new_ui/dev/open-api/token_expiration.png)

### 使用案例

#### 查询项目列表信息

1. 打开 API 文档页面

> 地址：http://{api server ip}:12345/dolphinscheduler/swagger-ui/index.html?language=zh_CN&lang=cn

![api-doc](../../../../img/new_ui/dev/open-api/api_doc.png)

2. 选一个测试的接口，本次测试选取的接口是：查询所有项目

> projects/list

3. 打开 Postman，填写接口地址，并在 Headers 中填写 Token，发送请求后即可查看结果

   ```
   token: 刚刚生成的 Token
   ```

![api-test](../../../../img/new_ui/dev/open-api/api_test.png)

#### 创建项目

这里演示如何使用调用 api 来创建对应的项目。

通过查阅 api 文档，在 Postman 的 Headers 中配置 KEY 为 Accept，VALUE 为 application/json 的参数。

![create-project01](../../../../img/new_ui/dev/open-api/create_project01.png)

然后再 Body 中配置所需的 projectName 和 description 参数。

![create-project02](../../../../img/new_ui/dev/open-api/create_project02.png)

检查 post 请求结果。

![create-project03](../../../../img/new_ui/dev/open-api/create_project03.png)

返回 msg 信息为 "success"，说明我们已经成功通过 API 的方式创建了项目。

如果您对创建项目的源码感兴趣，欢迎继续阅读下面内容

### 附:创建项目源码

![api-source01](../../../../img/new_ui/dev/open-api/api_source01.png)

![api-source02](../../../../img/new_ui/dev/open-api/api_source02.png)

---

## 本定制版本新增接口对接清单

> 相对上游基线 `4cefe3078`（`origin/dev`）新增的 24 个接口，对应分支 `feature/v3.6.0-task-workflow-decoupling`。
> 全部接口由 springdoc 收录，以运行中的 Swagger UI 为准；源码位置见每节标题。

### 通用约定

| 项 | 说明 |
| --- | --- |
| Base URL | `http://{api-server-ip}:12345/dolphinscheduler`（`server.servlet.context-path=/dolphinscheduler/`） |
| 鉴权 | 与安全中心 → 令牌管理生成的 Token 一致，所有请求 Header 传 `token: <Token>` |
| 响应包装 | `Result`：`code`（0 为成功）、`msg`、`data`；HTTP 状态码按方法（201/200） |
| Swagger 分组 | `v1`（除 `/v2/**` 外全部接口）、`v2`（`/v2/**`）；JSON 见 `/dolphinscheduler/v3/api-docs/v1`、`/v3/api-docs/v2` |
| 参数风格 | 沿用 legacy 风格：大量 `@RequestParam` / 表单参数，仅标明的接口使用 JSON `@RequestBody` |

### 一、任务定义 v1（`TaskDefinitionController`）

类级路径：`projects/{projectCode}/task-definition`

| 方法 | 路径 | 参数 | 返回 / 说明 |
| --- | --- | --- | --- |
| POST | `/` | Query/表单：`taskDefinitionJson`（必填，任务定义 JSON） | `Result`；创建独立任务定义（不绑定工作流），201 |
| POST | `/save-single` | `processDefinitionCode`（必填）、`taskDefinitionJsonObj`（必填）、`upstreamCodes`（可选，逗号分隔） | `Result`；创建绑定指定工作流的单个任务，201 |
| PUT | `/{code}` | Path `code`；`taskDefinitionJsonObj`（必填） | `Result`；更新任务定义（新版本） |
| PUT | `/{code}/with-upstream` | Path `code`；`taskDefinitionJsonObj`（必填）、`upstreamCodes`（可选） | `Result`；更新任务定义并同时处理工作流上游连线 |
| DELETE | `/{code}` | Path `code` | `Result`；按 code 删除任务定义（含删除保护，见下文） |
| GET | `/` | `searchTaskName`、`taskType`、`taskExecuteType`（默认 `BATCH`）、`pageNo`、`pageSize`（后两者必填） | `Result<PageInfo<TaskMainInfo>>`；任务中心分页列表，含 `preTaskNames` |
| GET | `/{code}/references` | Path `code` | `Result<List<TaskDefinitionReference>>`；查询引用该任务的工作流及钉住版本、上游任务名、发布状态 |
| POST | `/{code}/references/upgrade` | Path `code`；Body 裸数组 `[workflowDefinitionCode, ...]`（可省略/空数组表示全部） | `Result<Integer>`；把选定工作流的引用升级到任务最新版本，返回升级个数 |
| GET | `/{code}/pre-tasks` | Path `code` | `Result<List<TaskPreTaskVO>>`；查询任务自身配置的前置任务（按 `sort_order` 升序） |
| PUT | `/{code}/pre-tasks` | Path `code`；Body 裸数组 `[preTaskCode, ...]`（空数组清空） | `Result<Void>`；全量替换前置任务配置；同项目、不可选自身、去重、BFS 防环 |
| GET | `/{code}/pre-task-references` | Path `code` | `Result<List<TaskPreTaskVO>>`；查询哪些任务把该任务用作前置任务（删除保护依据） |

`TaskPreTaskVO` 字段：`code / name / version / taskType`。
`TaskDefinitionReference` 字段：`taskDefinitionCode / taskDefinitionVersion / latestTaskDefinitionVersion / workflowDefinitionCode / workflowDefinitionName / workflowDefinitionVersion / releaseState / upstreamTaskNames`。
`TaskMainInfo` 新增字段：`preTaskNames`（List<String>，前置任务名列表；与工作流 DAG 的「上游任务」不是同一概念）。
> 字段名坑：列表接口返回的是 `taskName / taskCode / taskVersion / taskType`，不是 `name / code / version`；筛选参数名为 `searchTaskName`（不是 `searchVal`）。

### 二、任务定义 v2（`TaskDefinitionV2Controller`）

类级路径：`v2/tasks`（JSON API，均在 Swagger `v2` 分组）

| 方法 | 路径 | 参数 | 返回 / 说明 |
| --- | --- | --- | --- |
| POST | `/` | `Content-Type: application/json`；Body `TaskCreateRequest` | `Result<TaskDefinition>`，201；创建任务定义 |
| DELETE | `/{code}` | Path `code` | `Result`；按 code 删除任务定义 |
| PUT | `/{code}` | Path `code`；Body `TaskUpdateRequest` | `Result<TaskDefinition>`；更新任务定义 |
| GET | `/{code}` | Path `code` | `Result<TaskDefinition>`；查询任务定义详情 |
| POST | `/query` | `Content-Type: application/json`；Body `TaskFilterRequest`（`projectName / name / taskType` + 分页字段） | `Result<PageInfo<TaskDefinition>>`；条件分页查询 |

`TaskCreateRequest` 含：`workflowCode / name / description / projectCode / taskType / taskParams / flag / taskPriority / workerGroup / environmentCode / failRetryTimes / failRetryInterval / timeout / timeoutFlag / timeoutNotifyStrategy / resourceIds / taskGroupId / taskGroupPriority / cpuQuota / memoryMax / upstreamTasksCodes`；`TaskUpdateRequest` 同上但无 `projectCode`。

### 三、独立任务运行（`ExecutorController`）

类级路径：`projects/{projectCode}/executors`

| 方法 | 路径 | 参数 | 返回 / 说明 |
| --- | --- | --- | --- |
| POST | `/task-definition/{code}/run` | Path `projectCode`、`code`；Query `version`（默认 0=最新）、`workerGroup`、`tenantCode`、`environmentCode`、`startParams`（JSON 字符串，如 `{"k":"v"}`）、`dryRun`（默认 0） | `Result<Integer>`：command id；不创建工作流实例直接运行任务定义，前置任务会在派发前按序串行执行 |

### 四、独立任务定时（`SchedulerController`）

类级路径：`projects/{projectCode}/schedules`

| 方法 | 路径 | 参数 | 返回 / 说明 |
| --- | --- | --- | --- |
| POST | `/task-definition/{taskCode}` | Path `projectCode`、`taskCode`；Query `schedule`（必填，cron JSON）、`taskDefinitionVersion`（默认 0）、`warningType`、`warningGroupId`、`failureStrategy`、`workerGroup`、`tenantCode`、`environmentCode`、`workflowInstancePriority`、`name`（可选定时名称） | `Result<Schedule>`，201；为独立任务创建定时 |
| PUT | `/task-definition/{id}` | Path `projectCode`、`id`（**定时 ID，非 taskCode**）；Query `schedule`（必填）及上述可选字段，另支持 `taskDefinitionCode`、`taskDefinitionVersion`、`name` | `Result<Schedule>`；更新任务定时，可切换绑定的任务定义 |
| POST | `/task-definition/{id}/online` | Path `projectCode`、`id`（定时 ID） | `Result<Boolean>`；上线任务定时 |
| POST | `/task-definition/{id}/offline` | Path `projectCode`、`id`（定时 ID） | `Result<Boolean>`；下线任务定时 |
| DELETE | `/task-definition/{id}` | Path `projectCode`、`id`（定时 ID） | `Result`；删除任务定时 |
| GET | `/task-definition` | Path `projectCode` | `Result<List<ScheduleVO>>`；仅查询独立任务定时列表 |

`ScheduleVO` 新增字段：`name`、`scheduleTargetType`、`taskDefinitionCode`、`taskDefinitionVersion`、`taskDefinitionName`、`taskDefinitionType`、`triggerType`。`schedule` 表达式示例：`{"startTime":"1996-08-08 00:00:00","endTime":"2200-08-08 00:00:00","timezoneId":"Asia/Shanghai","crontab":"0 0 3 * * ? *"}`。

### 五、脚本开发控制台（`ScriptConsoleController`）

类级路径：`projects/{projectCode}/script-console`

| 方法 | 路径 | 参数 | 返回 / 说明 |
| --- | --- | --- | --- |
| POST | `/run` | Path `projectCode`；Query/表单 `language`（必填，`SHELL` / `PYTHON` / `JAVASCRIPT` / `SQL`）、`content`（必填）、`datasourceId`（SQL 必填） | `Result<Map>`；直接执行脚本并返回 `success / exitCode / stdout / stderr / durationMs`；SQL 另返回 `columns / rows`（最多 500 行，单元格截断 1000 字符）或非查询的 `updateCount` |

> 启用条件：控制器带 `@ConditionalOnProperty(name = "script-console.enabled", havingValue = "true")`，需在 `application.yaml` 配置 `script-console.enabled: true` 才会注册该接口，默认关闭。

超时由环境变量 `DS_SCRIPT_CONSOLE_TIMEOUT_SECONDS` 控制（默认 60 秒），解释器可由 `DS_SCRIPT_CONSOLE_SHELL_CMD` / `DS_SCRIPT_CONSOLE_PYTHON_CMD` / `DS_SCRIPT_CONSOLE_NODE_CMD` 覆盖；输出上限 1,000,000 字符。需要项目写权限。

### 新增错误码（`api.enums.Status`）

| code | 枚举 | 含义 |
| --- | --- | --- |
| 1403004 | `TASK_DEFINITION_REFERENCED_BY_WORKFLOW` | 任务定义已被工作流引用，需先从工作流移除 |
| 1403005 | `TASK_DEFINITION_HAS_SCHEDULE` | 任务定义存在独立定时，需先删除定时 |
| 1403006 | `TASK_PRE_TASK_CYCLE` | 前置任务形成循环依赖 |
| 1403007 | `TASK_PRE_TASK_INVALID` | 前置任务不合法（须同项目且不能是自身） |
| 1403008 | `TASK_DEFINITION_REFERENCED_BY_PRE_TASK` | 任务已被其他任务用作前置任务，需先解除 |
| 1404001 | `SCRIPT_CONSOLE_EXECUTE_ERROR` | 脚本控制台执行错误 |
| 1404002 | `SCRIPT_LANGUAGE_NOT_SUPPORTED` | 不支持的脚本语言 |
| 1404003 | `SCRIPT_EXECUTE_TIMEOUT` | 脚本执行超时 |
| 1404004 | `SCRIPT_DATASOURCE_NOT_EXIST` | 数据源不存在 |
| 1404005 | `SCRIPT_DATASOURCE_REQUIRED` | SQL 脚本未选择数据源 |
| 1404006 | `SCRIPT_CONTENT_EMPTY` | 脚本内容为空 |

### 对接注意事项

1. **裸数组 Body**：`/references/upgrade` 与 `PUT /{code}/pre-tasks` 的请求体是 JSON 数组（如 `[191421611695072]`），不是对象包装；`Content-Type: application/json`。
2. **删除保护顺序（后端强校验，无法绕过）**：独立定时 `1403005` → 被工作流引用 `1403004` → 被其他任务用作前置任务 `1403008` → 才真正删除。通过 API/脚本删除同样触发。
3. **前置任务 vs 上游任务**：`pre-tasks` 属于任务自身，运行时按 `sort_order` 串行执行（不依赖工作流，单任务运行也生效，任一失败则本任务不执行）；工作流 DAG 的连线是「上游任务」，两者互不相干。前置任务不钉版本，始终解析最新版本；前置任务实例为独立 standalone 实例（`workflow_instance_id = 0`），在任务实例页查看。
4. **引用节点版本钉住**：工作流引用任务中心的任务时记录 `(code, version)`，任务中心升级版本不会自动影响已保存的工作流，需调用 `/references/upgrade` 显式升级；关系表 `t_ds_workflow_task_relation.reference_flag=1` 标记引用节点（只读）。
5. **前端内嵌集成（非 REST 接口）**：DolphinScheduler UI 支持 `?embed=1` 隐藏顶部导航栏，例如 `https://{host}/dolphinscheduler/ui/projects/{projectCode}/workflow-definition?embed=1`；需同源或配置 CORS / `SameSite=None; Secure`、放行 `X-Frame-Options` / CSP `frame-ancestors`，反向代理同时转发 `/dolphinscheduler/ui/**` 与 `/dolphinscheduler/**`。
6. **存量库升级**：需执行 `dolphinscheduler-dao/src/main/resources/sql/upgrade/3.6.0_schema/{mysql,postgresql}/dolphinscheduler_ddl.sql`（含 `t_ds_task_pre_task` 建表、`t_ds_workflow_task_relation`/`_log` 的 `reference_flag` 加列、`t_ds_command` 与 `t_ds_schedules` 扩展列及唯一索引调整）；H2 无升级脚本，需手工 DDL。
