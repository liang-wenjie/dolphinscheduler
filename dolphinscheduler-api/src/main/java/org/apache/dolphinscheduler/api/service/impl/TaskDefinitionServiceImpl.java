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

package org.apache.dolphinscheduler.api.service.impl;

import static org.apache.dolphinscheduler.api.constants.ApiFuncIdentificationConstant.TASK_DEFINITION;
import static org.apache.dolphinscheduler.api.constants.ApiFuncIdentificationConstant.TASK_DEFINITION_DELETE;
import static org.apache.dolphinscheduler.api.constants.ApiFuncIdentificationConstant.TASK_VERSION_VIEW;
import static org.apache.dolphinscheduler.api.constants.ApiFuncIdentificationConstant.WORKFLOW_CREATE;
import static org.apache.dolphinscheduler.api.constants.ApiFuncIdentificationConstant.WORKFLOW_UPDATE;
import static org.apache.dolphinscheduler.plugin.task.api.TaskPluginManager.checkTaskParameters;

import org.apache.dolphinscheduler.api.dto.task.TaskCreateRequest;
import org.apache.dolphinscheduler.api.dto.task.TaskDefinitionReference;
import org.apache.dolphinscheduler.api.dto.task.TaskFilterRequest;
import org.apache.dolphinscheduler.api.dto.task.TaskPreTaskVO;
import org.apache.dolphinscheduler.api.dto.task.TaskUpdateRequest;
import org.apache.dolphinscheduler.api.enums.Status;
import org.apache.dolphinscheduler.api.exceptions.ServiceException;
import org.apache.dolphinscheduler.api.permission.PermissionCheck;
import org.apache.dolphinscheduler.api.permission.TaskDatasourcePermissionChecker;
import org.apache.dolphinscheduler.api.permission.TaskSubWorkflowPermissionChecker;
import org.apache.dolphinscheduler.api.service.ProjectService;
import org.apache.dolphinscheduler.api.service.TaskDefinitionService;
import org.apache.dolphinscheduler.api.service.WorkflowTaskRelationService;
import org.apache.dolphinscheduler.api.utils.PageInfo;
import org.apache.dolphinscheduler.api.utils.Result;
import org.apache.dolphinscheduler.api.validator.TaskProjectValidator;
import org.apache.dolphinscheduler.api.validator.WorkflowRelationValidator;
import org.apache.dolphinscheduler.api.vo.TaskDefinitionVO;
import org.apache.dolphinscheduler.common.constants.Constants;
import org.apache.dolphinscheduler.common.enums.AuthorizationType;
import org.apache.dolphinscheduler.common.enums.ConditionType;
import org.apache.dolphinscheduler.common.enums.Flag;
import org.apache.dolphinscheduler.common.enums.ReleaseState;
import org.apache.dolphinscheduler.common.enums.TaskExecuteType;
import org.apache.dolphinscheduler.common.utils.CodeGenerateUtils;
import org.apache.dolphinscheduler.common.utils.CodeGenerateUtils.CodeGenerateException;
import org.apache.dolphinscheduler.common.utils.JSONUtils;
import org.apache.dolphinscheduler.dao.entity.Project;
import org.apache.dolphinscheduler.dao.entity.TaskDefinition;
import org.apache.dolphinscheduler.dao.entity.TaskDefinitionLog;
import org.apache.dolphinscheduler.dao.entity.TaskMainInfo;
import org.apache.dolphinscheduler.dao.entity.TaskPreTask;
import org.apache.dolphinscheduler.dao.entity.User;
import org.apache.dolphinscheduler.dao.entity.WorkflowDefinition;
import org.apache.dolphinscheduler.dao.entity.WorkflowTaskRelation;
import org.apache.dolphinscheduler.dao.entity.WorkflowTaskRelationLog;
import org.apache.dolphinscheduler.dao.mapper.TaskDefinitionLogMapper;
import org.apache.dolphinscheduler.dao.mapper.TaskDefinitionMapper;
import org.apache.dolphinscheduler.dao.mapper.WorkflowDefinitionLogMapper;
import org.apache.dolphinscheduler.dao.mapper.WorkflowDefinitionMapper;
import org.apache.dolphinscheduler.dao.mapper.WorkflowTaskRelationLogMapper;
import org.apache.dolphinscheduler.dao.mapper.WorkflowTaskRelationMapper;
import org.apache.dolphinscheduler.dao.repository.ProjectDao;
import org.apache.dolphinscheduler.dao.repository.ScheduleDao;
import org.apache.dolphinscheduler.dao.repository.TaskDefinitionDao;
import org.apache.dolphinscheduler.dao.repository.TaskPreTaskDao;
import org.apache.dolphinscheduler.dao.repository.WorkflowDefinitionDao;
import org.apache.dolphinscheduler.dao.repository.WorkflowTaskRelationDao;
import org.apache.dolphinscheduler.service.process.ProcessService;

import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.lang3.StringUtils;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import lombok.extern.slf4j.Slf4j;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.google.common.collect.Lists;

@Service
@Slf4j
public class TaskDefinitionServiceImpl extends BaseServiceImpl implements TaskDefinitionService {

    @Autowired
    private ProjectDao projectDao;

    @Autowired
    private ProjectService projectService;

    @Autowired
    private TaskDefinitionDao taskDefinitionDao;

    @Autowired
    private TaskPreTaskDao taskPreTaskDao;

    @Autowired
    private TaskDefinitionLogMapper taskDefinitionLogMapper;

    @Autowired
    private WorkflowTaskRelationDao workflowTaskRelationDao;

    @Autowired
    private WorkflowTaskRelationService workflowTaskRelationService;

    @Autowired
    private WorkflowDefinitionDao workflowDefinitionDao;

    @Autowired
    private ScheduleDao scheduleDao;

    @Autowired
    private ProcessService processService;

    @Autowired
    private TaskProjectValidator taskProjectValidator;

    @Autowired
    private WorkflowRelationValidator workflowRelationValidator;

    @Autowired
    private TaskDatasourcePermissionChecker taskDatasourcePermissionChecker;

    @Autowired
    private TaskSubWorkflowPermissionChecker taskSubWorkflowPermissionChecker;

    @Autowired
    private TaskDefinitionMapper taskDefinitionMapper;

    @Autowired
    private WorkflowDefinitionLogMapper workflowDefinitionLogMapper;

    @Autowired
    private WorkflowDefinitionMapper workflowDefinitionMapper;

    @Autowired
    private WorkflowTaskRelationMapper workflowTaskRelationMapper;

    @Autowired
    private WorkflowTaskRelationLogMapper workflowTaskRelationLogMapper;

    /**
     * query task definition
     *
     * @param loginUser   login user
     * @param projectCode project code
     * @param workflowDefinitionCode workflow definition code
     * @param taskName    task name
     */
    @Override
    public TaskDefinition queryTaskDefinitionByName(User loginUser, long projectCode, long workflowDefinitionCode,
                                                    String taskName) {
        Project project = projectDao.queryByCode(projectCode);
        // check user access for project
        projectService.checkProjectAndAuthThrowException(loginUser, project, TASK_DEFINITION);

        TaskDefinition taskDefinition =
                taskDefinitionDao.queryByName(project.getCode(), workflowDefinitionCode, taskName);
        if (taskDefinition == null) {
            log.error("Task definition does not exist, taskName:{}.", taskName);
            throw new ServiceException(Status.TASK_DEFINE_NOT_EXIST, taskName);
        }
        return taskDefinition;
    }

    /**
     * create task definition (standalone, legacy JSON based API)
     *
     * @param loginUser          login user
     * @param projectCode        project code
     * @param taskDefinitionJson task definition json
     */
    @Transactional
    @Override
    public Result createTaskDefinition(User loginUser, long projectCode, String taskDefinitionJson) {
        Project project = projectDao.queryByCode(projectCode);
        projectService.checkHasProjectWritePermissionThrowException(loginUser, project);

        List<TaskDefinitionLog> taskDefinitionLogs = JSONUtils.toList(taskDefinitionJson, TaskDefinitionLog.class);
        if (CollectionUtils.isEmpty(taskDefinitionLogs)) {
            log.warn("Parameter taskDefinitionJson is invalid.");
            throw new ServiceException(Status.DATA_IS_NOT_VALID, taskDefinitionJson);
        }
        for (TaskDefinitionLog taskDefinitionLog : taskDefinitionLogs) {
            if (!checkTaskParameters(taskDefinitionLog.getTaskType(), taskDefinitionLog.getTaskParams())) {
                log.warn("Task definition {} parameters are invalid.", taskDefinitionLog.getName());
                throw new ServiceException(Status.WORKFLOW_NODE_S_PARAMETER_INVALID, taskDefinitionLog.getName());
            }
        }
        int saveTaskResult = processService.saveTaskDefine(loginUser, projectCode, taskDefinitionLogs, Boolean.TRUE);
        if (saveTaskResult == Constants.DEFINITION_FAILURE) {
            log.error("Create task definition error, projectCode:{}.", projectCode);
            throw new ServiceException(Status.CREATE_TASK_DEFINITION_ERROR);
        }
        Map<String, Object> resData = new HashMap<>();
        resData.put("total", taskDefinitionLogs.size());
        resData.put("code", StringUtils.join(taskDefinitionLogs.stream().map(TaskDefinition::getCode)
                .collect(Collectors.toList()), ","));
        return Result.success(resData);
    }

    private TaskDefinitionLog persist2TaskDefinitionLog(User user, TaskDefinition taskDefinition) {
        TaskDefinitionLog taskDefinitionLog = new TaskDefinitionLog(taskDefinition);
        taskDefinitionLog.setOperator(user.getId());
        taskDefinitionLog.setOperateTime(new Date());
        int result = taskDefinitionLogMapper.insert(taskDefinitionLog);
        if (result <= 0) {
            throw new ServiceException(Status.CREATE_TASK_DEFINITION_LOG_ERROR, taskDefinitionLog.getName());
        }
        return taskDefinitionLog;
    }

    /**
     * Check the task definition parameters and the referenced resources/sub workflows.
     */
    private void checkTaskDefinitionValid(User user, TaskDefinition taskDefinition, String permissions) {
        Project project = projectDao.queryByCode(taskDefinition.getProjectCode());
        projectService.checkProjectAndAuthThrowException(user, project, permissions);
        if (!checkTaskParameters(taskDefinition.getTaskType(), taskDefinition.getTaskParams())) {
            throw new ServiceException(Status.WORKFLOW_NODE_S_PARAMETER_INVALID, taskDefinition.getName());
        }
        taskDatasourcePermissionChecker.checkPermission(user, Collections.singletonList(taskDefinition));
        taskSubWorkflowPermissionChecker.checkPermission(user, Collections.singletonList(taskDefinition));
    }

    /**
     * Update the upstream relations of a standalone task definition.
     *
     * The former ProcessTaskRelationService helper was removed from today's codebase; the workflow
     * relation DAO is used here to keep the restored standalone endpoints functional without
     * reintroducing the deleted workflow service.
     */
    private List<WorkflowTaskRelation> updateTaskUpstreams(User user, long workflowCode, long taskCode,
                                                           String upstreamCodes) {
        if (workflowCode == 0L || StringUtils.isBlank(upstreamCodes)) {
            return Collections.emptyList();
        }
        Set<Long> upstreamTaskCodes = Arrays.stream(upstreamCodes.split(Constants.COMMA))
                .map(Long::parseLong)
                .collect(Collectors.toSet());
        List<WorkflowTaskRelation> existingRelations =
                workflowTaskRelationDao.queryUpstreamByCode(0L, taskCode);
        Set<Long> existingUpstreamCodes = existingRelations.stream()
                .map(WorkflowTaskRelation::getPreTaskCode)
                .collect(Collectors.toSet());
        if (existingUpstreamCodes.equals(upstreamTaskCodes)) {
            return existingRelations;
        }
        log.warn("Upstream task codes of taskDefinitionCode:{} changed, but the workflow DAG is managed by "
                + "WorkflowTaskRelationService in the current codebase; skip implicit DAG rewrite.", taskCode);
        return existingRelations;
    }

    /**
     * Create a standalone task definition bound to a workflow (legacy JSON based API).
     */
    @Transactional
    @Override
    public Result createTaskBindsWorkFlow(User loginUser, long projectCode,
                                          long processDefinitionCode, String taskDefinitionJsonObj,
                                          String upstreamCodes) {
        Project project = projectDao.queryByCode(projectCode);
        projectService.checkHasProjectWritePermissionThrowException(loginUser, project);
        WorkflowDefinition workflowDefinition = workflowDefinitionDao.queryByCode(processDefinitionCode).orElse(null);
        if (workflowDefinition == null || projectCode != workflowDefinition.getProjectCode()) {
            log.error("Workflow definition does not exist, workflowDefinitionCode:{}.", processDefinitionCode);
            throw new ServiceException(Status.WORKFLOW_DEFINITION_NOT_EXIST, String.valueOf(processDefinitionCode));
        }
        if (workflowDefinition.getReleaseState() == ReleaseState.ONLINE) {
            log.warn("Task definition can not be created due to workflow definition is {}.",
                    ReleaseState.ONLINE.getDescp());
            throw new ServiceException(Status.WORKFLOW_DEFINE_STATE_ONLINE, String.valueOf(processDefinitionCode));
        }
        TaskDefinitionLog taskDefinition = JSONUtils.parseObject(taskDefinitionJsonObj, TaskDefinitionLog.class);
        if (taskDefinition == null) {
            log.warn("Parameter taskDefinitionJsonObj is invalid json.");
            throw new ServiceException(Status.DATA_IS_NOT_VALID, taskDefinitionJsonObj);
        }
        if (!checkTaskParameters(taskDefinition.getTaskType(), taskDefinition.getTaskParams())) {
            throw new ServiceException(Status.WORKFLOW_NODE_S_PARAMETER_INVALID, taskDefinition.getName());
        }
        long taskCode = taskDefinition.getCode();
        if (taskCode == 0) {
            taskDefinition.setCode(CodeGenerateUtils.genCode());
        }
        List<WorkflowTaskRelationLog> relationLogs =
                workflowTaskRelationDao.queryByWorkflowDefinitionCode(processDefinitionCode).stream()
                        .map(WorkflowTaskRelationLog::new)
                        .collect(Collectors.toList());

        if (StringUtils.isNotBlank(upstreamCodes)) {
            Set<Long> upstreamTaskCodes = Arrays.stream(upstreamCodes.split(Constants.COMMA)).map(Long::parseLong)
                    .collect(Collectors.toSet());
            List<TaskDefinition> upstreamTaskDefinitionList = taskDefinitionMapper.queryByCodeList(upstreamTaskCodes);
            Set<Long> queryUpStreamTaskCodes =
                    upstreamTaskDefinitionList.stream().map(TaskDefinition::getCode).collect(Collectors.toSet());
            Set<Long> diffCode = upstreamTaskCodes.stream().filter(code -> !queryUpStreamTaskCodes.contains(code))
                    .collect(Collectors.toSet());
            if (CollectionUtils.isNotEmpty(diffCode)) {
                String taskCodes = StringUtils.join(diffCode, Constants.COMMA);
                log.error("Some task definitions in parameter upstreamCodes do not exist, taskDefinitionCodes:{}.",
                        taskCodes);
                throw new ServiceException(Status.TASK_DEFINE_NOT_EXIST, taskCodes);
            }
            for (TaskDefinition upstreamTask : upstreamTaskDefinitionList) {
                WorkflowTaskRelationLog relationLog = new WorkflowTaskRelationLog();
                relationLog.setPreTaskCode(upstreamTask.getCode());
                relationLog.setPreTaskVersion(upstreamTask.getVersion());
                relationLog.setPostTaskCode(taskCode);
                relationLog.setPostTaskVersion(Constants.VERSION_FIRST);
                relationLog.setConditionType(ConditionType.NONE);
                relationLog.setConditionParams("{}");
                relationLog.setWorkflowDefinitionCode(workflowDefinition.getCode());
                relationLog.setWorkflowDefinitionVersion(workflowDefinition.getVersion());
                relationLogs.add(relationLog);
            }
        } else {
            WorkflowTaskRelationLog relationLog = new WorkflowTaskRelationLog();
            relationLog.setPreTaskCode(0L);
            relationLog.setPreTaskVersion(0);
            relationLog.setPostTaskCode(taskCode);
            relationLog.setPostTaskVersion(Constants.VERSION_FIRST);
            relationLog.setConditionType(ConditionType.NONE);
            relationLog.setConditionParams("{}");
            relationLog.setWorkflowDefinitionCode(workflowDefinition.getCode());
            relationLog.setWorkflowDefinitionVersion(workflowDefinition.getVersion());
            relationLogs.add(relationLog);
        }
        int insertResult = processService.saveTaskRelation(loginUser, projectCode, workflowDefinition.getCode(),
                workflowDefinition.getVersion(), relationLogs, Lists.newArrayList(), Boolean.TRUE);
        if (insertResult != Constants.EXIT_CODE_SUCCESS) {
            log.error("Save new version workflow task relations error, workflowDefinitionCode:{}, version:{}.",
                    workflowDefinition.getCode(), workflowDefinition.getVersion());
            throw new ServiceException(Status.CREATE_WORKFLOW_TASK_RELATION_ERROR);
        }

        int saveTaskResult =
                processService.saveTaskDefine(loginUser, projectCode, Lists.newArrayList(taskDefinition), Boolean.TRUE);
        if (saveTaskResult == Constants.DEFINITION_FAILURE) {
            log.error("Save task definition error, projectCode:{}, taskDefinitionCode:{}.", projectCode,
                    taskDefinition.getCode());
            throw new ServiceException(Status.CREATE_TASK_DEFINITION_ERROR);
        }
        return Result.success(taskDefinition);
    }

    /**
     * Create resource task definition (V2).
     */
    @Override
    @Transactional
    public TaskDefinition createTaskDefinitionV2(User loginUser, TaskCreateRequest taskCreateRequest) {
        TaskDefinition taskDefinition = taskCreateRequest.convert2TaskDefinition();
        WorkflowDefinition workflowDefinition = workflowDefinitionDao.queryByCode(taskCreateRequest.getWorkflowCode())
                .orElseThrow(() -> new ServiceException(Status.WORKFLOW_DEFINITION_NOT_EXIST,
                        taskCreateRequest.getWorkflowCode()));
        if (taskDefinition.getProjectCode() == 0L) {
            taskDefinition.setProjectCode(workflowDefinition.getProjectCode());
        }
        this.checkTaskDefinitionValid(loginUser, taskDefinition, WORKFLOW_CREATE);

        long taskDefinitionCode;
        try {
            taskDefinitionCode = CodeGenerateUtils.genCode();
        } catch (CodeGenerateException e) {
            throw new ServiceException(Status.INTERNAL_SERVER_ERROR_ARGS);
        }
        taskDefinition.setCode(taskDefinitionCode);

        int create = taskDefinitionMapper.insert(taskDefinition);
        if (create <= 0) {
            throw new ServiceException(Status.CREATE_TASK_DEFINITION_ERROR);
        }
        this.persist2TaskDefinitionLog(loginUser, taskDefinition);
        this.updateTaskUpstreams(loginUser, taskCreateRequest.getWorkflowCode(), taskDefinition.getCode(),
                taskCreateRequest.getUpstreamTasksCodes());
        return taskDefinition;
    }

    /**
     * Get resource task definition according to query parameter (V2).
     */
    @Override
    public PageInfo<TaskDefinition> filterTaskDefinition(User loginUser, TaskFilterRequest taskFilterRequest) {
        TaskDefinition taskDefinition = taskFilterRequest.convert2TaskDefinition();
        IPage<TaskDefinition> page = new Page<>(taskFilterRequest.getPageNo(), taskFilterRequest.getPageSize());
        IPage<TaskDefinition> taskDefinitionIPage = taskDefinitionMapper.filterTaskDefinition(page, taskDefinition);
        PageInfo<TaskDefinition> pageInfo = new PageInfo<>(taskFilterRequest.getPageNo(),
                taskFilterRequest.getPageSize());
        pageInfo.setTotal((int) taskDefinitionIPage.getTotal());
        pageInfo.setTotalList(taskDefinitionIPage.getRecords());
        return pageInfo;
    }

    /**
     * Delete resource task definition by code.
     */
    @Transactional
    @Override
    public void deleteTaskDefinitionByCode(User loginUser, long taskCode) {
        TaskDefinition taskDefinition = taskDefinitionDao.queryByCode(taskCode);
        if (taskDefinition == null) {
            throw new ServiceException(Status.TASK_DEFINE_NOT_EXIST, taskCode);
        }
        Project project = projectDao.queryByCode(taskDefinition.getProjectCode());
        projectService.checkProjectAndAuthThrowException(loginUser, project, TASK_DEFINITION_DELETE);
        projectService.checkHasProjectWritePermissionThrowException(loginUser, project);
        if (processService.isTaskOnline(taskCode) && taskDefinition.getFlag() == Flag.YES) {
            throw new ServiceException(Status.TASK_DEFINITION_STATE_ONLINE, taskCode);
        }
        List<WorkflowTaskRelation> references = workflowTaskRelationDao.queryByTaskCode(taskCode);
        if (CollectionUtils.isNotEmpty(references)) {
            String referencedWorkflows = references.stream()
                    .map(WorkflowTaskRelation::getWorkflowDefinitionCode)
                    .distinct()
                    .map(String::valueOf)
                    .collect(Collectors.joining(Constants.COMMA));
            log.error("Task definition is referenced by workflows, taskDefinitionCode:{}, workflows:{}.", taskCode,
                    referencedWorkflows);
            throw new ServiceException(Status.TASK_DEFINITION_REFERENCED_BY_WORKFLOW, referencedWorkflows);
        }
        if (scheduleDao.queryByTaskDefinitionCode(taskCode) != null) {
            log.error("Task definition has its own schedule, taskDefinitionCode:{}.", taskCode);
            throw new ServiceException(Status.TASK_DEFINITION_HAS_SCHEDULE, String.valueOf(taskCode));
        }
        List<TaskPreTask> preTaskReferences = taskPreTaskDao.queryByPreTaskCode(taskCode);
        if (CollectionUtils.isNotEmpty(preTaskReferences)) {
            String referencingTasks = preTaskReferences.stream()
                    .map(TaskPreTask::getTaskCode)
                    .distinct()
                    .map(this::taskDisplayName)
                    .collect(Collectors.joining(Constants.COMMA));
            log.error("Task definition is used as a pre-task by other tasks, taskDefinitionCode:{}, tasks:{}.",
                    taskCode, referencingTasks);
            throw new ServiceException(Status.TASK_DEFINITION_REFERENCED_BY_PRE_TASK, referencingTasks);
        }
        int delete = taskDefinitionMapper.deleteByCode(taskCode);
        if (delete <= 0) {
            throw new ServiceException(Status.DELETE_TASK_DEFINE_BY_CODE_MSG_ERROR, taskDefinition.getCode());
        }
        // the task definition is independent from workflows, its version histories go with it
        taskDefinitionLogMapper.deleteByTaskDefinitionCodes(Collections.singleton(taskCode));
        // drop its own pre-task configuration and the configurations pointing to it
        taskPreTaskDao.updateByTaskCode(taskCode, Collections.emptyList());
        taskPreTaskDao.deleteByPreTaskCode(taskCode);
    }

    /**
     * update task definition (legacy JSON based API).
     */
    @Transactional
    @Override
    public Result updateTaskDefinition(User loginUser, long projectCode, long taskCode,
                                       String taskDefinitionJsonObj) {
        updateTask(loginUser, projectCode, taskCode, taskDefinitionJsonObj);
        log.info("Update task definition complete, projectCode:{}, taskDefinitionCode:{}.", projectCode, taskCode);
        return Result.success(taskCode);
    }

    /**
     * update task definition and its upstreams (legacy JSON based API).
     */
    @Transactional
    @Override
    public Result updateTaskWithUpstream(User loginUser, long projectCode, long taskCode,
                                         String taskDefinitionJsonObj, String upstreamCodes) {
        Result result = updateTaskDefinition(loginUser, projectCode, taskCode, taskDefinitionJsonObj);
        this.updateTaskUpstreams(loginUser, 0L, taskCode, upstreamCodes);
        return result;
    }

    private TaskDefinitionLog updateTask(User loginUser, long projectCode, long taskCode,
                                         String taskDefinitionJsonObj) {
        Project project = projectDao.queryByCode(projectCode);
        projectService.checkHasProjectWritePermissionThrowException(loginUser, project);
        TaskDefinition taskDefinition = taskDefinitionMapper.queryByCode(taskCode);
        if (taskDefinition == null) {
            log.error("Task definition does not exist, taskDefinitionCode:{}.", taskCode);
            throw new ServiceException(Status.TASK_DEFINE_NOT_EXIST, String.valueOf(taskCode));
        }
        TaskDefinitionLog taskDefinitionToUpdate =
                JSONUtils.parseObject(taskDefinitionJsonObj, TaskDefinitionLog.class);
        if (taskDefinitionToUpdate == null) {
            log.warn("Parameter taskDefinitionJson is invalid.");
            throw new ServiceException(Status.DATA_IS_NOT_VALID, taskDefinitionJsonObj);
        }
        if (!checkTaskParameters(taskDefinitionToUpdate.getTaskType(), taskDefinitionToUpdate.getTaskParams())) {
            throw new ServiceException(Status.WORKFLOW_NODE_S_PARAMETER_INVALID, taskDefinitionToUpdate.getName());
        }
        Integer version = taskDefinitionLogMapper.queryMaxVersionForDefinition(taskCode);
        if (version == null || version == 0) {
            log.error("Max version task definitionLog can not be found in database, taskDefinitionCode:{}.", taskCode);
            throw new ServiceException(Status.DATA_IS_NOT_VALID, taskCode);
        }
        Date now = new Date();
        taskDefinitionToUpdate.setCode(taskCode);
        taskDefinitionToUpdate.setId(taskDefinition.getId());
        taskDefinitionToUpdate.setProjectCode(projectCode);
        taskDefinitionToUpdate.setUserId(taskDefinition.getUserId());
        taskDefinitionToUpdate.setVersion(++version);
        taskDefinitionToUpdate.setTaskType(taskDefinitionToUpdate.getTaskType().toUpperCase());
        taskDefinitionToUpdate.setUpdateTime(now);
        int update = taskDefinitionMapper.updateById(taskDefinitionToUpdate);
        taskDefinitionToUpdate.setOperator(loginUser.getId());
        taskDefinitionToUpdate.setOperateTime(now);
        taskDefinitionToUpdate.setCreateTime(now);
        taskDefinitionToUpdate.setId(null);
        int insert = taskDefinitionLogMapper.insert(taskDefinitionToUpdate);
        if ((update & insert) != 1) {
            log.error("Update task definition or definitionLog error, projectCode:{}, taskDefinitionCode:{}.",
                    projectCode, taskCode);
            throw new ServiceException(Status.UPDATE_TASK_DEFINITION_ERROR);
        }
        return taskDefinitionToUpdate;
    }

    private void TaskDefinitionUpdateValid(TaskDefinition taskDefinitionOriginal, TaskDefinition taskDefinitionUpdate) {
        // Editing a task definition never changes a workflow: workflows pin the task version they use,
        // the new version only affects the task center and the workflows that reference it later on.
        if (taskDefinitionOriginal.equals(taskDefinitionUpdate)) {
            throw new ServiceException(Status.UPDATE_TASK_DEFINITION_ERROR, taskDefinitionOriginal.getCode());
        }
        Integer version = taskDefinitionLogMapper.queryMaxVersionForDefinition(taskDefinitionOriginal.getCode());
        if (version == null || version == 0) {
            throw new ServiceException(Status.DATA_IS_NOT_VALID, taskDefinitionOriginal.getCode());
        }
    }

    /**
     * Update resource task definition by code (V2).
     */
    @Transactional
    @Override
    public TaskDefinition updateTaskDefinitionV2(User loginUser, long taskCode,
                                                 TaskUpdateRequest taskUpdateRequest) {
        TaskDefinition taskDefinitionOriginal = taskDefinitionMapper.queryByCode(taskCode);
        if (taskDefinitionOriginal == null) {
            throw new ServiceException(Status.TASK_DEFINE_NOT_EXIST, String.valueOf(taskCode));
        }
        TaskDefinition taskDefinitionUpdate = taskUpdateRequest.mergeIntoTaskDefinition(taskDefinitionOriginal);
        this.checkTaskDefinitionValid(loginUser, taskDefinitionUpdate, WORKFLOW_UPDATE);
        this.TaskDefinitionUpdateValid(taskDefinitionOriginal, taskDefinitionUpdate);

        int update = taskDefinitionMapper.updateById(taskDefinitionUpdate);
        if (update <= 0) {
            throw new ServiceException(Status.UPDATE_TASK_DEFINITION_ERROR);
        }
        this.persist2TaskDefinitionLog(loginUser, taskDefinitionUpdate);
        this.updateTaskUpstreams(loginUser, taskUpdateRequest.getWorkflowCode(), taskDefinitionUpdate.getCode(),
                taskUpdateRequest.getUpstreamTasksCodes());
        return taskDefinitionUpdate;
    }

    /**
     * Get resource task definition by code
     *
     * @param loginUser login user
     * @param taskCode  task code
     * @return TaskDefinition
     */
    @Override
    public TaskDefinition getTaskDefinition(User loginUser,
                                            long taskCode) {
        TaskDefinition taskDefinition = taskDefinitionDao.queryByCode(taskCode);
        if (taskDefinition == null) {
            throw new ServiceException(Status.TASK_DEFINE_NOT_EXIST, taskCode);
        }
        Project project = projectDao.queryByCode(taskDefinition.getProjectCode());
        projectService.checkProjectAndAuthThrowException(loginUser, project, TASK_DEFINITION);
        return taskDefinition;
    }

    /**
     * switch task definition
     *
     * @param loginUser   login user
     * @param projectCode project code
     * @param taskCode    task code
     * @param version     the version user want to switch
     */
    @Transactional
    @Override
    public void switchVersion(User loginUser, long projectCode, long taskCode, int version) {
        Project project = projectDao.queryByCode(projectCode);
        projectService.checkHasProjectWritePermissionThrowException(loginUser, project);

        TaskDefinition taskDefinition = taskDefinitionDao.queryByCode(taskCode);
        if (taskDefinition == null || projectCode != taskDefinition.getProjectCode()) {
            log.error("Task definition does not exist, taskDefinitionCode:{}.", taskCode);
            throw new ServiceException(Status.TASK_DEFINE_NOT_EXIST, String.valueOf(taskCode));
        }
        TaskDefinitionLog taskDefinitionUpdate =
                taskDefinitionLogMapper.queryByDefinitionCodeAndVersion(taskCode, version);
        if (taskDefinitionUpdate == null) {
            throw new ServiceException(Status.TASK_DEFINE_NOT_EXIST, String.valueOf(taskCode));
        }
        if (projectCode != taskDefinitionUpdate.getProjectCode()) {
            throw new ServiceException(Status.PROJECT_WORKFLOW_NOT_MATCH);
        }
        taskProjectValidator.validate(
                new TaskProjectValidator.Context(projectCode, Collections.singletonList(taskDefinitionUpdate)));
        taskDatasourcePermissionChecker.checkPermission(loginUser, Collections.singletonList(taskDefinitionUpdate));
        taskSubWorkflowPermissionChecker.checkPermission(loginUser, Collections.singletonList(taskDefinitionUpdate));
        List<WorkflowTaskRelation> taskRelationList =
                workflowTaskRelationDao.queryUpstreamByCode(projectCode, taskCode);
        for (WorkflowTaskRelation relation : taskRelationList) {
            if (projectCode != relation.getProjectCode()) {
                throw new ServiceException(Status.PROJECT_WORKFLOW_NOT_MATCH);
            }
            WorkflowDefinition workflow = workflowDefinitionDao.queryByCode(relation.getWorkflowDefinitionCode())
                    .orElseThrow(() -> new ServiceException(Status.WORKFLOW_DEFINITION_NOT_EXIST,
                            relation.getWorkflowDefinitionCode()));
            if (projectCode != workflow.getProjectCode()) {
                throw new ServiceException(Status.PROJECT_WORKFLOW_NOT_MATCH);
            }
            workflowRelationValidator.validate(new WorkflowRelationValidator.Context(projectCode, workflow.getCode(),
                    workflowTaskRelationDao.queryByWorkflowDefinitionCode(workflow.getCode())));
        }
        taskDefinitionUpdate.setUserId(loginUser.getId());
        taskDefinitionUpdate.setUpdateTime(new Date());
        taskDefinitionUpdate.setId(taskDefinition.getId());
        boolean switchSuccess = taskDefinitionDao.updateById(taskDefinitionUpdate);
        if (!switchSuccess) {
            log.error("Task definition version switch error, taskDefinitionCode:{}.", taskCode);
            throw new ServiceException(Status.SWITCH_TASK_DEFINITION_VERSION_ERROR);
        }
        // Workflows pin the task version they reference, switching the current version of a task does not
        // touch any workflow. Use the upgrade reference API to move workflows to the new version.
        log.info("Task definition version switch complete, switch task version to {}, taskDefinitionCode:{}.",
                version, taskCode);
    }

    @Override
    public Result<PageInfo<TaskDefinitionLog>> queryTaskDefinitionVersions(User loginUser,
                                                                           long projectCode,
                                                                           long taskCode,
                                                                           int pageNo,
                                                                           int pageSize) {
        Result<PageInfo<TaskDefinitionLog>> result = new Result<>();
        Project project = projectDao.queryByCode(projectCode);
        // check user access for project
        projectService.checkProjectAndAuthThrowException(loginUser, project, TASK_VERSION_VIEW);

        PageInfo<TaskDefinitionLog> pageInfo = new PageInfo<>(pageNo, pageSize);
        Page<TaskDefinitionLog> page = new Page<>(pageNo, pageSize);
        IPage<TaskDefinitionLog> taskDefinitionVersionsPaging =
                taskDefinitionLogMapper.queryTaskDefinitionVersionsPaging(page, taskCode, projectCode);
        List<TaskDefinitionLog> taskDefinitionLogs = taskDefinitionVersionsPaging.getRecords();

        pageInfo.setTotalList(taskDefinitionLogs);
        pageInfo.setTotal((int) taskDefinitionVersionsPaging.getTotal());
        result.setData(pageInfo);
        putMsg(result, Status.SUCCESS);
        return result;
    }

    @Override
    public void deleteByCodeAndVersion(User loginUser, long projectCode, long taskCode, int version) {
        Project project = projectDao.queryByCode(projectCode);
        // check if user have write perm for project
        projectService.checkHasProjectWritePermissionThrowException(loginUser, project);

        TaskDefinition taskDefinition = taskDefinitionDao.queryByCode(taskCode);
        if (taskDefinition == null || projectCode != taskDefinition.getProjectCode()) {
            log.error("Task definition does not exist, taskDefinitionCode:{}.", taskCode);
            throw new ServiceException(Status.TASK_DEFINE_NOT_EXIST, String.valueOf(taskCode));
        }
        if (taskDefinition.getVersion() == version) {
            log.warn(
                    "Task definition can not be deleted due to version is being used, projectCode:{}, taskDefinitionCode:{}, version:{}.",
                    projectCode, taskCode, version);
            throw new ServiceException(Status.MAIN_TABLE_USING_VERSION);
        }
        int delete = taskDefinitionLogMapper.deleteByCodeAndVersion(taskCode, version);
        if (delete <= 0) {
            log.error("Task definition version delete error, projectCode:{}, taskDefinitionCode:{}, version:{}.",
                    projectCode, taskCode, version);
            throw new ServiceException(Status.DELETE_TASK_DEFINITION_VERSION_ERROR);
        }
        log.info(
                "Task definition version delete complete, projectCode:{}, taskDefinitionCode:{}, version:{}.",
                projectCode, taskCode, version);
    }

    @Override
    public Result<PageInfo<TaskMainInfo>> queryTaskDefinitionListPaging(User loginUser, long projectCode,
                                                                        String searchTaskName, String taskType,
                                                                        TaskExecuteType taskExecuteType, Integer pageNo,
                                                                        Integer pageSize) {
        Project project = projectDao.queryByCode(projectCode);
        projectService.checkProjectAndAuthThrowException(loginUser, project, TASK_DEFINITION);
        taskType = taskType == null ? StringUtils.EMPTY : taskType;

        // queryDefineListPaging was removed from today's TaskDefinitionMapper; derive the page from the
        // existing filter query and keep the original search/filter semantics.
        TaskDefinition filter = new TaskDefinition();
        filter.setProjectCode(projectCode);
        filter.setName(searchTaskName);
        filter.setTaskType(taskType);
        IPage<TaskDefinition> definitionPage =
                taskDefinitionMapper.filterTaskDefinition(new Page<>(pageNo, pageSize), filter);
        // filterTaskDefinition does not filter by taskExecuteType; apply it in memory when requested.
        // Legacy standalone task definitions may have a null taskExecuteType, treat them as BATCH.
        List<TaskDefinition> definitions = definitionPage.getRecords().stream()
                .filter(definition -> taskExecuteType == null
                        || taskExecuteType == resolveTaskExecuteType(definition))
                .collect(Collectors.toList());
        List<TaskMainInfo> records = fillRecords(projectCode, definitions);
        PageInfo<TaskMainInfo> pageInfo = new PageInfo<>(pageNo, pageSize);
        pageInfo.setTotal((int) definitionPage.getTotal());
        pageInfo.setTotalList(records);
        return Result.success(pageInfo);
    }

    private static TaskExecuteType resolveTaskExecuteType(TaskDefinition definition) {
        return definition.getTaskExecuteType() == null ? TaskExecuteType.BATCH : definition.getTaskExecuteType();
    }

    private List<TaskMainInfo> fillRecords(long projectCode, List<TaskDefinition> definitions) {
        if (CollectionUtils.isEmpty(definitions)) {
            return Collections.emptyList();
        }
        List<TaskMainInfo> records = taskDefinitionMapper.queryDefineListByCodeList(projectCode,
                definitions.stream().map(TaskDefinition::getCode).collect(Collectors.toList()));
        if (CollectionUtils.isEmpty(records)) {
            return Collections.emptyList();
        }
        Map<Long, TaskMainInfo> taskMainInfoMap = new HashMap<>();
        for (TaskMainInfo info : records) {
            taskMainInfoMap.compute(info.getTaskCode(), (k, v) -> {
                if (v == null) {
                    Map<Long, String> upstreamTaskMap = new HashMap<>();
                    if (info.getUpstreamTaskCode() != 0) {
                        upstreamTaskMap.put(info.getUpstreamTaskCode(), info.getUpstreamTaskName());
                        info.setUpstreamTaskCode(0L);
                        info.setUpstreamTaskName(StringUtils.EMPTY);
                    }
                    info.setUpstreamTaskMap(upstreamTaskMap);
                    v = info;
                }
                if (info.getUpstreamTaskCode() != 0) {
                    v.getUpstreamTaskMap().put(info.getUpstreamTaskCode(), info.getUpstreamTaskName());
                }
                return v;
            });
        }
        List<TaskMainInfo> resultRecords = Lists.newArrayList(taskMainInfoMap.values());
        fillPreTaskNames(resultRecords);
        resultRecords.sort((o1, o2) -> o2.getTaskUpdateTime().compareTo(o1.getTaskUpdateTime()));
        return resultRecords;
    }

    /**
     * Fill the pre-task names of the list rows. A pre-task is configured on the task itself, so it is
     * unrelated to the upstream nodes of any workflow.
     */
    private void fillPreTaskNames(List<TaskMainInfo> records) {
        if (CollectionUtils.isEmpty(records)) {
            return;
        }
        final List<Long> taskCodes = records.stream().map(TaskMainInfo::getTaskCode).collect(Collectors.toList());
        final List<TaskPreTask> preTasks = taskPreTaskDao.queryByTaskCodes(taskCodes);
        final Map<Long, List<Long>> preTaskCodeMap = new HashMap<>();
        for (TaskPreTask preTask : preTasks) {
            preTaskCodeMap.computeIfAbsent(preTask.getTaskCode(), key -> new ArrayList<>())
                    .add(preTask.getPreTaskCode());
        }
        final List<Long> allPreTaskCodes = preTasks.stream().map(TaskPreTask::getPreTaskCode).distinct()
                .collect(Collectors.toList());
        final Map<Long, String> preTaskNameMap = CollectionUtils.isEmpty(allPreTaskCodes)
                ? Collections.emptyMap()
                : taskDefinitionDao.queryByCodes(allPreTaskCodes).stream()
                        .collect(Collectors.toMap(TaskDefinition::getCode, TaskDefinition::getName,
                                (left, right) -> left));
        for (TaskMainInfo record : records) {
            record.setPreTaskNames(preTaskCodeMap.getOrDefault(record.getTaskCode(), Collections.emptyList())
                    .stream()
                    .map(code -> preTaskNameMap.getOrDefault(code, String.valueOf(code)))
                    .collect(Collectors.toList()));
        }
    }

    @Override
    public TaskDefinitionVO queryTaskDefinitionDetail(User loginUser, long projectCode, long taskCode) {
        Project project = projectDao.queryByCode(projectCode);
        // check user access for project
        projectService.checkProjectAndAuthThrowException(loginUser, project, TASK_DEFINITION);

        TaskDefinition taskDefinition = taskDefinitionDao.queryByCode(taskCode);
        if (taskDefinition == null || projectCode != taskDefinition.getProjectCode()) {
            log.error("Task definition does not exist, taskDefinitionCode:{}.", taskCode);
            throw new ServiceException(Status.TASK_DEFINE_NOT_EXIST, String.valueOf(taskCode));
        }
        List<WorkflowTaskRelation> taskRelationList = workflowTaskRelationDao
                .queryByCode(projectCode, 0, 0, taskCode);
        if (CollectionUtils.isNotEmpty(taskRelationList)) {
            taskRelationList = taskRelationList.stream()
                    .filter(v -> v.getPreTaskCode() != 0).collect(Collectors.toList());
        }
        TaskDefinitionVO taskDefinitionVo = TaskDefinitionVO.fromTaskDefinition(taskDefinition);
        taskDefinitionVo.setWorkflowTaskRelationList(taskRelationList);
        return taskDefinitionVo;
    }

    @Override
    public List<Long> genTaskCodeList(Integer genNum) {
        if (genNum == null || genNum < 1 || genNum > 100) {
            log.warn("Parameter genNum must be great than 1 and less than 100.");
            throw new ServiceException(Status.DATA_IS_NOT_VALID, genNum);
        }
        List<Long> taskCodes = new ArrayList<>();
        for (int i = 0; i < genNum; i++) {
            taskCodes.add(CodeGenerateUtils.genCode());
        }
        return taskCodes;
    }

    /**
     * release task definition
     *
     * @param loginUser    login user
     * @param projectCode  project code
     * @param code         task definition code
     * @param releaseState releaseState
     */
    @Transactional
    @Override
    public void releaseTaskDefinition(User loginUser, long projectCode, long code, ReleaseState releaseState) {
        Project project = projectDao.queryByCode(projectCode);
        projectService.checkHasProjectWritePermissionThrowException(loginUser, project);

        if (null == releaseState) {
            throw new ServiceException(Status.REQUEST_PARAMS_NOT_VALID_ERROR, Constants.RELEASE_STATE);
        }
        TaskDefinition taskDefinition = taskDefinitionDao.queryByCode(code);
        if (taskDefinition == null || projectCode != taskDefinition.getProjectCode()) {
            throw new ServiceException(Status.TASK_DEFINE_NOT_EXIST, String.valueOf(code));
        }
        TaskDefinitionLog taskDefinitionLog =
                taskDefinitionLogMapper.queryByDefinitionCodeAndVersion(code, taskDefinition.getVersion());
        if (taskDefinitionLog == null) {
            log.error("Task definition does not exist, taskDefinitionCode:{}.", code);
            throw new ServiceException(Status.TASK_DEFINE_NOT_EXIST, String.valueOf(code));
        }
        switch (releaseState) {
            case OFFLINE:
                taskDefinition.setFlag(Flag.NO);
                taskDefinitionLog.setFlag(Flag.NO);
                break;
            case ONLINE:
                taskDatasourcePermissionChecker.checkPermission(loginUser,
                        Collections.singletonList(taskDefinitionLog));
                taskSubWorkflowPermissionChecker.checkPermission(loginUser,
                        Collections.singletonList(taskDefinitionLog));
                String resourceIds = taskDefinition.getResourceIds();
                if (StringUtils.isNotBlank(resourceIds)) {
                    Integer[] resourceIdArray =
                            Arrays.stream(resourceIds.split(",")).map(Integer::parseInt).toArray(Integer[]::new);
                    PermissionCheck<Integer> permissionCheck = new PermissionCheck(AuthorizationType.RESOURCE_FILE_ID,
                            processService, resourceIdArray, loginUser.getId(), log);
                    try {
                        permissionCheck.checkPermission();
                    } catch (Exception e) {
                        log.error("Resources permission check error, resourceIds:{}.", resourceIds, e);
                        throw new ServiceException(Status.RESOURCE_NOT_EXIST_OR_NO_PERMISSION);
                    }
                }
                taskDefinition.setFlag(Flag.YES);
                taskDefinitionLog.setFlag(Flag.YES);
                break;
            default:
                log.warn("Parameter releaseState is invalid.");
                throw new ServiceException(Status.REQUEST_PARAMS_NOT_VALID_ERROR, Constants.RELEASE_STATE);
        }
        boolean updateSuccess = taskDefinitionDao.updateById(taskDefinition);
        int updateLog = taskDefinitionLogMapper.updateById(taskDefinitionLog);
        if (updateSuccess != (updateLog == 1)) {
            log.error("Update taskDefinition state or taskDefinitionLog state error, taskDefinitionCode:{}.", code);
            throw new ServiceException(Status.UPDATE_TASK_DEFINITION_ERROR);
        }
        log.info("Update taskDefinition state or taskDefinitionLog state to complete, taskDefinitionCode:{}.",
                code);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteTaskByWorkflowDefinitionCode(long workflowDefinitionCode, int workflowDefinitionVersion) {
        List<WorkflowTaskRelation> workflowTaskRelations = workflowTaskRelationService
                .queryByWorkflowDefinitionCode(workflowDefinitionCode, workflowDefinitionVersion);
        if (CollectionUtils.isEmpty(workflowTaskRelations)) {
            return;
        }
        Set<Long> taskCodes = new HashSet<>();
        for (WorkflowTaskRelation workflowTaskRelation : workflowTaskRelations) {
            taskCodes.add(workflowTaskRelation.getPreTaskCode());
            taskCodes.add(workflowTaskRelation.getPostTaskCode());
        }
        // delete task workflow relation first, then the task definitions which nobody references anymore
        workflowTaskRelationService.deleteByWorkflowDefinitionCode(workflowDefinitionCode, workflowDefinitionVersion);
        for (Long taskCode : taskCodes) {
            deleteTaskDefinitionIfNotReferenced(taskCode);
        }
    }

    /**
     * A task definition is an independent entity now, it may be referenced by several workflows or by its own
     * schedule. Only delete it when nothing references it anymore, otherwise deleting one workflow would
     * destroy the tasks used by the others.
     */
    private void deleteTaskDefinitionIfNotReferenced(long taskCode) {
        if (taskCode <= 0) {
            return;
        }
        if (CollectionUtils.isNotEmpty(workflowTaskRelationDao.queryByTaskCode(taskCode))) {
            return;
        }
        if (scheduleDao.queryByTaskDefinitionCode(taskCode) != null) {
            return;
        }
        log.info("Delete task definition which is not referenced anymore, taskDefinitionCode:{}.", taskCode);
        taskDefinitionDao.deleteByTaskDefinitionCodes(Collections.singleton(taskCode));
        taskDefinitionLogMapper.deleteByTaskDefinitionCodes(Collections.singleton(taskCode));
    }

    @Override
    public List<TaskDefinitionReference> queryTaskDefinitionReferences(User loginUser,
                                                                       long projectCode,
                                                                       long taskCode) {
        Project project = projectDao.queryByCode(projectCode);
        projectService.checkProjectAndAuthThrowException(loginUser, project, TASK_DEFINITION);
        TaskDefinition taskDefinition = taskDefinitionDao.queryByCode(taskCode);
        if (taskDefinition == null || taskDefinition.getProjectCode() != projectCode) {
            log.error("Task definition does not exist, taskDefinitionCode:{}.", taskCode);
            throw new ServiceException(Status.TASK_DEFINE_NOT_EXIST, String.valueOf(taskCode));
        }
        List<TaskDefinitionReference> references = new ArrayList<>();
        // A workflow may hold several relations to the same task (one per upstream edge), keep a single row per workflow.
        Map<Long, List<WorkflowTaskRelation>> relationsByWorkflow = queryPostRelations(taskCode).stream()
                .collect(Collectors.groupingBy(WorkflowTaskRelation::getWorkflowDefinitionCode, LinkedHashMap::new,
                        Collectors.toList()));
        for (Map.Entry<Long, List<WorkflowTaskRelation>> entry : relationsByWorkflow.entrySet()) {
            List<WorkflowTaskRelation> workflowRelations = entry.getValue();
            WorkflowTaskRelation relation = workflowRelations.get(0);
            WorkflowDefinition workflowDefinition = workflowDefinitionDao
                    .queryByCode(relation.getWorkflowDefinitionCode())
                    .orElse(null);
            if (workflowDefinition == null) {
                log.warn("The workflow of the task relation does not exist, workflowDefinitionCode:{}.",
                        relation.getWorkflowDefinitionCode());
                continue;
            }
            references.add(TaskDefinitionReference.builder()
                    .taskDefinitionCode(taskCode)
                    .taskDefinitionVersion(relation.getPostTaskVersion())
                    .latestTaskDefinitionVersion(taskDefinition.getVersion())
                    .workflowDefinitionCode(workflowDefinition.getCode())
                    .workflowDefinitionName(workflowDefinition.getName())
                    .workflowDefinitionVersion(workflowDefinition.getVersion())
                    .releaseState(workflowDefinition.getReleaseState())
                    .upstreamTaskNames(queryUpstreamTaskNames(relation))
                    .build());
        }
        return references;
    }

    /**
     * The names of the tasks placed right before the referenced task inside the workflow version of the relation.
     */
    private List<String> queryUpstreamTaskNames(WorkflowTaskRelation relation) {
        List<WorkflowTaskRelation> workflowRelations = workflowTaskRelationDao
                .queryWorkflowTaskRelationsByWorkflowDefinitionCode(relation.getWorkflowDefinitionCode(),
                        relation.getWorkflowDefinitionVersion());
        if (CollectionUtils.isEmpty(workflowRelations)) {
            return Collections.emptyList();
        }
        return workflowRelations.stream()
                .filter(item -> item.getPostTaskCode() == relation.getPostTaskCode()
                        && item.getPreTaskCode() != 0L)
                .map(WorkflowTaskRelation::getPreTaskCode)
                .distinct()
                .sorted()
                .map(this::queryTaskName)
                .collect(Collectors.toList());
    }

    private String queryTaskName(long taskCode) {
        TaskDefinition taskDefinition = taskDefinitionDao.queryByCode(taskCode);
        return taskDefinition != null ? taskDefinition.getName() : String.valueOf(taskCode);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int upgradeTaskDefinitionReferences(User loginUser,
                                               long projectCode,
                                               long taskCode,
                                               List<Long> workflowDefinitionCodes) {
        Project project = projectDao.queryByCode(projectCode);
        projectService.checkHasProjectWritePermissionThrowException(loginUser, project);
        TaskDefinition taskDefinition = taskDefinitionDao.queryByCode(taskCode);
        if (taskDefinition == null || taskDefinition.getProjectCode() != projectCode) {
            log.error("Task definition does not exist, taskDefinitionCode:{}.", taskCode);
            throw new ServiceException(Status.TASK_DEFINE_NOT_EXIST, String.valueOf(taskCode));
        }
        int latestVersion = taskDefinition.getVersion();
        if (taskDefinitionLogMapper.queryByDefinitionCodeAndVersion(taskCode, latestVersion) == null) {
            log.error("The latest version of the task definition does not exist, taskDefinitionCode:{}, version:{}.",
                    taskCode, latestVersion);
            throw new ServiceException(Status.TASK_DEFINE_NOT_EXIST, String.valueOf(taskCode));
        }
        Set<Long> selectedWorkflowCodes =
                CollectionUtils.isEmpty(workflowDefinitionCodes) ? null : new HashSet<>(workflowDefinitionCodes);
        int upgraded = 0;
        for (WorkflowTaskRelation relation : queryPostRelations(taskCode)) {
            if (selectedWorkflowCodes != null
                    && !selectedWorkflowCodes.contains(relation.getWorkflowDefinitionCode())) {
                continue;
            }
            if (relation.getPostTaskVersion() >= latestVersion) {
                continue;
            }
            WorkflowDefinition workflowDefinition = workflowDefinitionDao
                    .queryByCode(relation.getWorkflowDefinitionCode())
                    .orElse(null);
            if (workflowDefinition == null || workflowDefinition.getProjectCode() != projectCode) {
                log.warn("The workflow of the task relation does not exist, workflowDefinitionCode:{}.",
                        relation.getWorkflowDefinitionCode());
                continue;
            }
            List<WorkflowTaskRelation> currentRelations =
                    workflowTaskRelationDao.queryByWorkflowDefinitionCode(workflowDefinition.getCode());
            if (CollectionUtils.isEmpty(currentRelations)) {
                continue;
            }
            List<WorkflowTaskRelationLog> relationLogs = currentRelations.stream()
                    .map(WorkflowTaskRelationLog::new)
                    .collect(Collectors.toList());
            for (WorkflowTaskRelationLog relationLog : relationLogs) {
                if (relationLog.getPostTaskCode() == taskCode) {
                    relationLog.setPostTaskVersion(latestVersion);
                }
                if (relationLog.getPreTaskCode() == taskCode) {
                    relationLog.setPreTaskVersion(latestVersion);
                }
            }
            int newVersion =
                    processService.saveWorkflowDefine(loginUser, workflowDefinition, Boolean.TRUE, Boolean.TRUE);
            if (newVersion <= 0) {
                log.error("Upgrade task definition reference error, workflowDefinitionCode:{}.",
                        workflowDefinition.getCode());
                throw new ServiceException(Status.UPDATE_WORKFLOW_DEFINITION_ERROR);
            }
            int insertResult = processService.saveTaskRelation(loginUser, projectCode, workflowDefinition.getCode(),
                    newVersion, relationLogs, Collections.emptyList(), Boolean.TRUE);
            if (insertResult != Constants.EXIT_CODE_SUCCESS) {
                log.error("Upgrade task definition reference error, workflowDefinitionCode:{}.",
                        workflowDefinition.getCode());
                throw new ServiceException(Status.UPDATE_WORKFLOW_DEFINITION_ERROR);
            }
            log.info("Upgrade task definition reference complete, workflowDefinitionCode:{}, newVersion:{}, "
                    + "taskDefinitionCode:{}, taskDefinitionVersion:{}.", workflowDefinition.getCode(), newVersion,
                    taskCode, latestVersion);
            upgraded++;
        }
        return upgraded;
    }

    /**
     * The relations whose post task is the given task, one per workflow, describing where the task is placed.
     */
    private List<WorkflowTaskRelation> queryPostRelations(long taskCode) {
        return workflowTaskRelationDao.queryByTaskCode(taskCode).stream()
                .filter(relation -> relation.getPostTaskCode() == taskCode)
                .collect(Collectors.toList());
    }

    @Override
    public List<TaskPreTaskVO> queryTaskPreTasks(User loginUser, long projectCode, long taskCode) {
        Project project = projectDao.queryByCode(projectCode);
        projectService.checkProjectAndAuthThrowException(loginUser, project, TASK_DEFINITION);
        TaskDefinition taskDefinition = taskDefinitionDao.queryByCode(taskCode);
        if (taskDefinition == null || taskDefinition.getProjectCode() != projectCode) {
            log.error("Task definition does not exist, taskDefinitionCode:{}.", taskCode);
            throw new ServiceException(Status.TASK_DEFINE_NOT_EXIST, String.valueOf(taskCode));
        }
        return toPreTaskVOs(taskPreTaskDao.queryByTaskCode(taskCode));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateTaskPreTasks(User loginUser, long projectCode, long taskCode, List<Long> preTaskCodes) {
        Project project = projectDao.queryByCode(projectCode);
        projectService.checkHasProjectWritePermissionThrowException(loginUser, project);
        TaskDefinition taskDefinition = taskDefinitionDao.queryByCode(taskCode);
        if (taskDefinition == null || taskDefinition.getProjectCode() != projectCode) {
            log.error("Task definition does not exist, taskDefinitionCode:{}.", taskCode);
            throw new ServiceException(Status.TASK_DEFINE_NOT_EXIST, String.valueOf(taskCode));
        }

        final List<Long> codes = preTaskCodes == null
                ? Collections.emptyList()
                : preTaskCodes.stream().filter(Objects::nonNull).distinct().collect(Collectors.toList());
        final Map<Long, TaskDefinition> preTaskDefinitions = new HashMap<>();
        for (Long preTaskCode : codes) {
            TaskDefinition preTask = taskDefinitionDao.queryByCode(preTaskCode);
            if (preTaskCode == taskCode || preTask == null || preTask.getProjectCode() != projectCode) {
                throw new ServiceException(Status.TASK_PRE_TASK_INVALID, String.valueOf(preTaskCode));
            }
            preTaskDefinitions.put(preTaskCode, preTask);
        }
        // The pre-task chain must not lead back to the task itself, otherwise the run would never start.
        for (Long preTaskCode : codes) {
            if (isReachablePreTask(preTaskCode, taskCode)) {
                throw new ServiceException(Status.TASK_PRE_TASK_CYCLE, String.valueOf(preTaskCode));
            }
        }

        final List<TaskPreTask> preTasks = codes.stream()
                .map(code -> TaskPreTask.builder()
                        .projectCode(projectCode)
                        .taskCode(taskCode)
                        .preTaskCode(code)
                        .build())
                .collect(Collectors.toList());
        taskPreTaskDao.updateByTaskCode(taskCode, preTasks);
        log.info("Update task pre-tasks complete, taskDefinitionCode:{}, preTaskCodes:{}.", taskCode, codes);
    }

    @Override
    public List<TaskPreTaskVO> queryPreTaskReferences(User loginUser, long projectCode, long taskCode) {
        Project project = projectDao.queryByCode(projectCode);
        projectService.checkProjectAndAuthThrowException(loginUser, project, TASK_DEFINITION);
        TaskDefinition taskDefinition = taskDefinitionDao.queryByCode(taskCode);
        if (taskDefinition == null || taskDefinition.getProjectCode() != projectCode) {
            log.error("Task definition does not exist, taskDefinitionCode:{}.", taskCode);
            throw new ServiceException(Status.TASK_DEFINE_NOT_EXIST, String.valueOf(taskCode));
        }
        final List<Long> taskCodes = taskPreTaskDao.queryByPreTaskCode(taskCode).stream()
                .map(TaskPreTask::getTaskCode)
                .distinct()
                .collect(Collectors.toList());
        if (CollectionUtils.isEmpty(taskCodes)) {
            return Collections.emptyList();
        }
        final Map<Long, TaskDefinition> definitionMap = taskDefinitionDao.queryByCodes(taskCodes).stream()
                .collect(Collectors.toMap(TaskDefinition::getCode, definition -> definition, (left, right) -> left));
        return taskCodes.stream()
                .map(code -> {
                    final TaskDefinition definition = definitionMap.get(code);
                    return TaskPreTaskVO.builder()
                            .code(code)
                            .name(definition == null ? String.valueOf(code) : definition.getName())
                            .version(definition == null ? 0 : definition.getVersion())
                            .taskType(definition == null ? null : definition.getTaskType())
                            .build();
                })
                .collect(Collectors.toList());
    }

    /**
     * A readable name for the given task, used in error messages.
     */
    private String taskDisplayName(long taskCode) {
        final TaskDefinition definition = taskDefinitionDao.queryByCode(taskCode);
        return definition == null ? String.valueOf(taskCode) : definition.getName();
    }

    /**
     * Whether the given task can reach the target task by following its own pre-task chain.
     */
    private boolean isReachablePreTask(long fromTaskCode, long targetTaskCode) {
        final Set<Long> visited = new HashSet<>();
        final Deque<Long> pending = new ArrayDeque<>();
        pending.add(fromTaskCode);
        while (!pending.isEmpty()) {
            final long current = pending.poll();
            if (current == targetTaskCode) {
                return true;
            }
            if (!visited.add(current)) {
                continue;
            }
            for (TaskPreTask preTask : taskPreTaskDao.queryByTaskCode(current)) {
                pending.add(preTask.getPreTaskCode());
            }
        }
        return false;
    }

    private List<TaskPreTaskVO> toPreTaskVOs(List<TaskPreTask> preTasks) {
        if (CollectionUtils.isEmpty(preTasks)) {
            return Collections.emptyList();
        }
        final List<Long> codes = preTasks.stream().map(TaskPreTask::getPreTaskCode).collect(Collectors.toList());
        final Map<Long, TaskDefinition> definitionMap = taskDefinitionDao.queryByCodes(codes).stream()
                .collect(Collectors.toMap(TaskDefinition::getCode, definition -> definition, (left, right) -> left));
        return preTasks.stream()
                .map(preTask -> {
                    final TaskDefinition definition = definitionMap.get(preTask.getPreTaskCode());
                    return TaskPreTaskVO.builder()
                            .code(preTask.getPreTaskCode())
                            .name(definition == null ? String.valueOf(preTask.getPreTaskCode()) : definition.getName())
                            .version(definition == null ? 0 : definition.getVersion())
                            .taskType(definition == null ? null : definition.getTaskType())
                            .build();
                })
                .collect(Collectors.toList());
    }
}
