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

import org.apache.dolphinscheduler.common.enums.Flag;
import org.apache.dolphinscheduler.dao.entity.WorkflowInstance;

import java.util.Date;

import javax.annotation.Nullable;

/**
 * A {@link TaskRuntimeContext} backed by a {@link WorkflowInstance}.
 *
 * <p>This is the behaviour-preserving implementation: every value is read from the workflow
 * instance exactly as the pre-decoupling code did.
 */
public class WorkflowTaskRuntimeContext implements TaskRuntimeContext {

    private final WorkflowInstance workflowInstance;

    public WorkflowTaskRuntimeContext(WorkflowInstance workflowInstance) {
        this.workflowInstance = workflowInstance;
    }

    @Override
    public long getProjectCode() {
        final Long projectCode = workflowInstance.getProjectCode();
        return projectCode == null ? 0L : projectCode;
    }

    @Override
    public int getExecutorId() {
        return workflowInstance.getExecutorId();
    }

    @Override
    @Nullable
    public String getExecutorName() {
        return workflowInstance.getExecutorName();
    }

    @Override
    @Nullable
    public String getTenantCode() {
        return workflowInstance.getTenantCode();
    }

    @Override
    @Nullable
    public String getWorkerGroup() {
        return workflowInstance.getWorkerGroup();
    }

    @Override
    @Nullable
    public Long getEnvironmentCode() {
        return workflowInstance.getEnvironmentCode();
    }

    @Override
    @Nullable
    public String getGlobalParams() {
        return workflowInstance.getGlobalParams();
    }

    @Override
    @Nullable
    public String getVarPool() {
        return workflowInstance.getVarPool();
    }

    @Override
    public Date getScheduleTime() {
        return workflowInstance.getScheduleTime();
    }

    @Override
    public int getPriority() {
        return workflowInstance.getWorkflowInstancePriority().getCode();
    }

    @Override
    public boolean isDryRun() {
        return workflowInstance.getDryRun() == Flag.YES.getCode();
    }

    @Override
    public Integer getWorkflowInstanceId() {
        return workflowInstance.getId();
    }

    @Override
    @Nullable
    public String getWorkflowInstanceName() {
        return workflowInstance.getName();
    }

    @Override
    public Long getWorkflowDefinitionCode() {
        return workflowInstance.getWorkflowDefinitionCode();
    }

    @Override
    public Integer getWorkflowDefinitionVersion() {
        return workflowInstance.getWorkflowDefinitionVersion();
    }

    public WorkflowInstance getWorkflowInstance() {
        return workflowInstance;
    }
}
