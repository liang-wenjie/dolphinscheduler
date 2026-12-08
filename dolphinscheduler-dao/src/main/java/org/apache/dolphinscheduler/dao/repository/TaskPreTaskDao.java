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

package org.apache.dolphinscheduler.dao.repository;

import org.apache.dolphinscheduler.dao.entity.TaskPreTask;

import java.util.Collection;
import java.util.List;

public interface TaskPreTaskDao extends IDao<TaskPreTask> {

    /**
     * The pre-tasks of the given task, ordered by {@code sortOrder}.
     */
    List<TaskPreTask> queryByTaskCode(long taskCode);

    /**
     * The pre-tasks of the given tasks, used to fill the task center list in one query.
     */
    List<TaskPreTask> queryByTaskCodes(Collection<Long> taskCodes);

    /**
     * Replace the pre-tasks of the given task with the given list.
     */
    void updateByTaskCode(long taskCode, List<TaskPreTask> preTasks);

    /**
     * The tasks which use the given task as one of their pre-tasks.
     */
    List<TaskPreTask> queryByPreTaskCode(long preTaskCode);

    /**
     * Drop every configuration which points to the given task, used when a task is deleted.
     */
    void deleteByPreTaskCode(long preTaskCode);
}