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
  PageReq,
  ProjectCodeReq,
  TaskDefinitionListReq,
  TaskDefinitionJsonReq,
  CodeReq,
  TaskDefinitionJsonObjReq,
  ReleaseStateReq,
  VersionReq,
  ISingleSaveReq,
  TaskDefinitionReq,
  TaskRunReq
} from './types'

export function queryTaskDefinitionListPaging(
  params: TaskDefinitionListReq,
  projectCode: ProjectCodeReq
): any {
  return axios({
    url: `/projects/${projectCode.projectCode}/task-definition`,
    method: 'get',
    params
  })
}

/**
 * Run a task definition standalone, without any workflow instance.
 */
export function runTaskDefinition(
  projectCode: number,
  code: number,
  data: TaskRunReq
): any {
  return axios({
    url: `/projects/${projectCode}/executors/task-definition/${code}/run`,
    method: 'post',
    params: data
  })
}

export function save(
  data: TaskDefinitionJsonReq,
  projectCode: ProjectCodeReq
): any {
  return axios({
    url: `/projects/${projectCode}/task-definition`,
    method: 'post',
    data
  })
}

export function genTaskCodeList(num: number, projectCode: number) {
  return axios.request<unknown, number[]>({
    url: `/projects/${projectCode}/task-definition/gen-task-codes`,
    method: 'get',
    params: {
      genNum: num
    }
  })
}

export function queryTaskDefinitionByCode(
  code: number,
  projectCode: number
): any {
  return axios({
    url: `/projects/${projectCode}/task-definition/${code}`,
    method: 'get'
  })
}

export function updateTask(
  projectCode: number,
  code: number,
  data: TaskDefinitionJsonObjReq
): any {
  return axios({
    url: `/projects/${projectCode}/task-definition/${code}`,
    method: 'put',
    data
  })
}

export function deleteTaskDefinition(
  code: CodeReq,
  projectCode: ProjectCodeReq
): any {
  return axios({
    url: `/projects/${projectCode.projectCode}/task-definition/${code.code}`,
    method: 'delete'
  })
}

export function releaseTaskDefinition(
  data: ReleaseStateReq,
  code: number,
  projectCode: number
): any {
  return axios({
    url: `/projects/${projectCode}/task-definition/${code}/release`,
    method: 'post',
    data
  })
}

export function queryTaskVersions(
  params: PageReq,
  code: CodeReq,
  projectCode: ProjectCodeReq
): any {
  return axios({
    url: `/projects/${projectCode.projectCode}/task-definition/${code.code}/versions`,
    method: 'get',
    params
  })
}

export function switchVersion(
  version: VersionReq,
  code: CodeReq,
  projectCode: ProjectCodeReq
): any {
  return axios({
    url: `/projects/${projectCode.projectCode}/task-definition/${code.code}/versions/${version.version}`,
    method: 'get'
  })
}

export function deleteVersion(
  version: VersionReq,
  code: CodeReq,
  projectCode: ProjectCodeReq
): any {
  return axios({
    url: `/projects/${projectCode.projectCode}/task-definition/${code.code}/versions/${version.version}`,
    method: 'delete'
  })
}

export function saveSingle(projectCode: number, data: ISingleSaveReq) {
  return axios({
    url: `/projects/${projectCode}/task-definition/save-single`,
    method: 'post',
    data
  })
}

export function updateWithUpstream(
  projectCode: number,
  code: number,
  data: ISingleSaveReq
) {
  return axios({
    url: `/projects/${projectCode}/task-definition/${code}/with-upstream`,
    method: 'put',
    data
  })
}

/**
 * Workflows which use this task definition as a node
 */
export function queryTaskDefinitionReferences(
  code: number,
  projectCode: number
): any {
  return axios({
    url: `/projects/${projectCode}/task-definition/${code}/references`,
    method: 'get'
  })
}

/**
 * Move the references of this task definition to the given workflow versions
 */
export function upgradeTaskDefinitionReferences(
  projectCode: number,
  code: number,
  workflowDefinitionCodes: number[]
): any {
  return axios({
    url: `/projects/${projectCode}/task-definition/${code}/references/upgrade`,
    method: 'post',
    data: workflowDefinitionCodes
  })
}

export function startTaskDefinition(
  projectCode: number,
  code: number,
  data: TaskDefinitionReq
) {
  return axios({
    url: `projects/${projectCode}/executors/task-instance/${code}/start`,
    method: 'post',
    data
  })
}

/**
 * Pre tasks configured on the task itself: they run before the task, whatever the workflow does
 */
export function queryTaskPreTasks(projectCode: number, code: number): any {
  return axios({
    url: `/projects/${projectCode}/task-definition/${code}/pre-tasks`,
    method: 'get'
  })
}

export function updateTaskPreTasks(
  projectCode: number,
  code: number,
  preTaskCodes: number[]
): any {
  return axios({
    url: `/projects/${projectCode}/task-definition/${code}/pre-tasks`,
    method: 'put',
    data: preTaskCodes
  })
}

/**
 * Tasks which use the given task as one of their pre-tasks
 */
export function queryPreTaskReferences(projectCode: number, code: number): any {
  return axios({
    url: `/projects/${projectCode}/task-definition/${code}/pre-task-references`,
    method: 'get'
  })
}
