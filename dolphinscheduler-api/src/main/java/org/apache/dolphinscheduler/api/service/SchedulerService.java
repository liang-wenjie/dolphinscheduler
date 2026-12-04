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

import org.apache.dolphinscheduler.api.utils.Result;
import org.apache.dolphinscheduler.api.vo.ScheduleVO;
import org.apache.dolphinscheduler.common.enums.FailureStrategy;
import org.apache.dolphinscheduler.common.enums.Priority;
import org.apache.dolphinscheduler.common.enums.WarningType;
import org.apache.dolphinscheduler.dao.entity.Schedule;
import org.apache.dolphinscheduler.dao.entity.User;

import java.util.List;

public interface SchedulerService {

    /**
     * save schedule
     *
     * @param loginUser login user
     * @param projectCode project code
     * @param workflowDefinitionCode workflow definition code
     * @param schedule scheduler
     * @param warningType warning type
     * @param warningGroupId warning group id
     * @param failureStrategy failure strategy
     * @param workflowInstancePriority workflow instance priority
     * @param workerGroup worker group
     * @param tenantCode tenant code
     * @param environmentCode environment code
     */
    Schedule insertSchedule(User loginUser,
                            long projectCode,
                            long workflowDefinitionCode,
                            String schedule,
                            WarningType warningType,
                            int warningGroupId,
                            FailureStrategy failureStrategy,
                            Priority workflowInstancePriority,
                            String workerGroup,
                            String tenantCode,
                            Long environmentCode);

    /**
     * Create a cron schedule for a standalone task definition (no workflow involved).
     *
     * @param loginUser             login user
     * @param projectCode           project code
     * @param taskDefinitionCode    task definition code to schedule
     * @param taskDefinitionVersion task definition version to run
     * @param schedule              schedule JSON expression
     * @param warningType           warning type
     * @param warningGroupId        warning group id
     * @param failureStrategy       failure strategy
     * @param workflowInstancePriority execution priority
     * @param workerGroup           worker group
     * @param tenantCode            tenant code
     * @param environmentCode       environment code
     * @param scheduleName          optional display name of the schedule
     * @return the created schedule
     */
    Schedule insertTaskSchedule(User loginUser,
                                long projectCode,
                                long taskDefinitionCode,
                                int taskDefinitionVersion,
                                String schedule,
                                WarningType warningType,
                                int warningGroupId,
                                FailureStrategy failureStrategy,
                                Priority workflowInstancePriority,
                                String workerGroup,
                                String tenantCode,
                                Long environmentCode,
                                String scheduleName);

    /**
     * Update the cron schedule bound to a standalone task definition.
     *
     * @param loginUser             login user
     * @param projectCode           project code
     * @param id                    schedule id
     * @param scheduleExpression    schedule JSON expression
     * @param warningType           warning type
     * @param warningGroupId        warning group id
     * @param failureStrategy       failure strategy
     * @param workflowInstancePriority execution priority
     * @param workerGroup           worker group
     * @param tenantCode            tenant code
     * @param environmentCode       environment code
     * @param taskDefinitionCode    the task definition to re-bind the schedule to, null keeps the current one
     * @param taskDefinitionVersion version of the re-bound task definition, uses its latest version when empty
     * @param scheduleName          optional display name of the schedule
     * @return the updated schedule
     */
    Schedule updateTaskSchedule(User loginUser,
                                long projectCode,
                                Integer id,
                                String scheduleExpression,
                                WarningType warningType,
                                int warningGroupId,
                                FailureStrategy failureStrategy,
                                Priority workflowInstancePriority,
                                String workerGroup,
                                String tenantCode,
                                Long environmentCode,
                                Long taskDefinitionCode,
                                Integer taskDefinitionVersion,
                                String scheduleName);

    /**
     * Online a schedule that triggers a standalone task definition.
     *
     * <p>No workflow is involved, so the workflow release state is not checked.
     */
    void onlineTaskSchedule(User loginUser, Long projectCode, Integer schedulerId);

    /**
     * Offline a schedule that triggers a standalone task definition.
     */
    void offlineTaskSchedule(User loginUser, Long projectCode, Integer schedulerId);

    /**
     * Delete a schedule that triggers a standalone task definition. The schedule must be offline.
     */
    void deleteTaskSchedule(User loginUser, Long projectCode, Integer schedulerId);

    /**
     * updateWorkflowInstance schedule
     *
     * @param loginUser login user
     * @param projectCode project code
     * @param id scheduler id
     * @param scheduleExpression scheduler
     * @param warningType warning type
     * @param warningGroupId warning group id
     * @param failureStrategy failure strategy
     * @param workerGroup worker group
     * @param tenantCode tenant code
     * @param environmentCode environment code
     * @param workflowInstancePriority workflow instance priority
     */
    Schedule updateSchedule(User loginUser,
                            long projectCode,
                            Integer id,
                            String scheduleExpression,
                            WarningType warningType,
                            int warningGroupId,
                            FailureStrategy failureStrategy,
                            Priority workflowInstancePriority,
                            String workerGroup,
                            String tenantCode,
                            Long environmentCode);

    /**
     * query schedule
     *
     * @param loginUser login user
     * @param projectCode project code
     * @param workflowDefinitionCode workflow definition code
     * @param pageNo page number
     * @param pageSize page size
     * @param searchVal search value
     * @return schedule list page
     */
    Result querySchedule(User loginUser, long projectCode, long workflowDefinitionCode, String searchVal,
                         Integer pageNo, Integer pageSize);

    List<Schedule> queryScheduleByWorkflowDefinitionCodes(List<Long> workflowDefinitionCodes);

    /**
     * query schedule list
     *
     * @param loginUser   login user
     * @param projectCode project code
     * @return schedule list
     */
    List<ScheduleVO> queryScheduleList(User loginUser, long projectCode);

    /**
     * Query only the schedules that trigger standalone tasks in a project.
     *
     * @param loginUser   login user
     * @param projectCode project code
     * @return task schedules
     */
    List<ScheduleVO> queryTaskSchedules(User loginUser, long projectCode);

    /**
     * delete schedule by id
     *
     * @param loginUser login user
     * @param scheduleId schedule id
     */
    void deleteSchedulesById(User loginUser, Integer scheduleId);

    /**
     * preview schedule
     *
     * @param loginUser login user
     * @param schedule schedule expression
     * @return the next five fire time
     */
    List<String> previewSchedule(User loginUser, String schedule);

    /**
     * update workflow definition schedule
     *
     * @param loginUser login user
     * @param projectCode project code
     * @param workflowDefinitionCode workflow definition code
     * @param scheduleExpression scheduleExpression
     * @param warningType warning type
     * @param warningGroupId warning group id
     * @param failureStrategy failure strategy
     * @param workerGroup worker group
     * @param tenantCode tenant code
     * @param workflowInstancePriority workflow instance priority
     */
    Schedule updateScheduleByWorkflowDefinitionCode(User loginUser,
                                                    long projectCode,
                                                    long workflowDefinitionCode,
                                                    String scheduleExpression,
                                                    WarningType warningType,
                                                    int warningGroupId,
                                                    FailureStrategy failureStrategy,
                                                    Priority workflowInstancePriority,
                                                    String workerGroup,
                                                    String tenantCode,
                                                    long environmentCode);

    /**
     * Online the scheduler by scheduler id, if the related workflow definition is not online will throw exception.
     */
    void onlineScheduler(User loginUser, Long projectCode, Integer schedulerId);

    /**
     * Do online scheduler by workflow code, this method will not do permission check.
     */
    void onlineSchedulerByWorkflowCode(Long workflowDefinitionCode);

    /**
     * Offline the scheduler by scheduler id, will not offline the related workflow definition.
     */
    void offlineScheduler(User loginUser, Long projectCode, Integer schedulerId);

    /**
     * Do offline scheduler by workflow code, this method will not do permission check.
     */
    void offlineSchedulerByWorkflowCode(Long workflowDefinitionCode);
}
