# 开发文档：独立任务定义功能恢复实现说明

## 需求来源

用户希望在 2dev/master 上恢复 3.2.0 时代被 DSIP-59 移除的独立任务定义功能，通过新建分支开发再合并回来。

## 关键代码位置

### 后端

- `dolphinscheduler-api/.../controller/TaskDefinitionController.java`
  - 恢复的独立端点：`POST /projects/{projectCode}/task-definition`、`POST .../save-single`、`PUT .../{code}`、`PUT .../{code}/with-upstream`、`DELETE .../{code}`、`GET ...`（分页）、`POST .../{code}/release`。
  - 保留 HEAD 的 `Result<PageInfo<...>>`、`Result<TaskDefinitionVO>` 返回类型与 `SensitivePropertyUtils.mask()`。
  - 保留 HEAD 已有的版本查询/切换/删除、详情查询、生成任务编码等端点。
- `dolphinscheduler-api/.../controller/v2/TaskDefinitionV2Controller.java`
  - 在 HEAD 中已被后续清理提交 `dc38d34f9` 整文件删除；本次随 revert 恢复，包含 create/delete/update/get/filter 五个端点。
- `dolphinscheduler-api/.../service/TaskDefinitionService.java` 与 `impl/TaskDefinitionServiceImpl.java`
  - 补回 `createTaskDefinition`、`createTaskBindsWorkFlow`、`updateTaskDefinition`、`updateTaskWithUpstream`、`filterTaskDefinition`、`queryTaskDefinitionListPaging` 等。
  - 旧版 `Map<String, Object>` 返回全部迁移为 `Result`；错误路径改为抛 `ServiceException`。
  - 使用 `projectService.checkHasProjectWritePermissionThrowException` / `checkProjectAndAuthThrowException` 做权限校验。
- `dolphinscheduler-dao/.../mapper/TaskDefinitionMapper.java` 与 `.xml`
  - 补回 `queryDefineListPaging`。

### 前端

- `dolphinscheduler-ui/src/views/projects/task/definition/`
  - 恢复 `index.tsx`、`batch-task.tsx`、`stream-task.tsx`、`use-table.ts`、`use-stream-table.ts`、`use-task.ts`、`use-version.ts`、`components/start-modal.tsx`、`components/version-modal.tsx` 等。
- `dolphinscheduler-ui/src/router/modules/projects.ts`、`layouts/content/use-dataList.ts`、`locales/{en_US,zh_CN}/menu.ts`
  - 恢复路由 `/projects/:projectCode/task/definitions` 与菜单项。
- `dolphinscheduler-ui/src/service/modules/task-definition/`
  - 恢复分页查询、详情、更新、删除、上线/下线、版本切换、启动单任务等 API 封装及类型。
- 适配：`process-definition` → `workflow-definition`，`queryProcessDefinitionByCode` → `queryWorkflowDefinitionByCode`，响应字段 `processDefinition` → `workflowDefinition`；`formatData` 输出字段 `workflowDefinitionCode` 映射回后端参数 `processDefinitionCode`。

## 与 HEAD 的差异处理原则

1. **只移回被 DSIP-59 删除的独立功能**，不回退 HEAD 之后的其他重构。
2. 后续新增的能力（typed Result、DTO V2、权限检查器、敏感信息脱敏）一律保留。
3. 被删除或重命名的旧 API 用当前 HEAD 中等价的 API 替代，不复活已被清理的无用代码——V2 controller 与两个 DTO 是例外，因为它们是本次要恢复的功能的一部分。

## 已知限制

- `queryTaskDefinitionListPaging` 的分页基于 `filterTaskDefinition` + `queryDefineListByCodeList` 实现，`taskExecuteType` 为内存过滤；若要严格按 DSIP-59 前的 SQL 分页，需要先将 DAO 模块 install 到本地仓库后启用 `queryDefineListPaging`。
- `updateTaskUpstreams` 因 `ProcessTaskRelationService` 在 HEAD 中被删除，仅做近似处理（记录上游变化，不重写 DAG）。
