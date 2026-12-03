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

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import lombok.extern.slf4j.Slf4j;

import org.springframework.stereotype.Component;

/**
 * Keeps track of the standalone task executions currently driven by this master.
 *
 * <p>Unlike workflow executions, a standalone task is not persisted as a workflow instance, so
 * the master needs its own registry to look a running task up (for kill/pause or for cleanup when
 * the task reaches a terminal state).
 */
@Slf4j
@Component
public class TaskOnlyExecutionRegistry {

    private final Map<Integer, TaskOnlyExecution> runningTaskExecutions = new ConcurrentHashMap<>();

    public void put(int taskInstanceId, TaskOnlyExecution taskExecution) {
        runningTaskExecutions.put(taskInstanceId, taskExecution);
    }

    public TaskOnlyExecution get(int taskInstanceId) {
        return runningTaskExecutions.get(taskInstanceId);
    }

    public void remove(int taskInstanceId) {
        runningTaskExecutions.remove(taskInstanceId);
    }

    public int size() {
        return runningTaskExecutions.size();
    }
}
