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
import org.apache.dolphinscheduler.dao.entity.TaskInstance;
import org.apache.dolphinscheduler.dao.entity.WorkflowInstance;
import org.apache.dolphinscheduler.plugin.task.api.TaskExecutionContext;
import org.apache.dolphinscheduler.server.master.engine.WorkflowEventBus;
import org.apache.dolphinscheduler.server.master.engine.graph.IWorkflowExecutionGraph;
import org.apache.dolphinscheduler.server.master.engine.workflow.execution.WorkflowExecution;

import javax.annotation.Nullable;

/**
 * The interface represent a running TaskInstance which belongs to a {@link WorkflowExecution}.
 */
public interface ITaskExecution
        extends
            Comparable<ITaskExecution> {

    /**
     * Get the task instance id.
     * <p> Need to know the id might change since the task instance might be regenerated.
     */
    default int getId() {
        return getTaskInstance().getId();
    }

    default String getName() {
        return getTaskDefinition().getName();
    }

    /**
     * Whether the task instance is initialized.
     * <p> If the ITaskExecution is never triggered, it is not initialized.
     * <p> If the ITaskExecution is created by failover, recovered then it is initialized.
     */
    boolean isTaskInstanceInitialized();

    /**
     * Initialize the task instance with {@link FirstRunTaskInstanceFactory}
     */
    void initializeFirstRunTaskInstance();

    /**
     * Initialize {@link TaskExecutionContext}.
     * <p> The TaskExecutionContext should be initialized before dispatch stage.
     */
    void initializeTaskExecutionContext();

    /**
     * Whether the task instance is running.
     */
    boolean isTaskInstanceCanRetry();

    boolean isFailure();

    /**
     * Retry the TaskExecution.
     * <p> Will create retry task instance and start it.
     */
    void retry();

    /**
     * Failover the TaskExecution.
     * <p> The failover logic is judged by the task instance state.
     */
    void failover();

    /**
     * Pause the TaskExecution.
     */
    void pause();

    /**
     * Kill the TaskExecution.
     */
    void kill();

    WorkflowEventBus getWorkflowEventBus();

    IWorkflowExecutionGraph getWorkflowExecutionGraph();

    /**
     * The owning workflow instance, or {@code null} when this is a standalone task execution.
     */
    @Nullable
    WorkflowInstance getWorkflowInstance();

    /**
     * Whether this task execution runs without any workflow.
     */
    default boolean isStandalone() {
        return getWorkflowInstance() == null;
    }

    TaskInstance getTaskInstance();

    TaskDefinition getTaskDefinition();

    TaskExecutionContext getTaskExecutionContext();

    /**
     * The execution priority used to order task executions on the master.
     */
    default int getPriority() {
        return 0;
    }

    /**
     * Whether the pre tasks configured on this task have been executed successfully.
     *
     * <p>Pre tasks belong to the task definition itself, not to the workflow DAG: they run in
     * order before the task and the task is not dispatched to a worker until all of them succeed.
     * Implementations which never run pre tasks return {@code true}.
     */
    default boolean isPreTasksPrepared() {
        return true;
    }

    /**
     * Mark the pre tasks of this task as prepared, so the dispatch can go through.
     */
    default void markPreTasksPrepared() {
        // no-op by default: pre tasks are already considered prepared
    }
}
