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

import { ref, onMounted, watch, computed } from 'vue'
import { remove, cloneDeep } from 'lodash'
import { TaskType } from '@/store/project/types'
import { formatParams } from '@/views/projects/task/components/node/format-data'
import { useCellUpdate } from './dag-hooks'
import type { Ref } from 'vue'
import type { Graph } from '@antv/x6'
import type {
  Coordinate,
  NodeData,
  WorkflowDefinition,
  EditWorkflowDefinition
} from './types'

interface Options {
  readonly: Ref<boolean>
  graph: Ref<Graph | undefined>
  definition: Ref<WorkflowDefinition | undefined>
}

/**
 * Edit task configuration when dbclick
 * @param {Options} options
 * @returns
 */
export function useTaskEdit(options: Options) {
  const { graph, definition, readonly } = options
  const {
    addNode,
    removeNode,
    getSources,
    getTargets,
    setNodeName,
    setNodeFillColor,
    setNodeEdge
  } = useCellUpdate({
    graph
  })
  const workflowDefinition = ref(
    definition?.value || {
      workflowDefinition: {},
      workflowTaskRelationList: [],
      taskDefinitionList: []
    }
  ) as Ref<EditWorkflowDefinition>

  const currTask = ref<NodeData>({
    taskType: 'SHELL',
    code: 0,
    name: ''
  })
  const taskModalVisible = ref(false)
  // Whether the modal was opened to create a brand new node (not to edit an existing one)
  const taskIsNew = ref(false)
  // Nodes which reference a task definition created in the task center, they are edited there
  const referenceTaskCodes = ref<Set<number>>(new Set())

  function syncReferenceTaskCodes() {
    const codes = new Set<number>()
    const definition = workflowDefinition.value
    definition?.taskDefinitionList?.forEach((task: any) => {
      if (task.reference) codes.add(task.code)
    })
    definition?.workflowTaskRelationList?.forEach((relation: any) => {
      if (relation.referenceFlag) codes.add(relation.postTaskCode)
    })
    referenceTaskCodes.value = codes
  }

  const isReferenceTask = (code: number) => referenceTaskCodes.value.has(code)

  const taskModalReadonly = computed(
    () => readonly.value || isReferenceTask(currTask.value.code)
  )

  /**
   * Append a new task
   */
  function appendTask(code: number, type: TaskType, coordinate: Coordinate) {
    addNode(code + '', type, '', 'YES', coordinate)
    workflowDefinition.value.taskDefinitionList.push({
      code,
      taskType: type,
      name: ''
    })
    openTaskModal({ code, taskType: type, name: '' }, true)
  }

  /**
   * Copy a task
   */
  function copyTask(
    name: string,
    code: number,
    targetCode: number,
    type: TaskType,
    flag: string,
    coordinate: Coordinate
  ) {
    addNode(code + '', type, name, flag, coordinate)
    const definition = workflowDefinition.value.taskDefinitionList.find(
      (t) => t.code === targetCode
    )

    const newDefinition = {
      ...cloneDeep(definition),
      code,
      name
    } as NodeData

    workflowDefinition.value.taskDefinitionList.push(newDefinition)
  }

  /**
   * Append a task definition created in the task center as a referenced node
   * @return false when the task is already in the workflow
   */
  function appendReferenceTask(task: any) {
    if (
      workflowDefinition.value.taskDefinitionList.some(
        (item: any) => item.code === task.code
      )
    ) {
      return false
    }
    const index = workflowDefinition.value.taskDefinitionList.length
    const coordinate = {
      x: 100 + (index % 4) * 220,
      y: 100 + Math.floor(index / 4) * 110
    }
    addNode(
      task.code + '',
      task.taskType,
      task.name,
      task.flag || 'YES',
      coordinate
    )
    workflowDefinition.value.taskDefinitionList.push({
      ...task,
      reference: true
    } as any)
    referenceTaskCodes.value = new Set(referenceTaskCodes.value).add(
      task.code
    )
    return true
  }

  /**
   * Remove task
   * @param {number} codes
   */
  function removeTasks(codes: number[], cells: any[]) {
    workflowDefinition.value.taskDefinitionList =
      workflowDefinition.value.taskDefinitionList.filter(
        (task) => !codes.includes(task.code)
      )
    codes.forEach((code: number) => {
      remove(
        workflowDefinition.value.workflowTaskRelationList,
        (workflow) =>
          workflow.postTaskCode === code || workflow.preTaskCode === code
      )
    })
    cells?.forEach((cell) => {
      if (cell.isEdge()) {
        const preTaskCode = cell.getSourceCellId()
        const postTaskCode = cell.getTargetCellId()
        remove(
          workflowDefinition.value.workflowTaskRelationList,
          (workflow) =>
            String(workflow.postTaskCode) === postTaskCode &&
            String(workflow.preTaskCode) === preTaskCode
        )
      }
    })
  }

  function openTaskModal(task: NodeData, isNew = false) {
    currTask.value = task
    taskIsNew.value = isNew
    taskModalVisible.value = true
  }

  /**
   * Drop the placeholder node created for a brand new node, used when the node
   * ends up referencing a task created in the task center
   */
  function discardPendingTask() {
    const code = currTask.value?.code
    if (!code) return
    removeNode(String(code))
    remove(
      workflowDefinition.value.taskDefinitionList,
      (task: any) => task.code === code
    )
  }

  /**
   * Edit task
   * @param {number} code
   */
  function editTask(code: number) {
    const definition = workflowDefinition.value.taskDefinitionList.find(
      (t) => t.code === code
    )
    if (!definition) return
    currTask.value = definition
    if (!readonly.value) {
      updatePreTasks(getSources(String(code)), code)
      updatePostTasks(code)
    }
    taskIsNew.value = false
    taskModalVisible.value = true
  }

  /**
   * The confirm event in task config modal
   * @param formRef
   * @param from
   */
  function taskConfirm({ data }: any) {
    const taskDef = formatParams(data).taskDefinitionJsonObj as NodeData
    const reference = isReferenceTask(currTask.value?.code as number)

    // override target config
    workflowDefinition.value.taskDefinitionList =
      workflowDefinition.value.taskDefinitionList.map((task) => {
        if (task.code === currTask.value?.code) {
          if (reference) {
            // A referenced task keeps its own definition, only the edges are part of this workflow
            setNodeEdge(String(task.code), data.preTasks)
            updatePreTasks(data.preTasks, task.code)
            return task
          }
          setNodeName(task.code + '', taskDef.name)
          let fillColor = '#ffffff'
          if (taskDef.flag === 'NO') {
            fillColor = 'var(--custom-disable-bg)'
          }

          setNodeFillColor(task.code + '', fillColor)

          setNodeEdge(String(task.code), data.preTasks)
          updatePreTasks(data.preTasks, task.code)
          return {
            ...taskDef,
            version: task.version,
            code: task.code,
            taskType: currTask.value.taskType,
            id: task.id
          }
        }
        return task
      })
    taskModalVisible.value = false
  }

  /**
   * The cancel event in task config modal
   */
  function taskCancel() {
    taskModalVisible.value = false
    if (!currTask.value.name) {
      removeNode(String(currTask.value.code))
      remove(
        workflowDefinition.value.taskDefinitionList,
        (task) => task.code === currTask.value.code
      )
    }
  }

  function updatePreTasks(preTasks: number[], code: number) {
    if (workflowDefinition.value?.workflowTaskRelationList?.length) {
      remove(
        workflowDefinition.value.workflowTaskRelationList,
        (workflow) => workflow.postTaskCode === code
      )
    }
    if (!preTasks?.length) return
    preTasks.forEach((task) => {
      workflowDefinition.value?.workflowTaskRelationList.push({
        postTaskCode: code,
        preTaskCode: task,
        name: '',
        preTaskVersion: 1,
        postTaskVersion: 1,
        conditionType: 'NONE',
        conditionParams: {},
        referenceFlag: isReferenceTask(code)
      })
    })
  }

  function updatePostTasks(code: number) {
    const targets = getTargets(String(code))
    targets.forEach((target: number) => {
      if (
        !workflowDefinition.value?.workflowTaskRelationList.find(
          (relation) =>
            relation.postTaskCode === target && relation.preTaskCode === code
        )
      ) {
        workflowDefinition.value?.workflowTaskRelationList.push({
          postTaskCode: target,
          preTaskCode: code,
          name: '',
          preTaskVersion: 1,
          postTaskVersion: 1,
          conditionType: 'NONE',
          conditionParams: {},
          referenceFlag: isReferenceTask(target)
        })
      }
    })
  }

  onMounted(() => {
    if (graph.value) {
      graph.value.on('node:dblclick', ({ node }) => {
        const code = Number(node.id)
        editTask(code)
      })
    }
  })

  watch(definition, () => {
    if (definition.value) {
      workflowDefinition.value = definition.value
      syncReferenceTaskCodes()
    }
  })

  syncReferenceTaskCodes()

  return {
    currTask,
    taskModalVisible,
    taskModalReadonly,
    taskIsNew,
    workflowDefinition,
    referenceTaskCodes,
    isReferenceTask,
    appendReferenceTask,
    discardPendingTask,
    taskConfirm,
    taskCancel,
    appendTask,
    editTask,
    copyTask,
    removeTasks
  }
}
