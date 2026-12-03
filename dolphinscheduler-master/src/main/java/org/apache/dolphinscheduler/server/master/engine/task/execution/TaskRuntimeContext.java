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

import java.util.Date;

import javax.annotation.Nullable;

/**
 * The minimal runtime context required to execute a task.
 *
 * <p>Historically a task could only run inside a {@code WorkflowInstance}, so the task execution
 * engine read every piece of runtime metadata (project, executor, tenant, global params, var pool,
 * priority, ...) directly from the workflow instance. This interface abstracts that source so a
 * task can also be executed standalone, without any workflow or workflow instance.
 *
 * <p>Two implementations exist:
 * <ul>
 *     <li>{@link WorkflowTaskRuntimeContext} - wraps an existing {@code WorkflowInstance}; its
 *     behaviour is identical to the pre-decoupling code path.</li>
 *     <li>{@link StandaloneTaskRuntimeContext} - built from a {@code TaskDefinition} plus the
 *     parameters supplied when running the task directly.</li>
 * </ul>
 */
public interface TaskRuntimeContext {

    /**
     * The project the task belongs to.
     */
    long getProjectCode();

    /**
     * The user who triggered this execution.
     */
    int getExecutorId();

    /**
     * The name of the user who triggered this execution.
     */
    @Nullable
    String getExecutorName();

    /**
     * The tenant used to run the task.
     */
    @Nullable
    String getTenantCode();

    /**
     * The worker group default supplied by the owning workflow instance. Standalone tasks
     * return {@code null} so the task definition's own worker group is used.
     */
    @Nullable
    String getWorkerGroup();

    /**
     * The environment code default supplied by the owning workflow instance. Standalone tasks
     * return {@code null} so the task definition's own environment code is used.
     */
    @Nullable
    Long getEnvironmentCode();

    /**
     * Serialized global parameters, already JSON encoded.
     */
    @Nullable
    String getGlobalParams();

    /**
     * Serialized var pool, already JSON encoded.
     */
    @Nullable
    String getVarPool();

    /**
     * The logical schedule time of this execution.
     */
    Date getScheduleTime();

    /**
     * The priority used to order task executions on the master.
     */
    int getPriority();

    /**
     * Whether this execution is a dry run.
     */
    boolean isDryRun();

    /**
     * The owning workflow instance id, or {@code null} when the task runs standalone.
     */
    @Nullable
    Integer getWorkflowInstanceId();

    /**
     * The owning workflow instance name, or {@code null} when the task runs standalone.
     */
    @Nullable
    String getWorkflowInstanceName();

    /**
     * The owning workflow definition code, or {@code null} when the task runs standalone.
     */
    @Nullable
    Long getWorkflowDefinitionCode();

    /**
     * The owning workflow definition version, or {@code null} when the task runs standalone.
     */
    @Nullable
    Integer getWorkflowDefinitionVersion();

    /**
     * Whether this context represents a standalone (workflow-less) task execution.
     */
    default boolean isStandalone() {
        return getWorkflowInstanceId() == null;
    }
}
