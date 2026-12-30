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

import static com.google.common.base.Preconditions.checkState;

import org.apache.dolphinscheduler.dao.entity.Project;
import org.apache.dolphinscheduler.dao.entity.TaskDefinition;
import org.apache.dolphinscheduler.dao.entity.TaskInstance;
import org.apache.dolphinscheduler.dao.entity.WorkflowInstance;
import org.apache.dolphinscheduler.common.enums.Priority;
import org.apache.dolphinscheduler.plugin.task.api.TaskExecutionContext;
import org.apache.dolphinscheduler.plugin.task.api.enums.TaskExecutionStatus;
import org.apache.dolphinscheduler.server.master.engine.WorkflowEventBus;
import org.apache.dolphinscheduler.server.master.engine.graph.IWorkflowExecutionGraph;
import org.apache.dolphinscheduler.server.master.engine.task.lifecycle.event.TaskKillLifecycleEvent;
import org.apache.dolphinscheduler.server.master.engine.task.lifecycle.event.TaskPauseLifecycleEvent;
import org.apache.dolphinscheduler.server.master.engine.task.lifecycle.event.TaskStartLifecycleEvent;
import org.apache.dolphinscheduler.server.master.runner.TaskExecutionContextFactory;

import java.util.function.Consumer;

import javax.annotation.Nullable;

import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

import org.springframework.context.ApplicationContext;

/**
 * A task execution that runs a {@link TaskDefinition} on its own, without any workflow.
 *
 * <p>This is the counterpart of {@link TaskExecution} for the decoupled mode: it reuses the same
 * task state machine, dispatcher and worker execution path, but it holds no
 * {@link WorkflowInstance} and no {@link IWorkflowExecutionGraph}. Lifecycle events are published
 * on a dedicated {@link WorkflowEventBus} owned by this execution so they never reach the
 * workflow orchestration handlers.
 */
@Slf4j
public class TaskOnlyExecution implements ITaskExecution {

    private final ApplicationContext applicationContext;

    /**
     * Dedicated event bus for the standalone execution. Events published here are handled by the
     * task lifecycle handlers only; no workflow state transition is triggered.
     */
    private final WorkflowEventBus workflowEventBus;

    @Getter
    private final Project project;

    @Getter
    private final TaskDefinition taskDefinition;

    /**
     * The runtime context built from the task definition and the run-time parameters.
     */
    @Getter
    private final StandaloneTaskRuntimeContext runtimeContext;

    @Getter
    private @Nullable TaskInstance taskInstance;

    @Getter
    private TaskExecutionContext taskExecutionContext;

    /**
     * Set when all pre tasks of this task have finished, see {@link #isPreTasksPrepared()}.
     */
    private volatile boolean preTasksPrepared = false;

    /**
     * Invoked once when this standalone execution reaches a terminal state. Used by the pre task
     * chain to be notified about the result of a pre task, so it can start the next one or let the
     * owning task fail.
     */
    private volatile Consumer<TaskExecutionStatus> completionListener;

    public void setCompletionListener(Consumer<TaskExecutionStatus> completionListener) {
        this.completionListener = completionListener;
    }

    public void notifyCompletion(TaskExecutionStatus status) {
        final Consumer<TaskExecutionStatus> listener = this.completionListener;
        if (listener == null) {
            return;
        }
        this.completionListener = null;
        listener.accept(status);
    }

    /**
     * The workflow-execution adapter registered in the master event loop. Kept so the terminal
     * state actions can deregister this standalone execution once the task finishes.
     */
    @Getter
    private TaskOnlyWorkflowExecution workflowExecutionAdapter;

    public void bindWorkflowExecutionAdapter(TaskOnlyWorkflowExecution workflowExecutionAdapter) {
        this.workflowExecutionAdapter = workflowExecutionAdapter;
    }

    public TaskOnlyExecution(ApplicationContext applicationContext,
                             WorkflowEventBus workflowEventBus,
                             Project project,
                             TaskDefinition taskDefinition,
                             StandaloneTaskRuntimeContext runtimeContext) {
        this.applicationContext = applicationContext;
        this.workflowEventBus = workflowEventBus;
        this.project = project;
        this.taskDefinition = taskDefinition;
        this.runtimeContext = runtimeContext;
    }

    @Override
    public boolean isTaskInstanceInitialized() {
        return taskInstance != null;
    }

    @Override
    public void initializeFirstRunTaskInstance() {
        checkState(!isTaskInstanceInitialized(),
                "The task instance is already initialized, can't initialize first run task.");
        this.taskInstance = applicationContext.getBean(TaskInstanceFactories.class)
                .firstRunTaskInstanceFactory()
                .builder()
                .withTaskDefinition(taskDefinition)
                .withRuntimeContext(runtimeContext)
                .build();
    }

    @Override
    public void initializeTaskExecutionContext() {
        checkState(isTaskInstanceInitialized(),
                "The task instance is not initialized, can't initialize TaskExecutionContext.");
        this.taskExecutionContext = createTaskExecutionContext();
    }

    @Override
    public boolean isTaskInstanceCanRetry() {
        return taskInstance.getRetryTimes() < taskInstance.getMaxRetryTimes();
    }

    @Override
    public boolean isFailure() {
        return isTaskInstanceInitialized() && !isTaskInstanceCanRetry() && taskInstance.getState().isFailure();
    }

    @Override
    public void retry() {
        checkState(isTaskInstanceInitialized(), "The task instance is not initialized, can't initialize retry task.");
        this.taskInstance = applicationContext.getBean(TaskInstanceFactories.class)
                .retryTaskInstanceFactory()
                .builder()
                .withTaskInstance(taskInstance)
                .build();
        getWorkflowEventBus().publish(TaskStartLifecycleEvent.of(this));
    }

    @Override
    public void failover() {
        // A standalone task has no workflow to fail over: the master simply recreates the task
        // instance and lets the state machine continue.
        checkState(isTaskInstanceInitialized(), "The task instance is not initialized, can't failover.");
        this.taskInstance = applicationContext.getBean(TaskInstanceFactories.class)
                .failoverTaskInstanceFactory()
                .builder()
                .withTaskInstance(taskInstance)
                .build();
        getWorkflowEventBus().publish(TaskStartLifecycleEvent.of(this));
    }

    @Override
    public void pause() {
        getWorkflowEventBus().publish(TaskPauseLifecycleEvent.of(this));
    }

    @Override
    public void kill() {
        getWorkflowEventBus().publish(TaskKillLifecycleEvent.of(this));
    }

    @Override
    public WorkflowEventBus getWorkflowEventBus() {
        return workflowEventBus;
    }

    /**
     * A standalone task has no execution graph.
     */
    @Override
    @Nullable
    public IWorkflowExecutionGraph getWorkflowExecutionGraph() {
        return null;
    }

    /**
     * A standalone task is never attached to a workflow instance.
     */
    @Override
    @Nullable
    public WorkflowInstance getWorkflowInstance() {
        return null;
    }

    @Override
    public boolean isPreTasksPrepared() {
        return preTasksPrepared;
    }

    @Override
    public void markPreTasksPrepared() {
        this.preTasksPrepared = true;
    }

    @Override
    public int compareTo(ITaskExecution other) {
        if (other == null) {
            return 1;
        }
        int priorityCompareResult = getPriority() - other.getPriority();
        if (priorityCompareResult != 0) {
            return priorityCompareResult;
        }

        int taskInstancePriorityCompareResult = taskInstancePriorityCode(taskInstance)
                - taskInstancePriorityCode(other.getTaskInstance());
        if (taskInstancePriorityCompareResult != 0) {
            return taskInstancePriorityCompareResult;
        }

        int taskGroupPriorityCompareResult =
                taskDefinition.getTaskGroupPriority() - other.getTaskDefinition().getTaskGroupPriority();
        if (taskGroupPriorityCompareResult != 0) {
            return -taskGroupPriorityCompareResult;
        }
        return taskInstance.getFirstSubmitTime().compareTo(other.getTaskInstance().getFirstSubmitTime());
    }

    private static int taskInstancePriorityCode(TaskInstance instance) {
        return instance.getTaskInstancePriority() == null
                ? Priority.MEDIUM.getCode()
                : instance.getTaskInstancePriority().getCode();
    }

    @Override
    public int getPriority() {
        return taskDefinition.getTaskPriority() == null ? 0 : taskDefinition.getTaskPriority().getCode();
    }

    private TaskExecutionContext createTaskExecutionContext() {
        final TaskExecutionContextCreateRequest request = TaskExecutionContextCreateRequest.builder()
                .project(project)
                .taskDefinition(taskDefinition)
                .taskInstance(taskInstance)
                .runtimeContext(runtimeContext)
                .build();
        return applicationContext.getBean(TaskExecutionContextFactory.class).createTaskExecutionContext(request);
    }

    @Override
    public String toString() {
        if (taskInstance != null) {
            return "TaskOnlyExecution{" + "name=" + getName() + ", state=" + taskInstance.getState() + '}';
        }
        return "TaskOnlyExecution{" + "name=" + getName() + '}';
    }
}
