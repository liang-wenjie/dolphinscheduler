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

import { axios } from '@/service/service'
import {
  ProjectCodeReq,
  CodeReq,
  ListReq,
  ScheduleReq,
  WorkerGroupIdReq,
  CreateScheduleReq,
  CreateTaskScheduleReq,
  WorkflowDefinitionCodeReq
} from './types'

export function queryScheduleListPaging(
  params: ListReq & WorkflowDefinitionCodeReq,
  projectCode: number
): any {
  return axios({
    url: `/projects/${projectCode}/schedules`,
    method: 'get',
    params
  })
}

export function createSchedule(
  data: CreateScheduleReq & WorkerGroupIdReq,
  projectCode: number
): any {
  return axios({
    url: `/projects/${projectCode}/schedules`,
    method: 'post',
    data
  })
}

/**
 * Create a cron schedule for a standalone task definition.
 */
export function createTaskSchedule(
  projectCode: number,
  taskCode: number,
  data: CreateTaskScheduleReq
): any {
  return axios({
    url: `/projects/${projectCode}/schedules/task-definition/${taskCode}`,
    method: 'post',
    params: data
  })
}

/**
 * Query only the schedules bound to standalone task definitions.
 */
export function queryTaskSchedules(projectCode: number): any {
  return axios.request<unknown, any[]>({
    url: `/projects/${projectCode}/schedules/task-definition`,
    method: 'get'
  })
}

/**
 * Update the cron schedule bound to a standalone task definition.
 */
export function updateTaskSchedule(
  projectCode: number,
  id: number,
  data: CreateTaskScheduleReq
): any {
  return axios({
    url: `/projects/${projectCode}/schedules/task-definition/${id}`,
    method: 'put',
    params: data
  })
}

/**
 * Online the cron schedule bound to a standalone task definition.
 */
export function onlineTaskSchedule(projectCode: number, id: number): any {
  return axios({
    url: `/projects/${projectCode}/schedules/task-definition/${id}/online`,
    method: 'post'
  })
}

/**
 * Offline the cron schedule bound to a standalone task definition.
 */
export function offlineTaskSchedule(projectCode: number, id: number): any {
  return axios({
    url: `/projects/${projectCode}/schedules/task-definition/${id}/offline`,
    method: 'post'
  })
}

/**
 * Delete the cron schedule bound to a standalone task definition.
 */
export function deleteTaskSchedule(projectCode: number, id: number): any {
  return axios({
    url: `/projects/${projectCode}/schedules/task-definition/${id}`,
    method: 'delete'
  })
}

export function queryScheduleList(projectCode: ProjectCodeReq): any {
  return axios({
    url: `/projects/${projectCode}/schedules/list`,
    method: 'post'
  })
}

export function previewSchedule(data: ScheduleReq, projectCode: number): any {
  return axios({
    url: `/projects/${projectCode}/schedules/preview`,
    method: 'post',
    data
  })
}

export function updateScheduleByWorkflowDefinitionCode(
  data: CreateScheduleReq,
  projectCode: ProjectCodeReq,
  code: CodeReq
): any {
  return axios({
    url: `/projects/${projectCode}/schedules/update/${code}`,
    method: 'put',
    data
  })
}

export function updateSchedule(
  data: CreateScheduleReq,
  projectCode: number,
  id: number
): any {
  return axios({
    url: `/projects/${projectCode}/schedules/${id}`,
    method: 'put',
    data
  })
}

export function deleteScheduleById(
  scheduleId: number,
  projectCode: number
): any {
  return axios({
    url: `/projects/${projectCode}/schedules/${scheduleId}`,
    method: 'delete',
    params: { scheduleId }
  })
}

export function offline(projectCode: number, id: number): any {
  return axios({
    url: `/projects/${projectCode}/schedules/${id}/offline`,
    method: 'post'
  })
}

export function online(projectCode: number, id: number): any {
  return axios({
    url: `/projects/${projectCode}/schedules/${id}/online`,
    method: 'post'
  })
}
