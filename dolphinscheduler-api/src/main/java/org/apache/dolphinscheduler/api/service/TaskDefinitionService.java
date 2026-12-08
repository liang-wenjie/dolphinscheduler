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

package org.apache.dolphinscheduler.api.service;

import org.apache.dolphinscheduler.api.dto.task.TaskCreateRequest;
import org.apache.dolphinscheduler.api.dto.task.TaskDefinitionReference;
import org.apache.dolphinscheduler.api.dto.task.TaskFilterRequest;
import org.apache.dolphinscheduler.api.dto.task.TaskPreTaskVO;
import org.apache.dolphinscheduler.api.dto.task.TaskUpdateRequest;
import org.apache.dolphinscheduler.api.utils.PageInfo;
import org.apache.dolphinscheduler.api.utils.Result;
import org.apache.dolphinscheduler.api.vo.TaskDefinitionVO;
import org.apache.dolphinscheduler.common.enums.ReleaseState;
import org.apache.dolphinscheduler.common.enums.TaskExecuteType;
import org.apache.dolphinscheduler.dao.entity.TaskDefinition;
import org.apache.dolphinscheduler.dao.entity.TaskDefinitionLog;
import org.apache.dolphinscheduler.dao.entity.TaskMainInfo;
import org.apache.dolphinscheduler.dao.entity.User;

import java.util.List;

public interface TaskDefinitionService {

    /**
     * create task definition
     *
     * @param loginUser login user
     * @param projectCode project code
     * @param taskDefinitionJson task definition json
     */
    Result createTaskDefinition(User loginUser,
                                long projectCode,
                                String taskDefinitionJson);

    /**
     * Create resource task definition
     *
     * @param loginUser login user
     * @param taskCreateRequest task definition json
     * @Return new TaskDefinition have created
     */
    TaskDefinition createTaskDefinitionV2(User loginUser,
                                          TaskCreateRequest taskCreateRequest);

    /**
     * create single task definition that binds the workflow
     *
     * @param loginUser             login user
     * @param projectCode           project code
     * @param processDefinitionCode process definition code
     * @param taskDefinitionJsonObj task definition json object
     * @param upstreamCodes         upstream task codes, sep comma
     * @return create result code
     */
    Result createTaskBindsWorkFlow(User loginUser,
                                   long projectCode,
                                   long processDefinitionCode,
                                   String taskDefinitionJsonObj,
                                   String upstreamCodes);

    /**
     * query task definition
     *
     * @param loginUser login user
     * @param projectCode project code
     * @param workflowDefinitionCode workflow definition code
     * @param taskName task name
     * @return matching task definition
     */
    TaskDefinition queryTaskDefinitionByName(User loginUser,
                                             long projectCode,
                                             long workflowDefinitionCode,
                                             String taskName);

    /**
     * Delete resource task definition by code
     *
     * Only task release state offline and no downstream tasks can be deleted, will also remove the exists
     * task relation [upstreamTaskCode, taskCode]
     *
     * @param loginUser login user
     * @param taskCode task code
     */
    void deleteTaskDefinitionByCode(User loginUser,
                                    long taskCode);

    /**
     * update task definition
     *
     * @param loginUser login user
     * @param projectCode project code
     * @param taskCode task code
     * @param taskDefinitionJsonObj task definition json object
     */
    Result updateTaskDefinition(User loginUser,
                                long projectCode,
                                long taskCode,
                                String taskDefinitionJsonObj);

    /**
     * Update resource task definition by code
     *
     * @param loginUser login user
     * @param taskCode task code
     * @param taskUpdateRequest task definition json object
     * @return new TaskDefinition have updated
     */
    TaskDefinition updateTaskDefinitionV2(User loginUser,
                                          long taskCode,
                                          TaskUpdateRequest taskUpdateRequest);

    /**
     * Get resource task definition by code
     *
     * @param loginUser login user
     * @param taskCode task code
     * @return TaskDefinition
     */
    TaskDefinition getTaskDefinition(User loginUser,
                                     long taskCode);

    /**
     * Get resource task definition according to query parameter
     *
     * @param loginUser         login user
     * @param taskFilterRequest taskFilterRequest
     * @return PageInfo<TaskDefinition> from condition
     */
    PageInfo<TaskDefinition> filterTaskDefinition(User loginUser,
                                                  TaskFilterRequest taskFilterRequest);

    /**
     * update task definition and upstream
     *
     * @param loginUser             login user
     * @param projectCode           project code
     * @param taskCode              task definition code
     * @param taskDefinitionJsonObj task definition json object
     * @param upstreamCodes         upstream task codes, sep comma
     * @return update result code
     */
    Result updateTaskWithUpstream(User loginUser,
                                  long projectCode,
                                  long taskCode,
                                  String taskDefinitionJsonObj,
                                  String upstreamCodes);

    /**
     * update task definition
     *
     * @param loginUser login user
     * @param projectCode project code
     * @param taskCode task code
     * @param version the version user want to switch
     */
    void switchVersion(User loginUser,
                       long projectCode,
                       long taskCode,
                       int version);

    /**
     * query the pagination versions info by one certain task definition code
     *
     * @param loginUser login user info to check auth
     * @param projectCode project code
     * @param taskCode task definition code
     * @param pageNo page number
     * @param pageSize page size
     * @return the pagination task definition versions info of the certain task definition
     */
    Result<PageInfo<TaskDefinitionLog>> queryTaskDefinitionVersions(User loginUser,
                                                                    long projectCode,
                                                                    long taskCode,
                                                                    int pageNo,
                                                                    int pageSize);

    /**
     * delete the certain task definition version by version and code
     *
     * @param loginUser login user info
     * @param projectCode project code
     * @param taskCode the task definition code
     * @param version the task definition version user want to delete
     */
    void deleteByCodeAndVersion(User loginUser,
                                long projectCode,
                                long taskCode,
                                int version);

    /**
     * query detail of task definition by code
     *
     * @param loginUser login user
     * @param projectCode project code
     * @param taskCode the task definition code
     * @return task definition detail
     */
    TaskDefinitionVO queryTaskDefinitionDetail(User loginUser,
                                               long projectCode,
                                               long taskCode);

    /**
     * query task definition list paging
     *
     * @param loginUser login user
     * @param projectCode project code
     * @param searchTaskName searchTaskName
     * @param taskType taskType
     * @param taskExecuteType taskExecuteType
     * @param pageNo page number
     * @param pageSize page size
     * @return task definition page
     */
    Result<PageInfo<TaskMainInfo>> queryTaskDefinitionListPaging(User loginUser,
                                                                 long projectCode,
                                                                 String searchTaskName,
                                                                 String taskType,
                                                                 TaskExecuteType taskExecuteType,
                                                                 Integer pageNo,
                                                                 Integer pageSize);

    /**
     * gen task code list
     *
     * @param genNum gen num
     * @return task code list
     */
    List<Long> genTaskCodeList(Integer genNum);

    /**
     * release task definition
     *
     * @param loginUser login user
     * @param projectCode project code
     * @param code task definition code
     * @param releaseState releaseState
     */
    void releaseTaskDefinition(User loginUser,
                               long projectCode,
                               long code,
                               ReleaseState releaseState);

    void deleteTaskByWorkflowDefinitionCode(long workflowDefinitionCode, int workflowDefinitionVersion);

    /**
     * query the workflows that reference the task definition.
     *
     * @param loginUser login user
     * @param projectCode project code
     * @param taskCode the task definition code
     * @return the references, including the task version pinned by each workflow
     */
    List<TaskDefinitionReference> queryTaskDefinitionReferences(User loginUser,
                                                                long projectCode,
                                                                long taskCode);

    /**
     * upgrade the references of a task definition to its latest version.
     *
     * @param loginUser login user
     * @param projectCode project code
     * @param taskCode the task definition code
     * @param workflowDefinitionCodes the workflows to upgrade, all references when empty
     * @return the number of upgraded workflows
     */
    int upgradeTaskDefinitionReferences(User loginUser,
                                        long projectCode,
                                        long taskCode,
                                        List<Long> workflowDefinitionCodes);

    /**
     * query the pre-tasks configured on a task definition.
     *
     * @param loginUser login user
     * @param projectCode project code
     * @param taskCode the task definition code
     * @return the pre-tasks, ordered by their execution order
     */
    List<TaskPreTaskVO> queryTaskPreTasks(User loginUser, long projectCode, long taskCode);

    /**
     * replace the pre-tasks configured on a task definition.
     *
     * <p>Pre-tasks belong to the task itself: they run, in the given order, before the task is
     * executed, no matter whether the task is run standalone or as a node of a workflow.
     *
     * @param loginUser login user
     * @param projectCode project code
     * @param taskCode the task definition code
     * @param preTaskCodes the pre-task definition codes, an empty list clears the configuration
     */
    void updateTaskPreTasks(User loginUser, long projectCode, long taskCode, List<Long> preTaskCodes);

    /**
     * The tasks which use the given task as one of their pre-tasks.
     *
     * @param loginUser login user
     * @param projectCode project code
     * @param taskCode the task definition code
     * @return the tasks depending on this task as a pre-task
     */
    List<TaskPreTaskVO> queryPreTaskReferences(User loginUser, long projectCode, long taskCode);
}
