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
ALTER TABLE t_ds_command ADD COLUMN task_definition_code bigint NOT NULL DEFAULT 0;
ALTER TABLE t_ds_command ADD COLUMN task_definition_version int NOT NULL DEFAULT 0;

-- ----------------------------------------------------------------------------
-- Decouple task from workflow: allow a schedule to bind a standalone task.
-- ----------------------------------------------------------------------------
ALTER TABLE t_ds_schedules ALTER COLUMN workflow_definition_code DROP NOT NULL;
ALTER TABLE t_ds_schedules ADD COLUMN name varchar(255) DEFAULT NULL;
ALTER TABLE t_ds_schedules ADD COLUMN task_definition_code bigint DEFAULT NULL;
ALTER TABLE t_ds_schedules ADD COLUMN task_definition_version int DEFAULT NULL;
ALTER TABLE t_ds_schedules ADD COLUMN schedule_target_type int NOT NULL DEFAULT 0;

-- The old unique constraint only allowed one schedule per workflow definition column; it must be
-- dropped because task-only schedules reuse the same table with workflow_definition_code = 0.
ALTER TABLE t_ds_schedules DROP CONSTRAINT IF EXISTS uniq_workflow_definition_code;
DROP INDEX IF EXISTS uniq_workflow_definition_code;

-- Workflow schedules keep task_definition_code = 0, task-only schedules keep workflow_definition_code = 0,
-- so uniqueness is enforced on the pair instead of on a single column.
UPDATE t_ds_schedules SET task_definition_code = 0 WHERE task_definition_code IS NULL;
CREATE UNIQUE INDEX IF NOT EXISTS uniq_schedules_target_code ON t_ds_schedules (workflow_definition_code, task_definition_code);

-- ----------------------------------------------------------------------------
-- Reference a task definition from the task center as a workflow node.
-- ----------------------------------------------------------------------------
ALTER TABLE t_ds_workflow_task_relation ADD COLUMN reference_flag int NOT NULL DEFAULT 0;
ALTER TABLE t_ds_workflow_task_relation_log ADD COLUMN reference_flag int NOT NULL DEFAULT 0;

-- ----------------------------------------------------------------------------
-- Pre-tasks configured on a task definition itself (not a workflow relation).
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS t_ds_task_pre_task
(
    id            serial    not null,
    project_code  bigint    not null,
    task_code     bigint    not null,
    pre_task_code bigint    not null,
    sort_order    int       not null default 0,
    create_time   timestamp not null default current_timestamp,
    update_time   timestamp not null default current_timestamp,
    primary key (id)
);
CREATE UNIQUE INDEX IF NOT EXISTS uk_task_pre_task ON t_ds_task_pre_task (task_code, pre_task_code);
