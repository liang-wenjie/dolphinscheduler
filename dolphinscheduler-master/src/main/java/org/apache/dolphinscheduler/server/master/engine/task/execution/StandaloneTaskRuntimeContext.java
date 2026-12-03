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

import org.apache.dolphinscheduler.dao.entity.TaskDefinition;

import java.util.Date;

import javax.annotation.Nullable;

import lombok.Builder;
import lombok.Getter;

/**
 * A {@link TaskRuntimeContext} for a task that runs without any workflow.
 *
 * <p>All runtime metadata is taken from the {@link TaskDefinition} itself plus the parameters
 * supplied when the user triggers the run. Workflow-scoped values (workflow instance id/name,
 * workflow definition code/version) are {@code null}.
 */
@Getter
@Builder
public class StandaloneTaskRuntimeContext implements TaskRuntimeContext {

    private final TaskDefinition taskDefinition;

    private final long projectCode;

    private final int executorId;

    @Nullable
    private final String executorName;

    @Nullable
    private final String tenantCode;

    /**
     * Standalone tasks have no workflow-level worker group / environment defaults; they use the
     * values carried by the task definition itself.
     */
    @Nullable
    private final String workerGroup;

    @Nullable
    private final Long environmentCode;

    /**
     * Serialized global params supplied at run time. Falls back to the task definition's own
     * var pool when absent.
     */
    @Nullable
    private final String globalParams;

    /**
     * Serialized var pool. For a standalone task this is the task definition's var pool.
     */
    @Nullable
    private final String varPool;

    private final Date scheduleTime;

    private final int priority;

    private final boolean dryRun;

    @Override
    public long getProjectCode() {
        return projectCode;
    }

    @Override
    public int getExecutorId() {
        return executorId;
    }

    @Override
    @Nullable
    public String getExecutorName() {
        return executorName;
    }

    @Override
    @Nullable
    public String getTenantCode() {
        return tenantCode;
    }

    @Override
    @Nullable
    public String getWorkerGroup() {
        return workerGroup;
    }

    @Override
    @Nullable
    public Long getEnvironmentCode() {
        return environmentCode;
    }

    @Override
    @Nullable
    public String getGlobalParams() {
        return globalParams;
    }

    @Override
    @Nullable
    public String getVarPool() {
        return varPool;
    }

    @Override
    public Date getScheduleTime() {
        return scheduleTime;
    }

    @Override
    public int getPriority() {
        return priority;
    }

    @Override
    public boolean isDryRun() {
        return dryRun;
    }

    @Override
    public Integer getWorkflowInstanceId() {
        return null;
    }

    @Override
    @Nullable
    public String getWorkflowInstanceName() {
        return null;
    }

    @Override
    public Long getWorkflowDefinitionCode() {
        return null;
    }

    @Override
    public Integer getWorkflowDefinitionVersion() {
        return null;
    }

    @Override
    public boolean isStandalone() {
        return true;
    }
}
