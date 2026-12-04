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

import org.apache.dolphinscheduler.api.dto.ScheduleParam;
import org.apache.dolphinscheduler.api.enums.Status;
import org.apache.dolphinscheduler.api.exceptions.ServiceException;
import org.apache.dolphinscheduler.api.service.impl.SchedulerServiceImpl;
import org.apache.dolphinscheduler.api.validator.TenantExistValidator;
import org.apache.dolphinscheduler.api.vo.ScheduleVO;
import org.apache.dolphinscheduler.common.enums.FailureStrategy;
import org.apache.dolphinscheduler.common.enums.Priority;
import org.apache.dolphinscheduler.common.enums.ReleaseState;
import org.apache.dolphinscheduler.common.enums.ScheduleMissedFirePolicy;
import org.apache.dolphinscheduler.common.enums.ScheduleTriggerType;
import org.apache.dolphinscheduler.common.enums.WarningType;
import org.apache.dolphinscheduler.common.utils.JSONUtils;
import org.apache.dolphinscheduler.dao.entity.Project;
import org.apache.dolphinscheduler.dao.entity.Schedule;
import org.apache.dolphinscheduler.dao.entity.ScheduleTargetType;
import org.apache.dolphinscheduler.dao.entity.TaskDefinition;
import org.apache.dolphinscheduler.dao.entity.User;
import org.apache.dolphinscheduler.dao.entity.WorkflowDefinition;
import org.apache.dolphinscheduler.dao.repository.ProjectDao;
import org.apache.dolphinscheduler.dao.repository.ScheduleDao;
import org.apache.dolphinscheduler.dao.repository.TaskDefinitionDao;
import org.apache.dolphinscheduler.dao.repository.WorkflowDefinitionDao;
import org.apache.dolphinscheduler.scheduler.api.SchedulerApi;

import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
public class SchedulerServiceTest extends BaseServiceTestTool {

    @InjectMocks
    private SchedulerServiceImpl schedulerService;

    @Mock
    private ScheduleDao scheduleDao;

    @Mock
    private ProjectDao projectDao;

    @Mock
    private WorkflowDefinitionDao workflowDefinitionDao;

    @Mock
    private TaskDefinitionDao taskDefinitionDao;

    @Mock
    private ProjectService projectService;

    @Mock
    private ExecutorService executorService;

    @Mock
    private TenantExistValidator tenantExistValidator;

    @Mock
    private SchedulerApi schedulerApi;

    protected static User user;
    protected Exception exception;
    private static final String userName = "userName";
    private static final String projectName = "projectName";
    private static final long projectCode = 1L;
    private static final int userId = 1;
    private static final String processDefinitionName = "processDefinitionName";
    private static final long processDefinitionCode = 2L;
    private static final int processDefinitionVersion = 3;
    private static final int scheduleId = 3;
    private static final long taskDefinitionCode = 5L;
    private static final long environmentCode = 4L;

    @BeforeEach
    public void setUp() {
        user = new User();
        user.setUserName(userName);
        user.setId(userId);
    }

    @Test
    public void testScheduleParamMissedFirePolicyPresence() {
        String scheduleWithoutPolicy = "{\"startTime\":\"2019-12-16 00:00:00\","
                + "\"endTime\":\"2019-12-17 00:00:00\",\"crontab\":\"0 0 6 * * ? *\"}";
        String scheduleWithPolicy = "{\"startTime\":\"2019-12-16 00:00:00\","
                + "\"endTime\":\"2019-12-17 00:00:00\",\"crontab\":\"0 0 6 * * ? *\","
                + "\"missedFirePolicy\":\"SKIP_MISSED\"}";

        ScheduleParam withoutPolicy = JSONUtils.parseObject(scheduleWithoutPolicy, ScheduleParam.class);
        ScheduleParam withPolicy = JSONUtils.parseObject(scheduleWithPolicy, ScheduleParam.class);

        Assertions.assertEquals(ScheduleMissedFirePolicy.FIRE_ALL_MISSED, withoutPolicy.getMissedFirePolicy());
        Assertions.assertFalse(withoutPolicy.isMissedFirePolicySet());
        Assertions.assertEquals(ScheduleMissedFirePolicy.SKIP_MISSED, withPolicy.getMissedFirePolicy());
        Assertions.assertTrue(withPolicy.isMissedFirePolicySet());

        ScheduleParam withoutTriggerType = JSONUtils.parseObject(scheduleWithoutPolicy, ScheduleParam.class);
        ScheduleParam withTriggerType = JSONUtils.parseObject(
                scheduleWithoutPolicy.replace("}", ",\"triggerType\":\"INTERVAL\"}"), ScheduleParam.class);
        ScheduleParam withNullTriggerType = JSONUtils.parseObject(
                scheduleWithoutPolicy.replace("}", ",\"triggerType\":null}"), ScheduleParam.class);
        Assertions.assertFalse(withoutTriggerType.isTriggerTypeSet());
        Assertions.assertTrue(withTriggerType.isTriggerTypeSet());
        Assertions.assertEquals(ScheduleTriggerType.INTERVAL, withTriggerType.getTriggerType());
        Assertions.assertTrue(withNullTriggerType.isTriggerTypeSet());
        Assertions.assertNull(withNullTriggerType.getTriggerType());
    }

    @ParameterizedTest
    @EnumSource(ScheduleMissedFirePolicy.class)
    public void testInsertScheduleWithMissedFirePolicy(ScheduleMissedFirePolicy missedFirePolicy) {
        Project project = this.getProject();
        WorkflowDefinition workflowDefinition = this.getProcessDefinition();
        Schedule insertedSchedule = new Schedule();
        insertedSchedule.setId(scheduleId);
        Mockito.when(projectDao.queryByCode(projectCode)).thenReturn(project);
        Mockito.when(scheduleDao.queryByWorkflowDefinitionCode(processDefinitionCode)).thenReturn(null);
        Mockito.when(workflowDefinitionDao.queryByCode(processDefinitionCode))
                .thenReturn(Optional.of(workflowDefinition));
        Mockito.when(scheduleDao.queryById(Mockito.any())).thenReturn(insertedSchedule);

        Schedule result = schedulerService.insertSchedule(
                user, projectCode, processDefinitionCode, scheduleExpression(missedFirePolicy), WarningType.NONE, 0,
                FailureStrategy.CONTINUE, Priority.MEDIUM, "default", "tenantCode", environmentCode);

        ArgumentCaptor<Schedule> scheduleCaptor = ArgumentCaptor.forClass(Schedule.class);
        Mockito.verify(scheduleDao).insert(scheduleCaptor.capture());
        Assertions.assertEquals(missedFirePolicy, scheduleCaptor.getValue().getMissedFirePolicy());
        Assertions.assertSame(insertedSchedule, result);
    }

    @Test
    public void testInsertScheduleDefaultsMissedFirePolicy() {
        Mockito.when(projectDao.queryByCode(projectCode)).thenReturn(this.getProject());
        Mockito.when(scheduleDao.queryByWorkflowDefinitionCode(processDefinitionCode)).thenReturn(null);
        Mockito.when(workflowDefinitionDao.queryByCode(processDefinitionCode))
                .thenReturn(Optional.of(this.getProcessDefinition()));
        Mockito.when(scheduleDao.queryById(Mockito.anyInt())).thenReturn(new Schedule());

        schedulerService.insertSchedule(
                user, projectCode, processDefinitionCode, scheduleExpression(null), WarningType.NONE, 0,
                FailureStrategy.CONTINUE, Priority.MEDIUM, "default", "tenantCode", environmentCode);

        ArgumentCaptor<Schedule> scheduleCaptor = ArgumentCaptor.forClass(Schedule.class);
        Mockito.verify(scheduleDao).insert(scheduleCaptor.capture());
        Assertions.assertEquals(ScheduleMissedFirePolicy.FIRE_ALL_MISSED,
                scheduleCaptor.getValue().getMissedFirePolicy());
    }

    @Test
    public void testInsertScheduleDefaultsTriggerType() {
        Mockito.when(projectDao.queryByCode(projectCode)).thenReturn(this.getProject());
        Mockito.when(scheduleDao.queryByWorkflowDefinitionCode(processDefinitionCode)).thenReturn(null);
        Mockito.when(workflowDefinitionDao.queryByCode(processDefinitionCode))
                .thenReturn(Optional.of(this.getProcessDefinition()));
        Mockito.when(scheduleDao.queryById(Mockito.anyInt())).thenReturn(new Schedule());

        schedulerService.insertSchedule(
                user, projectCode, processDefinitionCode, scheduleExpression(null), WarningType.NONE, 0,
                FailureStrategy.CONTINUE, Priority.MEDIUM, "default", "tenantCode", environmentCode);

        ArgumentCaptor<Schedule> scheduleCaptor = ArgumentCaptor.forClass(Schedule.class);
        Mockito.verify(scheduleDao).insert(scheduleCaptor.capture());
        Assertions.assertEquals(ScheduleTriggerType.CRON, scheduleCaptor.getValue().getTriggerType());
    }

    @Test
    public void testInsertScheduleRejectsExplicitNullMissedFirePolicy() {
        assertInsertScheduleRejectsInvalidMissedFirePolicy("null");
    }

    @Test
    public void testInsertScheduleRejectsUnknownMissedFirePolicy() {
        assertInsertScheduleRejectsInvalidMissedFirePolicy("\"FIRE_ONCE_NWO\"");
    }

    @ParameterizedTest
    @EnumSource(ScheduleMissedFirePolicy.class)
    public void testUpdateScheduleWithMissedFirePolicy(ScheduleMissedFirePolicy missedFirePolicy) {
        Schedule schedule = this.getSchedule();
        schedule.setReleaseState(ReleaseState.OFFLINE);
        WorkflowDefinition workflowDefinition = this.getProcessDefinition();
        Mockito.when(projectDao.queryByCode(projectCode)).thenReturn(this.getProject());
        Mockito.when(scheduleDao.queryById(scheduleId)).thenReturn(schedule);
        Mockito.when(workflowDefinitionDao.queryByCode(processDefinitionCode))
                .thenReturn(Optional.of(workflowDefinition));

        schedulerService.updateSchedule(
                user, projectCode, scheduleId, scheduleExpression(missedFirePolicy), WarningType.NONE, 0,
                FailureStrategy.CONTINUE, Priority.MEDIUM, "default", "tenantCode", environmentCode);

        Assertions.assertEquals(missedFirePolicy, schedule.getMissedFirePolicy());
    }

    @Test
    public void testUpdateSchedulePreservesMissedFirePolicyWhenOmitted() {
        Schedule schedule = this.getSchedule();
        schedule.setReleaseState(ReleaseState.OFFLINE);
        schedule.setMissedFirePolicy(ScheduleMissedFirePolicy.SKIP_MISSED);
        WorkflowDefinition workflowDefinition = this.getProcessDefinition();
        Mockito.when(projectDao.queryByCode(projectCode)).thenReturn(this.getProject());
        Mockito.when(scheduleDao.queryById(scheduleId)).thenReturn(schedule);
        Mockito.when(workflowDefinitionDao.queryByCode(processDefinitionCode))
                .thenReturn(Optional.of(workflowDefinition));

        schedulerService.updateSchedule(
                user, projectCode, scheduleId, scheduleExpression(null), WarningType.NONE, 0,
                FailureStrategy.CONTINUE, Priority.MEDIUM, "default", "tenantCode", environmentCode);

        Assertions.assertEquals(ScheduleMissedFirePolicy.SKIP_MISSED, schedule.getMissedFirePolicy());
    }

    @Test
    public void testUpdateSchedulePreservesTriggerTypeWhenOmitted() {
        Schedule schedule = this.getSchedule();
        schedule.setReleaseState(ReleaseState.OFFLINE);
        schedule.setTriggerType(ScheduleTriggerType.INTERVAL);
        WorkflowDefinition workflowDefinition = this.getProcessDefinition();
        Mockito.when(projectDao.queryByCode(projectCode)).thenReturn(this.getProject());
        Mockito.when(scheduleDao.queryById(scheduleId)).thenReturn(schedule);
        Mockito.when(workflowDefinitionDao.queryByCode(processDefinitionCode))
                .thenReturn(Optional.of(workflowDefinition));

        schedulerService.updateSchedule(
                user, projectCode, scheduleId,
                "{\"startTime\":\"2019-12-16 00:00:00\",\"endTime\":\"2019-12-17 00:00:00\","
                        + "\"crontab\":\"{\\\"second\\\":10,\\\"repeat\\\":-1}\","
                        + "\"timezoneId\":\"Asia/Shanghai\"}",
                WarningType.NONE, 0, FailureStrategy.CONTINUE, Priority.MEDIUM, "default", "tenantCode",
                environmentCode);

        Assertions.assertEquals(ScheduleTriggerType.INTERVAL, schedule.getTriggerType());
        Assertions.assertEquals("{\"second\":10,\"repeat\":-1}", schedule.getCrontab());
    }

    @Test
    public void testUpdateScheduleChangesTriggerTypeWhenProvided() {
        Schedule schedule = this.getSchedule();
        schedule.setReleaseState(ReleaseState.OFFLINE);
        schedule.setTriggerType(ScheduleTriggerType.INTERVAL);
        WorkflowDefinition workflowDefinition = this.getProcessDefinition();
        Mockito.when(projectDao.queryByCode(projectCode)).thenReturn(this.getProject());
        Mockito.when(scheduleDao.queryById(scheduleId)).thenReturn(schedule);
        Mockito.when(workflowDefinitionDao.queryByCode(processDefinitionCode))
                .thenReturn(Optional.of(workflowDefinition));

        schedulerService.updateSchedule(
                user, projectCode, scheduleId,
                "{\"startTime\":\"2019-12-16 00:00:00\",\"endTime\":\"2019-12-17 00:00:00\","
                        + "\"crontab\":\"0 0 6 * * ? *\",\"timezoneId\":\"Asia/Shanghai\","
                        + "\"triggerType\":\"CRON\"}",
                WarningType.NONE, 0, FailureStrategy.CONTINUE, Priority.MEDIUM, "default", "tenantCode",
                environmentCode);

        Assertions.assertEquals(ScheduleTriggerType.CRON, schedule.getTriggerType());
    }

    @Test
    public void testUpdateScheduleRejectsExplicitNullTriggerType() {
        Schedule schedule = this.getSchedule();
        schedule.setReleaseState(ReleaseState.OFFLINE);
        schedule.setTriggerType(ScheduleTriggerType.INTERVAL);
        WorkflowDefinition workflowDefinition = this.getProcessDefinition();
        Mockito.when(projectDao.queryByCode(projectCode)).thenReturn(this.getProject());
        Mockito.when(scheduleDao.queryById(scheduleId)).thenReturn(schedule);
        Mockito.when(workflowDefinitionDao.queryByCode(processDefinitionCode))
                .thenReturn(Optional.of(workflowDefinition));

        Assertions.assertThrows(ServiceException.class, () -> schedulerService.updateSchedule(
                user, projectCode, scheduleId,
                "{\"startTime\":\"2019-12-16 00:00:00\",\"endTime\":\"2019-12-17 00:00:00\","
                        + "\"crontab\":\"{\\\"second\\\":10,\\\"repeat\\\":-1}\","
                        + "\"timezoneId\":\"Asia/Shanghai\",\"triggerType\":null}",
                WarningType.NONE, 0, FailureStrategy.CONTINUE, Priority.MEDIUM, "default", "tenantCode",
                environmentCode));
        Assertions.assertEquals(ScheduleTriggerType.INTERVAL, schedule.getTriggerType());
        Mockito.verify(scheduleDao, Mockito.never()).updateById(Mockito.any());
    }

    @Test
    public void testUpdateScheduleRejectsExplicitNullMissedFirePolicy() {
        assertUpdateScheduleRejectsInvalidMissedFirePolicy("null");
    }

    @Test
    public void testUpdateScheduleRejectsUnknownMissedFirePolicy() {
        assertUpdateScheduleRejectsInvalidMissedFirePolicy("\"FIRE_ONCE_NWO\"");
    }

    private void assertInsertScheduleRejectsInvalidMissedFirePolicy(String missedFirePolicyValue) {
        Mockito.when(projectDao.queryByCode(projectCode)).thenReturn(this.getProject());
        Mockito.when(scheduleDao.queryByWorkflowDefinitionCode(processDefinitionCode)).thenReturn(null);
        Mockito.when(workflowDefinitionDao.queryByCode(processDefinitionCode))
                .thenReturn(Optional.of(this.getProcessDefinition()));

        exception = Assertions.assertThrows(ServiceException.class,
                () -> schedulerService.insertSchedule(
                        user, projectCode, processDefinitionCode,
                        scheduleExpressionWithPolicyValue(missedFirePolicyValue),
                        WarningType.NONE, 0, FailureStrategy.CONTINUE, Priority.MEDIUM, "default", "tenantCode",
                        environmentCode));

        Assertions.assertEquals(Status.REQUEST_PARAMS_NOT_VALID_ERROR.getCode(),
                ((ServiceException) exception).getCode());
        Mockito.verify(scheduleDao, Mockito.never()).insert(Mockito.any());
    }

    private void assertUpdateScheduleRejectsInvalidMissedFirePolicy(String missedFirePolicyValue) {
        Schedule schedule = this.getSchedule();
        schedule.setReleaseState(ReleaseState.OFFLINE);
        schedule.setMissedFirePolicy(ScheduleMissedFirePolicy.SKIP_MISSED);
        Mockito.when(projectDao.queryByCode(projectCode)).thenReturn(this.getProject());
        Mockito.when(scheduleDao.queryById(scheduleId)).thenReturn(schedule);
        Mockito.when(workflowDefinitionDao.queryByCode(processDefinitionCode))
                .thenReturn(Optional.of(this.getProcessDefinition()));

        exception = Assertions.assertThrows(ServiceException.class,
                () -> schedulerService.updateSchedule(
                        user, projectCode, scheduleId, scheduleExpressionWithPolicyValue(missedFirePolicyValue),
                        WarningType.NONE, 0, FailureStrategy.CONTINUE, Priority.MEDIUM, "default", "tenantCode",
                        environmentCode));

        Assertions.assertEquals(Status.REQUEST_PARAMS_NOT_VALID_ERROR.getCode(),
                ((ServiceException) exception).getCode());
        Assertions.assertEquals(ScheduleMissedFirePolicy.SKIP_MISSED, schedule.getMissedFirePolicy());
        Mockito.verify(scheduleDao, Mockito.never()).updateById(Mockito.any());
    }

    private String scheduleExpression(ScheduleMissedFirePolicy missedFirePolicy) {
        String policy = missedFirePolicy == null ? "" : ",\"missedFirePolicy\":\"" + missedFirePolicy.name() + "\"";
        return scheduleExpressionWithPolicy(policy);
    }

    private String scheduleExpressionWithPolicyValue(String missedFirePolicyValue) {
        return scheduleExpressionWithPolicy(",\"missedFirePolicy\":" + missedFirePolicyValue);
    }

    private String scheduleExpressionWithPolicy(String policy) {
        return "{\"startTime\":\"2019-12-16 00:00:00\",\"endTime\":\"2019-12-17 00:00:00\","
                + "\"crontab\":\"0 0 6 * * ? *\",\"timezoneId\":\"Asia/Shanghai\"" + policy + "}";
    }

    @Test
    public void testDeleteSchedules() {
        Schedule schedule = this.getSchedule();

        // error schedule not exists
        exception = Assertions.assertThrows(ServiceException.class,
                () -> schedulerService.deleteSchedulesById(user, scheduleId));
        Assertions.assertEquals(Status.SCHEDULE_NOT_EXISTS.getCode(), ((ServiceException) exception).getCode());

        // error schedule already online
        schedule.setReleaseState(ReleaseState.ONLINE);
        Mockito.when(scheduleDao.queryById(scheduleId)).thenReturn(schedule);
        exception = Assertions.assertThrows(ServiceException.class,
                () -> schedulerService.deleteSchedulesById(user, scheduleId));
        Assertions.assertEquals(Status.SCHEDULE_STATE_ONLINE.getCode(), ((ServiceException) exception).getCode());
        schedule.setReleaseState(ReleaseState.OFFLINE);

        // error user not own schedule
        int notOwnUserId = 2;
        schedule.setUserId(notOwnUserId);
        Mockito.when(scheduleDao.queryById(scheduleId)).thenReturn(schedule);
        exception = Assertions.assertThrows(ServiceException.class,
                () -> schedulerService.deleteSchedulesById(user, scheduleId));
        Assertions.assertEquals(Status.USER_NO_OPERATION_PERM.getMsg(), exception.getMessage());
        schedule.setUserId(userId);

        // error process definition not exists
        Mockito.when(scheduleDao.queryById(scheduleId)).thenReturn(schedule);
        exception = Assertions.assertThrows(ServiceException.class,
                () -> schedulerService.deleteSchedulesById(user, scheduleId));
        Assertions.assertEquals(Status.WORKFLOW_DEFINITION_NOT_EXIST.getCode(),
                ((ServiceException) exception).getCode());

        // error project permissions
        Mockito.when(workflowDefinitionDao.queryByCode(processDefinitionCode))
                .thenReturn(Optional.of(this.getProcessDefinition()));
        Project project = this.getProject();
        Mockito.when(projectDao.queryByCode(projectCode)).thenReturn(project);
        Mockito.doThrow(new ServiceException(Status.USER_NO_WRITE_PROJECT_PERM)).when(projectService)
                .checkHasProjectWritePermissionThrowException(user, project);
        exception = Assertions.assertThrows(ServiceException.class,
                () -> schedulerService.deleteSchedulesById(user, scheduleId));
        Assertions.assertEquals(Status.USER_NO_WRITE_PROJECT_PERM.getCode(),
                ((ServiceException) exception).getCode());

        // error delete mapper
        Mockito.doNothing().when(projectService).checkHasProjectWritePermissionThrowException(user, project);
        Mockito.when(scheduleDao.deleteById(scheduleId)).thenReturn(false);
        exception = Assertions.assertThrows(ServiceException.class,
                () -> schedulerService.deleteSchedulesById(user, scheduleId));
        Assertions.assertEquals(Status.DELETE_SCHEDULE_BY_ID_ERROR.getCode(), ((ServiceException) exception).getCode());

        // success
        Mockito.when(scheduleDao.deleteById(scheduleId)).thenReturn(true);
        Assertions.assertDoesNotThrow(() -> schedulerService.deleteSchedulesById(user, scheduleId));
    }

    @Test
    public void testInsertScheduleWorkflowNotExists() {
        Mockito.when(projectDao.queryByCode(projectCode)).thenReturn(this.getProject());
        Mockito.when(workflowDefinitionDao.queryByCode(processDefinitionCode))
                .thenReturn(Optional.empty());

        exception = Assertions.assertThrows(ServiceException.class,
                () -> schedulerService.insertSchedule(
                        user, projectCode, processDefinitionCode, scheduleExpression(null), WarningType.NONE, 0,
                        FailureStrategy.CONTINUE, Priority.MEDIUM, "default", "tenantCode", environmentCode));
        Assertions.assertEquals(Status.WORKFLOW_DEFINITION_NOT_EXIST.getCode(),
                ((ServiceException) exception).getCode());
    }

    @Test
    public void testInsertScheduleWorkflowFromAnotherProject() {
        Project project = this.getProject();
        WorkflowDefinition workflowDefinition = this.getProcessDefinition();
        workflowDefinition.setProjectCode(999L);
        Mockito.when(projectDao.queryByCode(projectCode)).thenReturn(project);
        Mockito.when(workflowDefinitionDao.queryByCode(processDefinitionCode))
                .thenReturn(Optional.of(workflowDefinition));

        exception = Assertions.assertThrows(ServiceException.class,
                () -> schedulerService.insertSchedule(
                        user, projectCode, processDefinitionCode, scheduleExpression(null), WarningType.NONE, 0,
                        FailureStrategy.CONTINUE, Priority.MEDIUM, "default", "tenantCode", environmentCode));
        Assertions.assertEquals(Status.WORKFLOW_DEFINITION_NOT_EXIST.getCode(),
                ((ServiceException) exception).getCode());
    }

    @Test
    public void testInsertScheduleOfflineWorkflow() {
        Project project = this.getProject();
        WorkflowDefinition workflowDefinition = this.getProcessDefinition();
        workflowDefinition.setReleaseState(ReleaseState.OFFLINE);
        Schedule insertedSchedule = new Schedule();
        insertedSchedule.setId(scheduleId);
        Mockito.when(projectDao.queryByCode(projectCode)).thenReturn(project);
        Mockito.when(scheduleDao.queryByWorkflowDefinitionCode(processDefinitionCode)).thenReturn(null);
        Mockito.when(workflowDefinitionDao.queryByCode(processDefinitionCode))
                .thenReturn(Optional.of(workflowDefinition));
        Mockito.when(scheduleDao.queryById(Mockito.any())).thenReturn(insertedSchedule);

        Schedule result = schedulerService.insertSchedule(
                user, projectCode, processDefinitionCode, scheduleExpression(null), WarningType.NONE, 0,
                FailureStrategy.CONTINUE, Priority.MEDIUM, "default", "tenantCode", environmentCode);

        ArgumentCaptor<Schedule> scheduleCaptor = ArgumentCaptor.forClass(Schedule.class);
        Mockito.verify(scheduleDao).insert(scheduleCaptor.capture());
        Assertions.assertSame(insertedSchedule, result);
        Assertions.assertEquals(ReleaseState.OFFLINE, scheduleCaptor.getValue().getReleaseState());
        Mockito.verifyNoInteractions(schedulerApi);
    }

    @Test
    public void testOnlineSchedulerRejectsOfflineWorkflow() {
        Schedule schedule = this.getSchedule();
        schedule.setReleaseState(ReleaseState.OFFLINE);
        WorkflowDefinition workflowDefinition = this.getProcessDefinition();
        workflowDefinition.setReleaseState(ReleaseState.OFFLINE);
        Mockito.when(projectDao.queryByCode(projectCode)).thenReturn(this.getProject());
        Mockito.when(scheduleDao.queryById(scheduleId)).thenReturn(schedule);
        Mockito.when(workflowDefinitionDao.queryByCode(processDefinitionCode))
                .thenReturn(Optional.of(workflowDefinition));

        ServiceException ex = Assertions.assertThrows(ServiceException.class,
                () -> schedulerService.onlineScheduler(user, projectCode, scheduleId));
        Assertions.assertEquals(Status.WORKFLOW_DEFINITION_NOT_RELEASE.getCode(), ex.getCode());
        Mockito.verify(scheduleDao, Mockito.never()).updateById(Mockito.any());
        Mockito.verifyNoInteractions(schedulerApi);
    }

    @Test
    public void testOnlineSchedulerRejectsOfflineSubWorkflow() {
        Schedule schedule = this.getSchedule();
        schedule.setReleaseState(ReleaseState.OFFLINE);
        WorkflowDefinition workflowDefinition = this.getProcessDefinition();
        workflowDefinition.setReleaseState(ReleaseState.ONLINE);
        Mockito.when(projectDao.queryByCode(projectCode)).thenReturn(this.getProject());
        Mockito.when(scheduleDao.queryById(scheduleId)).thenReturn(schedule);
        Mockito.when(workflowDefinitionDao.queryByCode(processDefinitionCode))
                .thenReturn(Optional.of(workflowDefinition));
        Mockito.when(executorService.checkSubWorkflowDefinitionValid(workflowDefinition)).thenReturn(false);

        ServiceException ex = Assertions.assertThrows(ServiceException.class,
                () -> schedulerService.onlineScheduler(user, projectCode, scheduleId));
        Assertions.assertEquals(Status.SUB_WORKFLOW_DEFINITION_NOT_RELEASE.getCode(), ex.getCode());
        Assertions.assertEquals(ReleaseState.OFFLINE, schedule.getReleaseState());
        Mockito.verify(scheduleDao, Mockito.never()).updateById(Mockito.any());
        Mockito.verifyNoInteractions(schedulerApi);
    }

    @Test
    public void testOnlineSchedulerSucceedsWhenSubWorkflowOnline() {
        Schedule schedule = this.getSchedule();
        schedule.setReleaseState(ReleaseState.OFFLINE);
        WorkflowDefinition workflowDefinition = this.getProcessDefinition();
        workflowDefinition.setReleaseState(ReleaseState.ONLINE);
        Project project = this.getProject();
        Mockito.when(projectDao.queryByCode(projectCode)).thenReturn(project);
        Mockito.when(scheduleDao.queryById(scheduleId)).thenReturn(schedule);
        Mockito.when(workflowDefinitionDao.queryByCode(processDefinitionCode))
                .thenReturn(Optional.of(workflowDefinition));
        Mockito.when(executorService.checkSubWorkflowDefinitionValid(workflowDefinition)).thenReturn(true);

        schedulerService.onlineScheduler(user, projectCode, scheduleId);

        Assertions.assertEquals(ReleaseState.ONLINE, schedule.getReleaseState());
        Mockito.verify(scheduleDao).updateById(schedule);
        Mockito.verify(schedulerApi).insertOrUpdateScheduleTask(project.getId(), schedule);
    }

    @Test
    public void testReadOnlyUserCannotChangeSchedule() {
        Project project = this.getProject();
        Mockito.when(projectDao.queryByCode(projectCode)).thenReturn(project);
        Mockito.doThrow(new ServiceException(Status.USER_NO_WRITE_PROJECT_PERM)).when(projectService)
                .checkHasProjectWritePermissionThrowException(user, project);
        Mockito.doThrow(new ServiceException(Status.USER_NO_WRITE_PROJECT_PERM)).when(projectService)
                .checkHasProjectWritePermissionThrowException(user, projectCode);

        Assertions.assertThrows(ServiceException.class,
                () -> schedulerService.insertSchedule(
                        user, projectCode, processDefinitionCode, scheduleExpression(null), WarningType.NONE, 0,
                        FailureStrategy.CONTINUE, Priority.MEDIUM, "default", "tenantCode", environmentCode));
        Assertions.assertThrows(ServiceException.class,
                () -> schedulerService.updateSchedule(
                        user, projectCode, scheduleId, scheduleExpression(null), WarningType.NONE, 0,
                        FailureStrategy.CONTINUE, Priority.MEDIUM, "default", "tenantCode", environmentCode));
        Assertions.assertThrows(ServiceException.class,
                () -> schedulerService.updateScheduleByWorkflowDefinitionCode(
                        user, projectCode, processDefinitionCode, scheduleExpression(null), WarningType.NONE, 0,
                        FailureStrategy.CONTINUE, Priority.MEDIUM, "default", "tenantCode", environmentCode));
        Assertions.assertThrows(ServiceException.class,
                () -> schedulerService.onlineScheduler(user, projectCode, scheduleId));
        Assertions.assertThrows(ServiceException.class,
                () -> schedulerService.offlineScheduler(user, projectCode, scheduleId));

        Mockito.verify(scheduleDao, Mockito.never()).insert(Mockito.any());
        Mockito.verify(scheduleDao, Mockito.never()).updateById(Mockito.any());
    }

    @Test
    public void testProjectCodeCannotAuthorizeScheduleFromAnotherProject() {
        Schedule schedule = this.getSchedule();
        WorkflowDefinition workflowDefinition = this.getProcessDefinition();
        workflowDefinition.setProjectCode(2L);
        Mockito.when(scheduleDao.queryById(scheduleId)).thenReturn(schedule);
        Mockito.when(workflowDefinitionDao.queryByCode(processDefinitionCode))
                .thenReturn(Optional.of(workflowDefinition));

        ServiceException onlineEx = Assertions.assertThrows(ServiceException.class,
                () -> schedulerService.onlineScheduler(user, projectCode, scheduleId));
        ServiceException offlineEx = Assertions.assertThrows(ServiceException.class,
                () -> schedulerService.offlineScheduler(user, projectCode, scheduleId));

        Assertions.assertEquals(Status.SCHEDULE_NOT_EXISTS.getCode(), onlineEx.getCode());
        Assertions.assertEquals(Status.SCHEDULE_NOT_EXISTS.getCode(), offlineEx.getCode());
        Mockito.verify(scheduleDao, Mockito.never()).updateById(Mockito.any());
        Mockito.verifyNoInteractions(schedulerApi);
    }

    @Test
    public void testOnlineTaskScheduleSucceeds() {
        Schedule schedule = this.getTaskSchedule();
        schedule.setReleaseState(ReleaseState.OFFLINE);
        Project project = this.getProject();
        Mockito.when(projectDao.queryByCode(projectCode)).thenReturn(project);
        Mockito.when(scheduleDao.queryById(scheduleId)).thenReturn(schedule);
        Mockito.when(taskDefinitionDao.queryByCode(taskDefinitionCode)).thenReturn(this.getTaskDefinition());

        schedulerService.onlineTaskSchedule(user, projectCode, scheduleId);

        Assertions.assertEquals(ReleaseState.ONLINE, schedule.getReleaseState());
        Mockito.verify(scheduleDao).updateById(schedule);
        Mockito.verify(schedulerApi).insertOrUpdateScheduleTask(project.getId(), schedule);
        Mockito.verifyNoInteractions(workflowDefinitionDao);
    }

    @Test
    public void testOfflineTaskScheduleSucceeds() {
        Schedule schedule = this.getTaskSchedule();
        schedule.setReleaseState(ReleaseState.ONLINE);
        Project project = this.getProject();
        Mockito.when(projectDao.queryByCode(projectCode)).thenReturn(project);
        Mockito.when(scheduleDao.queryById(scheduleId)).thenReturn(schedule);
        Mockito.when(taskDefinitionDao.queryByCode(taskDefinitionCode)).thenReturn(this.getTaskDefinition());

        schedulerService.offlineTaskSchedule(user, projectCode, scheduleId);

        Assertions.assertEquals(ReleaseState.OFFLINE, schedule.getReleaseState());
        Mockito.verify(scheduleDao).updateById(schedule);
        Mockito.verify(schedulerApi).deleteScheduleTask(project.getId(), scheduleId);
        Mockito.verifyNoInteractions(workflowDefinitionDao);
    }

    @Test
    public void testTaskScheduleRejectsWorkflowSchedule() {
        Mockito.when(projectDao.queryByCode(projectCode)).thenReturn(this.getProject());
        Mockito.when(scheduleDao.queryById(scheduleId)).thenReturn(this.getSchedule());

        ServiceException ex = Assertions.assertThrows(ServiceException.class,
                () -> schedulerService.onlineTaskSchedule(user, projectCode, scheduleId));

        Assertions.assertEquals(Status.SCHEDULE_NOT_EXISTS.getCode(), ex.getCode());
        Mockito.verify(scheduleDao, Mockito.never()).updateById(Mockito.any());
        Mockito.verifyNoInteractions(schedulerApi);
    }

    @Test
    public void testTaskScheduleRejectsTaskFromAnotherProject() {
        Schedule schedule = this.getTaskSchedule();
        TaskDefinition taskDefinition = this.getTaskDefinition();
        taskDefinition.setProjectCode(2L);
        Mockito.when(projectDao.queryByCode(projectCode)).thenReturn(this.getProject());
        Mockito.when(scheduleDao.queryById(scheduleId)).thenReturn(schedule);
        Mockito.when(taskDefinitionDao.queryByCode(taskDefinitionCode)).thenReturn(taskDefinition);

        ServiceException ex = Assertions.assertThrows(ServiceException.class,
                () -> schedulerService.onlineTaskSchedule(user, projectCode, scheduleId));

        Assertions.assertEquals(Status.TASK_DEFINE_NOT_EXIST.getCode(), ex.getCode());
        Mockito.verifyNoInteractions(schedulerApi);
    }

    @Test
    public void testQueryTaskSchedulesFillsTaskNameAndType() {
        Schedule taskSchedule = this.getTaskSchedule();
        taskSchedule.setStartTime(new Date());
        taskSchedule.setEndTime(new Date());
        TaskDefinition taskDefinition = this.getTaskDefinition();
        taskDefinition.setTaskType("SHELL");
        Mockito.when(projectDao.queryByCode(projectCode)).thenReturn(this.getProject());
        Mockito.when(scheduleDao.queryTaskScheduleListByProjectCode(projectCode))
                .thenReturn(Arrays.asList(taskSchedule));
        Mockito.when(taskDefinitionDao.queryByCode(taskDefinitionCode)).thenReturn(taskDefinition);

        List<ScheduleVO> result = schedulerService.queryTaskSchedules(user, projectCode);

        Assertions.assertEquals(1, result.size());
        Assertions.assertEquals(taskDefinition.getName(), result.get(0).getTaskDefinitionName());
        Assertions.assertEquals("SHELL", result.get(0).getTaskDefinitionType());
    }

    @Test
    public void testUpdateTaskScheduleRejectsOnlineSchedule() {
        Schedule schedule = this.getTaskSchedule();
        schedule.setReleaseState(ReleaseState.ONLINE);
        Mockito.when(projectDao.queryByCode(projectCode)).thenReturn(this.getProject());
        Mockito.when(scheduleDao.queryById(scheduleId)).thenReturn(schedule);
        Mockito.when(taskDefinitionDao.queryByCode(taskDefinitionCode)).thenReturn(this.getTaskDefinition());

        ServiceException ex = Assertions.assertThrows(ServiceException.class,
                () -> schedulerService.updateTaskSchedule(user, projectCode, scheduleId, scheduleExpression(null),
                        WarningType.NONE, 0, FailureStrategy.CONTINUE, Priority.MEDIUM, "default", "tenantCode",
                        environmentCode, null, null, null));

        Assertions.assertEquals(Status.SCHEDULE_CRON_ONLINE_FORBID_UPDATE.getCode(), ex.getCode());
        Mockito.verify(scheduleDao, Mockito.never()).updateById(Mockito.any());
    }

    @Test
    public void testUpdateTaskScheduleUpdatesCrontab() {
        Schedule schedule = this.getTaskSchedule();
        schedule.setReleaseState(ReleaseState.OFFLINE);
        Mockito.when(projectDao.queryByCode(projectCode)).thenReturn(this.getProject());
        Mockito.when(scheduleDao.queryById(scheduleId)).thenReturn(schedule);
        Mockito.when(taskDefinitionDao.queryByCode(taskDefinitionCode)).thenReturn(this.getTaskDefinition());

        Schedule result = schedulerService.updateTaskSchedule(user, projectCode, scheduleId, scheduleExpression(null),
                WarningType.NONE, 0, FailureStrategy.CONTINUE, Priority.MEDIUM, "default", "tenantCode",
                environmentCode, null, null, null);

        Assertions.assertSame(schedule, result);
        Assertions.assertEquals("0 0 6 * * ? *", schedule.getCrontab());
        Assertions.assertEquals("tenantCode", schedule.getTenantCode());
        Mockito.verify(scheduleDao).updateById(schedule);
        Mockito.verifyNoInteractions(workflowDefinitionDao);
        Mockito.verifyNoInteractions(schedulerApi);
    }

    @Test
    public void testUpdateTaskScheduleRebindsAnotherTaskDefinition() {
        Schedule schedule = this.getTaskSchedule();
        schedule.setReleaseState(ReleaseState.OFFLINE);
        long targetTaskCode = taskDefinitionCode + 1;
        TaskDefinition targetTask = this.getTaskDefinition();
        targetTask.setCode(targetTaskCode);
        targetTask.setVersion(3);
        Mockito.when(projectDao.queryByCode(projectCode)).thenReturn(this.getProject());
        Mockito.when(scheduleDao.queryById(scheduleId)).thenReturn(schedule);
        Mockito.when(taskDefinitionDao.queryByCode(taskDefinitionCode)).thenReturn(this.getTaskDefinition());
        Mockito.when(taskDefinitionDao.queryByCode(targetTaskCode)).thenReturn(targetTask);
        Mockito.when(scheduleDao.queryByTaskDefinitionCode(targetTaskCode)).thenReturn(null);

        schedulerService.updateTaskSchedule(user, projectCode, scheduleId, scheduleExpression(null),
                WarningType.NONE, 0, FailureStrategy.CONTINUE, Priority.MEDIUM, "default", "tenantCode",
                environmentCode, targetTaskCode, null, null);

        Assertions.assertEquals(targetTaskCode, schedule.getTaskDefinitionCode().longValue());
        Assertions.assertEquals(3, schedule.getTaskDefinitionVersion().intValue());
        Mockito.verify(scheduleDao).updateById(schedule);
    }

    @Test
    public void testUpdateTaskScheduleRejectsTaskDefinitionAlreadyScheduled() {
        Schedule schedule = this.getTaskSchedule();
        schedule.setReleaseState(ReleaseState.OFFLINE);
        long targetTaskCode = taskDefinitionCode + 1;
        TaskDefinition targetTask = this.getTaskDefinition();
        targetTask.setCode(targetTaskCode);
        Schedule otherSchedule = this.getTaskSchedule();
        otherSchedule.setId(scheduleId + 1);
        otherSchedule.setTaskDefinitionCode(targetTaskCode);
        Mockito.when(projectDao.queryByCode(projectCode)).thenReturn(this.getProject());
        Mockito.when(scheduleDao.queryById(scheduleId)).thenReturn(schedule);
        Mockito.when(taskDefinitionDao.queryByCode(taskDefinitionCode)).thenReturn(this.getTaskDefinition());
        Mockito.when(taskDefinitionDao.queryByCode(targetTaskCode)).thenReturn(targetTask);
        Mockito.when(scheduleDao.queryByTaskDefinitionCode(targetTaskCode)).thenReturn(otherSchedule);

        ServiceException ex = Assertions.assertThrows(ServiceException.class,
                () -> schedulerService.updateTaskSchedule(user, projectCode, scheduleId, scheduleExpression(null),
                        WarningType.NONE, 0, FailureStrategy.CONTINUE, Priority.MEDIUM, "default", "tenantCode",
                        environmentCode, targetTaskCode, null, null));

        Assertions.assertEquals(Status.SCHEDULE_ALREADY_EXISTS.getCode(), ex.getCode());
        Mockito.verify(scheduleDao, Mockito.never()).updateById(Mockito.any());
    }

    @Test
    public void testDeleteTaskScheduleRejectsOnlineSchedule() {
        Schedule schedule = this.getTaskSchedule();
        schedule.setReleaseState(ReleaseState.ONLINE);
        Mockito.when(projectDao.queryByCode(projectCode)).thenReturn(this.getProject());
        Mockito.when(scheduleDao.queryById(scheduleId)).thenReturn(schedule);
        Mockito.when(taskDefinitionDao.queryByCode(taskDefinitionCode)).thenReturn(this.getTaskDefinition());

        ServiceException ex = Assertions.assertThrows(ServiceException.class,
                () -> schedulerService.deleteTaskSchedule(user, projectCode, scheduleId));

        Assertions.assertEquals(Status.SCHEDULE_STATE_ONLINE.getCode(), ex.getCode());
        Mockito.verify(scheduleDao, Mockito.never()).deleteById(Mockito.any());
    }

    @Test
    public void testDeleteTaskScheduleSucceedsWhenOffline() {
        Schedule schedule = this.getTaskSchedule();
        schedule.setReleaseState(ReleaseState.OFFLINE);
        Mockito.when(projectDao.queryByCode(projectCode)).thenReturn(this.getProject());
        Mockito.when(scheduleDao.queryById(scheduleId)).thenReturn(schedule);
        Mockito.when(taskDefinitionDao.queryByCode(taskDefinitionCode)).thenReturn(this.getTaskDefinition());
        Mockito.when(scheduleDao.deleteById(scheduleId)).thenReturn(true);

        schedulerService.deleteTaskSchedule(user, projectCode, scheduleId);

        Mockito.verify(scheduleDao).deleteById(scheduleId);
    }

    private Project getProject() {
        Project project = new Project();
        project.setId(1);
        project.setName(projectName);
        project.setCode(projectCode);
        project.setUserId(userId);
        return project;
    }

    private WorkflowDefinition getProcessDefinition() {
        WorkflowDefinition workflowDefinition = new WorkflowDefinition();
        workflowDefinition.setName(processDefinitionName);
        workflowDefinition.setCode(processDefinitionCode);
        workflowDefinition.setProjectCode(projectCode);
        workflowDefinition.setVersion(processDefinitionVersion);
        workflowDefinition.setUserId(userId);
        return workflowDefinition;
    }

    private Schedule getSchedule() {
        Schedule schedule = new Schedule();
        schedule.setId(scheduleId);
        schedule.setWorkflowDefinitionCode(processDefinitionCode);
        schedule.setEnvironmentCode(environmentCode);
        schedule.setUserId(userId);
        return schedule;
    }

    private TaskDefinition getTaskDefinition() {
        TaskDefinition taskDefinition = new TaskDefinition(taskDefinitionCode, 1);
        taskDefinition.setProjectCode(projectCode);
        return taskDefinition;
    }

    private Schedule getTaskSchedule() {
        Schedule schedule = new Schedule();
        schedule.setId(scheduleId);
        schedule.setWorkflowDefinitionCode(0L);
        schedule.setTaskDefinitionCode(taskDefinitionCode);
        schedule.setTaskDefinitionVersion(1);
        schedule.setScheduleTargetType(ScheduleTargetType.TASK);
        schedule.setEnvironmentCode(environmentCode);
        schedule.setUserId(userId);
        return schedule;
    }

}
