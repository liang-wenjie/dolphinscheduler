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

package org.apache.dolphinscheduler.server.master.engine.task.pretask;

import org.apache.dolphinscheduler.common.enums.Flag;
import org.apache.dolphinscheduler.dao.entity.Project;
import org.apache.dolphinscheduler.dao.entity.TaskDefinition;
import org.apache.dolphinscheduler.dao.entity.TaskInstance;
import org.apache.dolphinscheduler.dao.entity.User;
import org.apache.dolphinscheduler.dao.repository.ProjectDao;
import org.apache.dolphinscheduler.dao.repository.TaskDefinitionDao;
import org.apache.dolphinscheduler.dao.repository.TaskPreTaskDao;
import org.apache.dolphinscheduler.dao.repository.UserDao;
import org.apache.dolphinscheduler.plugin.task.api.enums.TaskExecutionStatus;
import org.apache.dolphinscheduler.server.master.engine.WorkflowEventBus;
import org.apache.dolphinscheduler.server.master.engine.WorkflowEventBusCoordinator;
import org.apache.dolphinscheduler.server.master.engine.task.execution.ITaskExecution;
import org.apache.dolphinscheduler.server.master.engine.task.execution.StandaloneTaskRuntimeContext;
import org.apache.dolphinscheduler.server.master.engine.task.execution.TaskOnlyExecution;
import org.apache.dolphinscheduler.server.master.engine.task.execution.TaskOnlyExecutionRegistry;
import org.apache.dolphinscheduler.server.master.engine.task.execution.TaskOnlyWorkflowExecution;
import org.apache.dolphinscheduler.server.master.engine.task.lifecycle.event.TaskDispatchLifecycleEvent;
import org.apache.dolphinscheduler.server.master.engine.task.lifecycle.event.TaskFailedLifecycleEvent;
import org.apache.dolphinscheduler.server.master.engine.task.lifecycle.event.TaskStartLifecycleEvent;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.stream.Collectors;

import lombok.extern.slf4j.Slf4j;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.stereotype.Component;

/**
 * Runs the pre tasks of a task before the task itself is dispatched.
 *
 * <p>A pre task is configured on the task definition (not on the workflow), so it has to be
 * honoured both when the task runs inside a workflow and when it is run standalone. The runner is
 * therefore invoked from the single place where a task leaves the master for a worker, and it
 * holds the task in {@code SUBMITTED_SUCCESS} until the chain is over.
 *
 * <p>Pre tasks are executed one by one, in the configured order, through the very same standalone
 * execution path as a single task run. A failing pre task fails the owning task; a successful
 * chain resumes the dispatch of the owning task.
 */
@Slf4j
@Component
public class TaskPreTaskChainRunner {

    @Autowired
    private ApplicationContext applicationContext;

    @Autowired
    private TaskPreTaskDao taskPreTaskDao;

    @Autowired
    private TaskDefinitionDao taskDefinitionDao;

    @Autowired
    private ProjectDao projectDao;

    @Autowired
    private UserDao userDao;

    @Autowired
    private TaskOnlyExecutionRegistry taskOnlyExecutionRegistry;

    @Autowired
    private WorkflowEventBusCoordinator workflowEventBusCoordinator;

    /**
     * Start the pre task chain of the given task when it has one.
     *
     * @return {@code true} when a chain has been started, so the caller must not dispatch the task
     *         yet; {@code false} when the task has nothing to wait for and can be dispatched now.
     */
    public boolean tryStart(final ITaskExecution taskExecution) {
        final List<TaskDefinition> preTaskDefinitions = resolvePreTaskDefinitions(taskExecution.getTaskDefinition());
        if (preTaskDefinitions.isEmpty()) {
            taskExecution.markPreTasksPrepared();
            return false;
        }
        log.info("Task[name={}] has {} pre task(s), they will run before the task: {}",
                taskExecution.getName(),
                preTaskDefinitions.size(),
                preTaskDefinitions.stream().map(TaskDefinition::getName).collect(Collectors.toList()));
        new Chain(taskExecution, preTaskDefinitions).runNext();
        return true;
    }

    /**
     * Resolve the pre tasks of the task, in the configured order.
     *
     * <p>Pre tasks are not version pinned: the latest version of every configured pre task is used,
     * matching how a standalone run of that task would behave.
     */
    private List<TaskDefinition> resolvePreTaskDefinitions(final TaskDefinition taskDefinition) {
        final List<TaskDefinition> result = new ArrayList<>();
        if (taskDefinition == null) {
            return result;
        }
        taskPreTaskDao.queryByTaskCode(taskDefinition.getCode()).forEach(preTask -> {
            if (preTask.getPreTaskCode() == taskDefinition.getCode()) {
                log.warn("Task[name={}] is configured as its own pre task, ignore it", taskDefinition.getName());
                return;
            }
            final TaskDefinition preTaskDefinition = taskDefinitionDao.queryByCode(preTask.getPreTaskCode());
            if (preTaskDefinition == null) {
                log.warn("Cannot find the pre task definition: {}, ignore it", preTask.getPreTaskCode());
                return;
            }
            result.add(preTaskDefinition);
        });
        return result;
    }

    /**
     * One chain of pre tasks, executed serially for a single owning task.
     */
    private class Chain {

        private final ITaskExecution taskExecution;

        private final List<TaskDefinition> preTaskDefinitions;

        private int index = 0;

        private Chain(final ITaskExecution taskExecution, final List<TaskDefinition> preTaskDefinitions) {
            this.taskExecution = taskExecution;
            this.preTaskDefinitions = preTaskDefinitions;
        }

        private void runNext() {
            if (index >= preTaskDefinitions.size()) {
                onPreTasksFinished();
                return;
            }
            final TaskDefinition preTaskDefinition = preTaskDefinitions.get(index);
            try {
                startPreTask(preTaskDefinition);
            } catch (Exception ex) {
                log.error("Failed to start pre task[name={}] of task[name={}]",
                        preTaskDefinition.getName(), taskExecution.getName(), ex);
                failTask(preTaskDefinition.getName() + ": " + ex.getMessage());
            }
        }

        private void startPreTask(final TaskDefinition preTaskDefinition) {
            final Project project = projectDao.queryByCode(preTaskDefinition.getProjectCode());
            if (project == null) {
                throw new IllegalStateException("Cannot find the project: " + preTaskDefinition.getProjectCode());
            }

            final TaskOnlyExecution preTaskExecution = new TaskOnlyExecution(
                    applicationContext,
                    new WorkflowEventBus(),
                    project,
                    preTaskDefinition,
                    buildRuntimeContext(preTaskDefinition));
            preTaskExecution.initializeFirstRunTaskInstance();

            final TaskOnlyWorkflowExecution adapter =
                    new TaskOnlyWorkflowExecution(preTaskExecution.getWorkflowEventBus(), preTaskExecution);
            preTaskExecution.bindWorkflowExecutionAdapter(adapter);
            taskOnlyExecutionRegistry.put(preTaskExecution.getId(), preTaskExecution);
            preTaskExecution.setCompletionListener(status -> onPreTaskFinished(preTaskDefinition, status));

            workflowEventBusCoordinator.registerWorkflowEventBus(adapter);
            log.info("Start pre task[name={}] ({} of {}) for task[name={}], taskInstanceId:{}",
                    preTaskDefinition.getName(),
                    index + 1,
                    preTaskDefinitions.size(),
                    taskExecution.getName(),
                    preTaskExecution.getId());
            preTaskExecution.getWorkflowEventBus().publish(TaskStartLifecycleEvent.of(preTaskExecution));
        }

        private StandaloneTaskRuntimeContext buildRuntimeContext(final TaskDefinition preTaskDefinition) {
            final TaskInstance mainTaskInstance = taskExecution.getTaskInstance();
            final int executorId = mainTaskInstance == null ? 0 : mainTaskInstance.getExecutorId();
            // The tenant comes from the user who triggered the run, exactly like a standalone run
            // does; a pre task always executes with the same tenant as the task it belongs to.
            final String tenantCode = resolveTenantCode(executorId);
            return StandaloneTaskRuntimeContext.builder()
                    .taskDefinition(preTaskDefinition)
                    .projectCode(preTaskDefinition.getProjectCode())
                    .executorId(executorId)
                    .executorName(mainTaskInstance == null ? null : mainTaskInstance.getExecutorName())
                    .tenantCode(tenantCode)
                    // The worker group and the environment come from the pre task definition itself,
                    // a pre task is not forced to run where the owning task runs.
                    .workerGroup(null)
                    .environmentCode(null)
                    .globalParams(null)
                    .varPool(null)
                    .scheduleTime(new Date())
                    .priority(taskExecution.getPriority())
                    // A dry run of the task must not execute its pre tasks for real either.
                    .dryRun(mainTaskInstance != null && mainTaskInstance.getDryRun() == Flag.YES.getCode())
                    .build();
        }

        private String resolveTenantCode(final int executorId) {
            if (executorId <= 0) {
                return null;
            }
            final User executor = userDao.queryDetailsById(executorId);
            return executor == null ? null : executor.getTenantCode();
        }

        private void onPreTaskFinished(final TaskDefinition preTaskDefinition, final TaskExecutionStatus status) {
            log.info("Pre task[name={}] of task[name={}] finished with state: {}",
                    preTaskDefinition.getName(), taskExecution.getName(), status);
            if (status != TaskExecutionStatus.SUCCESS) {
                failTask(preTaskDefinition.getName());
                return;
            }
            index++;
            runNext();
        }

        private void onPreTasksFinished() {
            taskExecution.markPreTasksPrepared();
            if (taskExecution.getTaskInstance() == null
                    || taskExecution.getTaskInstance().getState() != TaskExecutionStatus.SUBMITTED_SUCCESS) {
                log.warn("The pre tasks of task[name={}] are done, but the task is in state: {}, skip dispatch",
                        taskExecution.getName(),
                        taskExecution.getTaskInstance() == null ? null : taskExecution.getTaskInstance().getState());
                return;
            }
            log.info("All pre tasks of task[name={}] succeeded, dispatch the task", taskExecution.getName());
            taskExecution.getWorkflowEventBus().publish(TaskDispatchLifecycleEvent.of(taskExecution));
        }

        private void failTask(final String failedPreTaskName) {
            taskExecution.markPreTasksPrepared();
            if (taskExecution.getTaskInstance() == null
                    || taskExecution.getTaskInstance().getState() != TaskExecutionStatus.SUBMITTED_SUCCESS) {
                log.warn("The pre task[name={}] of task[name={}] failed, but the task is in state: {}, ignore",
                        failedPreTaskName,
                        taskExecution.getName(),
                        taskExecution.getTaskInstance() == null ? null : taskExecution.getTaskInstance().getState());
                return;
            }
            log.warn("Pre task[name={}] of task[name={}] failed, the task will not run",
                    failedPreTaskName, taskExecution.getName());
            taskExecution.getWorkflowEventBus().publish(
                    TaskFailedLifecycleEvent.builder()
                            .taskExecution(taskExecution)
                            .endTime(new Date())
                            .build());
        }
    }
}