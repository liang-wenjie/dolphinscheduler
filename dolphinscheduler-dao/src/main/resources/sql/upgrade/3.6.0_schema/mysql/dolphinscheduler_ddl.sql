-- Licensed to the Apache Software Foundation (ASF) under one or more
-- contributor license agreements.  See the NOTICE file distributed with
-- this work for additional information regarding copyright ownership.
-- The ASF licenses this file to You under the Apache License, Version 2.0
-- (the "License"); you may not use this file except in compliance with
-- the License.  You may obtain a copy of the License at
--
--     http://www.apache.org/licenses/LICENSE-2.0
--
-- Unless required by applicable law or agreed to in writing, software
-- distributed under the License is distributed on an "AS IS" BASIS,
-- WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
-- See the License for the specific language governing permissions and
-- limitations under the License.

-- ----------------------------------------------------------------------------
-- Decouple task from workflow: allow a command to run a standalone task.
-- ----------------------------------------------------------------------------
ALTER TABLE `t_ds_command`
    ADD COLUMN `task_definition_code` bigint(20) NOT NULL DEFAULT 0 COMMENT 'standalone task definition code, only used by RUN_TASK_ONLY command' AFTER `workflow_definition_code`,
    ADD COLUMN `task_definition_version` int(11) NOT NULL DEFAULT 0 COMMENT 'standalone task definition version, only used by RUN_TASK_ONLY command' AFTER `task_definition_code`;

-- ----------------------------------------------------------------------------
-- Decouple task from workflow: allow a schedule to bind a standalone task.
-- ----------------------------------------------------------------------------
ALTER TABLE `t_ds_schedules`
    MODIFY COLUMN `workflow_definition_code` bigint(20) DEFAULT NULL COMMENT 'workflow definition code',
    ADD COLUMN `name` varchar(255) DEFAULT NULL COMMENT 'schedule name, falls back to the target name when empty' AFTER `id`,
    ADD COLUMN `task_definition_code` bigint(20) DEFAULT NULL COMMENT 'standalone task definition code' AFTER `workflow_definition_code`,
    ADD COLUMN `task_definition_version` int(11) DEFAULT NULL COMMENT 'standalone task definition version' AFTER `task_definition_code`,
    ADD COLUMN `schedule_target_type` tinyint(4) NOT NULL DEFAULT 0 COMMENT 'schedule target type: 0 workflow, 1 standalone task' AFTER `task_definition_version`;

-- The old unique key only allowed one schedule per workflow definition column; it must be dropped
-- because task-only schedules reuse the same table with workflow_definition_code = 0.
ALTER TABLE `t_ds_schedules` DROP INDEX `uniq_workflow_definition_code`;

-- Workflow schedules keep task_definition_code = 0, task-only schedules keep workflow_definition_code = 0,
-- so uniqueness is enforced on the pair instead of on a single column.
UPDATE `t_ds_schedules` SET `task_definition_code` = 0 WHERE `task_definition_code` IS NULL;

CREATE UNIQUE INDEX `uniq_schedules_target_code` ON `t_ds_schedules` (`workflow_definition_code`, `task_definition_code`);
