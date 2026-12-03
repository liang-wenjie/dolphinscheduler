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

import org.apache.dolphinscheduler.common.enums.Priority;
import org.apache.dolphinscheduler.dao.entity.TaskDefinition;
import org.apache.dolphinscheduler.dao.entity.WorkflowInstance;

import java.util.Date;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/**
 * Tests for the task/workflow decoupling runtime contexts.
 */
class TaskRuntimeContextTest {

    @Test
    void standaloneContextShouldNotBeAttachedToAnyWorkflow() {
        final TaskDefinition taskDefinition = new TaskDefinition();
        taskDefinition.setCode(123456L);
        taskDefinition.setProjectCode(789L);
        taskDefinition.setTaskPriority(Priority.MEDIUM);

        final TaskRuntimeContext context = StandaloneTaskRuntimeContext.builder()
                .taskDefinition(taskDefinition)
                .projectCode(789L)
                .executorId(1)
                .executorName("admin")
                .tenantCode("default")
                .globalParams("[]")
                .varPool(null)
                .scheduleTime(new Date())
                .priority(2)
                .dryRun(false)
                .build();

        Assertions.assertTrue(context.isStandalone());
        Assertions.assertNull(context.getWorkflowInstanceId());
        Assertions.assertNull(context.getWorkflowInstanceName());
        Assertions.assertNull(context.getWorkflowDefinitionCode());
        Assertions.assertNull(context.getWorkflowDefinitionVersion());
        Assertions.assertEquals(789L, context.getProjectCode());
        Assertions.assertEquals(1, context.getExecutorId());
    }

    @Test
    void workflowContextShouldExposeTheWorkflowInstance() {
        final WorkflowInstance workflowInstance = new WorkflowInstance();
        workflowInstance.setId(42);
        workflowInstance.setName("test-workflow");
        workflowInstance.setProjectCode(789L);
        workflowInstance.setWorkflowDefinitionCode(999L);
        workflowInstance.setWorkflowDefinitionVersion(3);
        workflowInstance.setWorkflowInstancePriority(Priority.HIGH);
        workflowInstance.setExecutorId(1);
        workflowInstance.setExecutorName("admin");
        workflowInstance.setTenantCode("default");
        workflowInstance.setScheduleTime(new Date());

        final WorkflowTaskRuntimeContext context = new WorkflowTaskRuntimeContext(workflowInstance);

        Assertions.assertFalse(context.isStandalone());
        Assertions.assertEquals(42, context.getWorkflowInstanceId());
        Assertions.assertEquals("test-workflow", context.getWorkflowInstanceName());
        Assertions.assertEquals(999L, context.getWorkflowDefinitionCode());
        Assertions.assertEquals(3, context.getWorkflowDefinitionVersion());
        Assertions.assertEquals(Priority.HIGH.getCode(), context.getPriority());
    }
}
