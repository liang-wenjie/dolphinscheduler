# 变更记录：恢复独立任务定义功能

## [Unreleased] — feature/v3.5.0-restore-task-definition

### Added

- 恢复“任务 → 任务定义”独立页面，包含批量任务定义、实时任务定义、任务执行、任务版本管理。
- 恢复后端独立任务定义 API：创建、绑定工作流创建、更新、带上游更新、删除、分页查询、上线/下线、版本切换等。
- 恢复 `TaskDefinitionV2Controller` 及依赖的 `TaskCreateRequest` / `TaskUpdateRequest` DTO。
- 恢复 `TaskDefinitionMapper.queryDefineListPaging` 及对应 MyBatis 映射。
- 恢复中英文任务定义文档和截图。
- 新增 `docs/dev-records/` 溯源文档（开发、计划、更改、扫描）。

### Changed

- 将旧版基于 `Map<String, Object>` 的 service 返回迁移为 HEAD 的 `Result` 契约。
- 权限检查改用当前 HEAD 的 `projectService.checkHasProjectWritePermissionThrowException` / `checkProjectAndAuthThrowException` 以及 `TaskDatasourcePermissionChecker`、`TaskSubWorkflowPermissionChecker`。
- 前端 `process-definition` 相关调用迁移到 `workflow-definition`（`queryWorkflowDefinitionByCode`）。

### Notes

- 本次变更通过逆向应用 DSIP-59（`a7c8d4d5c`）实现，随后针对 HEAD 的后续重构做了适配。
- `updateTaskUpstreams` 因 HEAD 已移除 `ProcessTaskRelationService`，暂以 `WorkflowTaskRelationDao` 做近似处理，仅记录上游变化，不重写 DAG；完整 DAG 语义需后续单独恢复相关服务。
