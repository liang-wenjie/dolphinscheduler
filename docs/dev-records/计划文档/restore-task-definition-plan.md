# 任务定义功能恢复计划

## 背景

DolphinScheduler 3.2.0 中存在独立的“任务定义”功能（菜单：任务 → 任务定义），支持跨工作流按任务名检索、批量任务定义、实时任务定义、单任务上线/下线/执行、任务版本切换等。

3.3.0-alpha 起，该独立入口通过 DSIP-59（提交 `a7c8d4d5c`，PR #16397）被移除。任务定义本身作为工作流 DAG 节点仍然保留，但独立页面和独立 CRUD API 被删除。

## 目标

在 `feature/v3.5.0-restore-task-definition` 分支上把该独立功能移回，并合并到 `2dev/master`。

## 方案

1. 以当前 `2dev/master`（HEAD `bbcd9487c`）为基分支创建 `feature/v3.5.0-restore-task-definition`。
2. 使用 `git revert --no-commit a7c8d4d5c` 反向应用 DSIP-59，一次性恢复被删除的页面、API、文档和测试。
3. 手工解决 5 个冲突文件，原则是“恢复旧功能 + 保留 HEAD 后续改进”：
   - 保留 HEAD 的 typed `Result`、DTO、SensitivePropertyUtils、权限检查器等；
   - 补回 DSIP-59 移除的独立任务定义方法、端点、页面。
4. 将在 HEAD 中已被重命名或删除的旧 API 迁移到新等价 API（如 `process-definition` → `workflow-definition`、`putMsg(Map)` → `Result`/`ServiceException`）。
5. 编译验证、格式化、文档归档，然后提交并合并。

## 合并策略

- 新分支合并回 `2dev/master` 时使用 `git merge --no-ff`，保留分支历史。
- 提交信息遵循项目规范：`feat(api): restore standalone task definition feature`。
