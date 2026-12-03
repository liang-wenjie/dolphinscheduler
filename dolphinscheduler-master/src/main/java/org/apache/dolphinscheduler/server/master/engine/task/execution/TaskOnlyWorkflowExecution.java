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

import org.apache.dolphinscheduler.common.enums.WorkflowExecutionStatus;
import org.apache.dolphinscheduler.dao.entity.Command;
import org.apache.dolphinscheduler.dao.entity.WorkflowDefinition;
import org.apache.dolphinscheduler.dao.entity.WorkflowInstance;
import org.apache.dolphinscheduler.server.master.engine.WorkflowEventBus;
import org.apache.dolphinscheduler.server.master.engine.graph.IWorkflowExecutionGraph;
import org.apache.dolphinscheduler.server.master.engine.graph.IWorkflowGraph;
import org.apache.dolphinscheduler.server.master.engine.workflow.execution.IWorkflowExecution;
import org.apache.dolphinscheduler.server.master.engine.workflow.listener.IWorkflowLifecycleListener;
import org.apache.dolphinscheduler.server.master.engine.workflow.policy.IWorkflowFailureStrategy;
import org.apache.dolphinscheduler.server.master.runner.IWorkflowExecuteContext;

import java.util.Collections;
import java.util.List;

/**
 * A minimal {@link IWorkflowExecution} adapter used to drive a standalone task execution through
 * the existing master event loop.
 *
 * <p>The master event bus is registered per {@code IWorkflowExecution} and reads the workflow
 * instance id from {@link IWorkflowExecuteContext}. To reuse that loop without changing it, this
 * adapter exposes an in-memory, non-persisted {@link WorkflowInstance} whose id is a negative
 * number derived from the task instance id, so it can never collide with a real workflow instance.
 * The instance is never written to the database.
 */
public class TaskOnlyWorkflowExecution implements IWorkflowExecution {

    private final WorkflowEventBus workflowEventBus;

    private final TaskOnlyExecution taskExecution;

    private final TaskOnlyExecuteContext executeContext;

    public TaskOnlyWorkflowExecution(WorkflowEventBus workflowEventBus, TaskOnlyExecution taskExecution) {
        this.workflowEventBus = workflowEventBus;
        this.taskExecution = taskExecution;
        this.executeContext = new TaskOnlyExecuteContext(workflowEventBus, taskExecution);
    }

    @Override
    public int getId() {
        return executeContext.getWorkflowInstance().getId();
    }

    @Override
    public String getName() {
        return executeContext.getWorkflowInstance().getName();
    }

    @Override
    public void pause() {
        taskExecution.pause();
    }

    @Override
    public boolean isWorkflowReadyPause() {
        return false;
    }

    @Override
    public void stop() {
        taskExecution.kill();
    }

    @Override
    public boolean isWorkflowReadyStop() {
        return false;
    }

    @Override
    public void killActiveTasks() {
        taskExecution.kill();
    }

    @Override
    public IWorkflowExecuteContext getWorkflowExecuteContext() {
        return executeContext;
    }

    @Override
    public WorkflowInstance getWorkflowInstance() {
        return executeContext.getWorkflowInstance();
    }

    @Override
    public WorkflowExecutionStatus getState() {
        return WorkflowExecutionStatus.RUNNING_EXECUTION;
    }

    @Override
    public WorkflowEventBus getWorkflowEventBus() {
        return workflowEventBus;
    }

    @Override
    public IWorkflowExecutionGraph getWorkflowExecutionGraph() {
        return null;
    }

    @Override
    public List<IWorkflowLifecycleListener> getWorkflowLifecycleListeners() {
        return Collections.emptyList();
    }

    @Override
    public void registerWorkflowInstanceLifecycleListener(IWorkflowLifecycleListener listener) {
        // no-op: a standalone task has no workflow lifecycle listeners
    }

    @Override
    public IWorkflowFailureStrategy getWorkflowFailureStrategy() {
        return null;
    }

    /**
     * A lightweight execute context holding the in-memory pseudo workflow instance.
     */
    private static class TaskOnlyExecuteContext implements IWorkflowExecuteContext {

        private final WorkflowEventBus workflowEventBus;

        private final WorkflowInstance workflowInstance;

        TaskOnlyExecuteContext(WorkflowEventBus workflowEventBus, TaskOnlyExecution taskExecution) {
            this.workflowEventBus = workflowEventBus;
            this.workflowInstance = new WorkflowInstance();
            // Use a negative id so the standalone execution can never clash with a real workflow
            // instance registered in the event bus map. This instance is never persisted.
            this.workflowInstance.setId(-Math.abs(taskExecution.getTaskInstance().getId()));
            this.workflowInstance.setName(taskExecution.getName());
            this.workflowInstance.setState(WorkflowExecutionStatus.RUNNING_EXECUTION);
        }

        @Override
        public Command getCommand() {
            return null;
        }

        @Override
        public WorkflowDefinition getWorkflowDefinition() {
            return null;
        }

        @Override
        public WorkflowInstance getWorkflowInstance() {
            return workflowInstance;
        }

        @Override
        public IWorkflowGraph getWorkflowGraph() {
            return null;
        }

        @Override
        public IWorkflowExecutionGraph getWorkflowExecutionGraph() {
            return null;
        }

        @Override
        public WorkflowEventBus getWorkflowEventBus() {
            return workflowEventBus;
        }

        @Override
        public List<IWorkflowLifecycleListener> getWorkflowInstanceLifecycleListeners() {
            return Collections.emptyList();
        }
    }
}
