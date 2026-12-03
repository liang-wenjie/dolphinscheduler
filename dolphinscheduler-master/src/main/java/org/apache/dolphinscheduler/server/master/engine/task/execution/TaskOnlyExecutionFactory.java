/*
 * Licensed to the Apache Software Foundation (ASF) under one or more
 * contributor license agreements.  See the NOTICE file distributed with
 * this work for additional information regarding copyright ownership.
 * The ASF licenses this file to You under the Apache License, Version 2.0
 * (the "License"); you may not use this file except in compliance with
 * the License.  You may obtain a copy of the License at
 *
 *    http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package org.apache.dolphinscheduler.server.master.engine.task.execution;

import org.apache.dolphinscheduler.dao.entity.Command;
import org.apache.dolphinscheduler.dao.entity.Project;
import org.apache.dolphinscheduler.dao.entity.TaskDefinition;
import org.apache.dolphinscheduler.dao.entity.User;
import org.apache.dolphinscheduler.dao.repository.ProjectDao;
import org.apache.dolphinscheduler.dao.repository.TaskDefinitionDao;
import org.apache.dolphinscheduler.dao.repository.UserDao;
import org.apache.dolphinscheduler.server.master.engine.WorkflowEventBus;

import java.util.Date;

import lombok.extern.slf4j.Slf4j;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.stereotype.Component;

/**
 * Creates a {@link TaskOnlyExecution} from a {@link Command} whose type is
 * {@link org.apache.dolphinscheduler.common.enums.CommandType#RUN_TASK_ONLY}.
 */
@Slf4j
@Component
public class TaskOnlyExecutionFactory {

    @Autowired
    private ApplicationContext applicationContext;

    @Autowired
    private TaskDefinitionDao taskDefinitionDao;

    @Autowired
    private ProjectDao projectDao;

    @Autowired
    private UserDao userDao;

    public TaskOnlyExecution create(Command command) {
        final TaskDefinition taskDefinition = taskDefinitionDao.queryByCode(command.getTaskDefinitionCode());
        if (taskDefinition == null) {
            throw new IllegalArgumentException(
                    "Cannot find the task definition: " + command.getTaskDefinitionCode());
        }
        final Project project = projectDao.queryByCode(taskDefinition.getProjectCode());
        if (project == null) {
            throw new IllegalArgumentException(
                    "Cannot find the project: " + taskDefinition.getProjectCode());
        }

        final User executor = userDao.queryDetailsById(command.getExecutorId());

        final StandaloneTaskRuntimeContext runtimeContext = StandaloneTaskRuntimeContext.builder()
                .taskDefinition(taskDefinition)
                .projectCode(taskDefinition.getProjectCode())
                .executorId(command.getExecutorId())
                .executorName(executor == null ? null : executor.getUserName())
                .tenantCode(command.getTenantCode())
                .globalParams(command.getCommandParam())
                .varPool(null)
                .scheduleTime(command.getScheduleTime() == null ? new Date() : command.getScheduleTime())
                .priority(command.getWorkflowInstancePriority() == null
                        ? 2
                        : command.getWorkflowInstancePriority().getCode())
                .dryRun(command.getDryRun() == 1)
                .build();

        return new TaskOnlyExecution(
                applicationContext,
                new WorkflowEventBus(),
                project,
                taskDefinition,
                runtimeContext);
    }
}
