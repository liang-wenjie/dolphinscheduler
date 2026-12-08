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

import {
  defineComponent,
  PropType,
  ref,
  watch,
  nextTick,
  provide,
  computed,
  h,
  Ref,
  onMounted
} from 'vue'
import { useI18n } from 'vue-i18n'
import Modal from '@/components/modal'
import Detail from './detail'
import { formatModel } from './format-data'
import {
  HistoryOutlined,
  ProfileOutlined,
  QuestionCircleTwotone,
  BranchesOutlined
} from '@vicons/antd'
import { NIcon, NButton, NTabPane, NTabs } from 'naive-ui'
import { TASK_TYPES_MAP } from '../../constants/task-type'
import { Router, useRouter } from 'vue-router'
import { querySubWorkflowInstanceByTaskCode } from '@/service/modules/workflow-instances'
import { useTaskNodeStore } from '@/store/project/task-node'
import type {
  ITaskData,
  ITaskType,
  EditWorkflowDefinition,
  IWorkflowTaskInstance,
  WorkflowInstance
} from './types'
import { queryProjectPreferenceByProjectCode } from '@/service/modules/projects-preference'
import { INodeData } from './types'
import ReferenceTaskPanel from './reference-task-panel'
import TaskPreTaskModal from '../../definition/components/pre-task-modal'
import { queryTaskPreTasks } from '@/service/modules/task-definition'

const props = {
  show: {
    type: Boolean as PropType<boolean>,
    default: false
  },
  data: {
    type: Object as PropType<ITaskData>,
    default: { code: 0, taskType: 'SHELL', name: '' }
  },
  projectCode: {
    type: Number as PropType<number>,
    required: true,
    default: 0
  },
  readonly: {
    type: Boolean as PropType<boolean>,
    default: false
  },
  from: {
    type: Number as PropType<number>,
    default: 0
  },
  definition: {
    type: Object as PropType<Ref<EditWorkflowDefinition>>
  },
  workflowInstance: {
    type: Object as PropType<WorkflowInstance>
  },
  taskInstance: {
    type: Object as PropType<IWorkflowTaskInstance>
  },
  saving: {
    type: Boolean,
    default: false
  },
  showRun: {
    type: Boolean,
    default: false
  },
  // Whether the node can be either created here or referenced from the task center
  allowReference: {
    type: Boolean,
    default: false
  }
}

const NodeDetailModal = defineComponent({
  name: 'NodeDetailModal',
  props,
  emits: ['cancel', 'submit', 'viewLog', 'run', 'reference'],
  setup(props, { emit }) {
    const { t, locale } = useI18n()
    const router: Router = useRouter()
    const taskStore = useTaskNodeStore()

    // create: fill the form here; reference: pick a task created in the task center
    const activeTab = ref<'create' | 'reference'>('create')
    const referenceMode = computed(
      () => props.allowReference && activeTab.value === 'reference'
    )

    // Pre tasks belong to the task itself (not to the workflow DAG), so they are configured here
    // and run before the task both in a workflow and when the task is run standalone.
    const preTaskNames = ref<string[]>([])
    const preTaskModalRef = ref(false)
    const preTaskEditable = computed(
      () => props.from === 1 && !!props.data?.code && !props.readonly
    )

    const loadPreTasks = () => {
      if (props.from !== 1 || !props.data?.code) {
        preTaskNames.value = []
        return
      }
      queryTaskPreTasks(props.projectCode, props.data.code)
        .then((res: any) => {
          preTaskNames.value = Array.isArray(res)
            ? res.map((item: any) => item.name)
            : []
        })
        .catch(() => {
          preTaskNames.value = []
        })
    }

    const renderIcon = (icon: any) => {
      return () => h(NIcon, null, { default: () => h(icon) })
    }
    const detailRef = ref()
    const formInitializing = ref(false)
    provide('taskFormInitializing', formInitializing)

    const onConfirm = async () => {
      await detailRef.value.value.validate()
      emit('submit', { data: detailRef.value.value.getValues() })
    }
    const onCancel = () => {
      emit('cancel')
    }

    const onRun = async () => {
      try {
        await detailRef.value.value.validate()
      } catch (err) {
        return
      }
      emit('run', detailRef.value.value.getValues())
    }

    // The run button is shown in both the create and the edit dialog. A task
    // definition is not created until it is saved, so the create flow saves the
    // form values first and then runs the created definition.
    const runButtonVisible = computed(() => props.showRun)

    const headerLinks = ref([] as any)
    const projectPreferences = ref({} as any)

    const handleViewLog = () => {
      if (props.taskInstance) {
        emit('viewLog', props.taskInstance.id, props.taskInstance.taskType)
      }
    }

    const initProjectPreferences = (projectCode: number) => {
      queryProjectPreferenceByProjectCode(projectCode).then((result: any) => {
        if (result?.preferences && result.state === 1) {
          projectPreferences.value = JSON.parse(result.preferences)
        }
      })
    }

    const restructureNodeData = (data: INodeData) => {
      if (!data?.id) {
        const allowedFields = [
          'taskPriority',
          'workerGroup',
          'environmentCode',
          'failRetryTimes',
          'failRetryInterval',
          'cpuQuota',
          'memoryMax',
          'timeoutFlag',
          'timeoutNotifyStrategy',
          'timeout'
        ]
        for (const item in projectPreferences.value) {
          if (
            projectPreferences.value[item] !== null &&
            allowedFields.includes(item)
          ) {
            Object.assign(data, { [item]: projectPreferences.value[item] })
          }
        }
      }
    }

    const initHeaderLinks = (workflowInstance: any, taskType?: ITaskType) => {
      headerLinks.value = [
        {
          text: t('project.node.instructions'),
          show: !!(taskType && !TASK_TYPES_MAP[taskType]?.helperLinkDisable),
          action: () => {
            let linkedTaskType = taskType?.toLowerCase().replace('_', '-')
            if (taskType === 'PROCEDURE') linkedTaskType = 'stored-procedure'
            const helpUrl =
              'https://dolphinscheduler.apache.org/' +
              locale.value.toLowerCase().replace('_', '-') +
              '/docs/latest/user_doc/guide/task/' +
              linkedTaskType +
              '.html'
            window.open(helpUrl)
          },
          icon: renderIcon(QuestionCircleTwotone)
        },
        {
          text: t('project.node.view_history'),
          show: !!props.taskInstance,
          action: () => {
            router.push({
              name: 'task-instance',
              query: {
                taskCode: props.data.code
              }
            })
          },
          icon: renderIcon(HistoryOutlined)
        },
        {
          text: t('project.node.view_log'),
          show: !!props.taskInstance,
          action: () => {
            handleViewLog()
          },
          icon: renderIcon(ProfileOutlined)
        },
        {
          text: t('project.node.enter_this_child_node'),
          show: props.data.taskType === 'SUB_WORKFLOW',
          disabled:
            !props.data.id ||
            (router.currentRoute.value.name === 'workflow-instance-detail' &&
              !props.taskInstance),
          action: () => {
            if (router.currentRoute.value.name === 'workflow-instance-detail') {
              querySubWorkflowInstanceByTaskCode(
                { taskId: props.taskInstance?.id },
                { projectCode: props.projectCode }
              ).then((res: any) => {
                router.push({
                  name: 'workflow-instance-detail',
                  params: { id: res.subWorkflowInstanceId },
                  query: { code: props.data.taskParams?.workflowDefinitionCode }
                })
              })
            } else {
              router.push({
                name: 'workflow-definition-detail',
                params: { code: props.data.taskParams?.workflowDefinitionCode }
              })
            }
          },
          icon: renderIcon(BranchesOutlined)
        }
      ]
    }

    const onTaskTypeChange = (taskType: ITaskType) => {
      // eslint-disable-next-line vue/no-mutating-props
      props.data.taskType = taskType
      initHeaderLinks(props.workflowInstance, props.data.taskType)
    }

    provide(
      'data',
      computed(() => ({
        projectCode: props.projectCode,
        data: props.data,
        from: props.from,
        readonly: props.readonly,
        definition: props.definition
      }))
    )

    onMounted(() => {
      initProjectPreferences(props.projectCode)
    })

    watch(
      () => [props.show, props.data],
      async () => {
        if (!props.show) return
        activeTab.value = 'create'
        loadPreTasks()
        formInitializing.value = true
        try {
          initHeaderLinks(props.workflowInstance, props.data.taskType)
          taskStore.init()
          const nodeData = formatModel(props.data)
          await nextTick()
          restructureNodeData(nodeData)
          detailRef.value.value.setValues(nodeData)
          await nextTick()
        } finally {
          formInitializing.value = false
        }
      }
    )

    return () => (
      <Modal
        show={props.show}
        title={
          props.from === 1
            ? `${t('project.task.current_task_settings')}`
            : `${t('project.node.current_node_settings')}`
        }
        onConfirm={onConfirm}
        confirmLoading={props.saving}
        confirmDisabled={props.readonly}
        confirmShow={!referenceMode.value}
        onCancel={onCancel}
        headerLinks={headerLinks}
      >
        {{
          default: () => (
            <div>
              {props.allowReference && (
                <NTabs
                  type='line'
                  size='small'
                  animated
                  value={activeTab.value}
                  onUpdateValue={(value: 'create' | 'reference') => {
                    activeTab.value = value
                  }}
                  style={{ marginBottom: '12px' }}
                >
                  <NTabPane name='create' tab={t('project.node.create_node')} />
                  <NTabPane
                    name='reference'
                    tab={t('project.node.reference_node')}
                  />
                </NTabs>
              )}
              {referenceMode.value ? (
                <ReferenceTaskPanel
                  projectCode={props.projectCode}
                  onSelect={(code: number) => emit('reference', code)}
                />
              ) : (
                <Detail
                  ref={detailRef}
                  onTaskTypeChange={onTaskTypeChange}
                  key={props.data.taskType}
                />
              )}
              {props.from === 1 && (
                <div
                  style='display: flex; align-items: center; justify-content: space-between; border: 1px solid var(--n-border-color); border-radius: 3px; padding: 6px 12px; margin-top: 12px'
                >
                  <div style='flex: 1; min-width: 0'>
                    <div>
                      <span style='font-weight: 500'>
                        {t('project.task.pre_tasks')}
                      </span>
                      <span
                        style='margin-left: 8px; color: var(--n-text-color-3)'
                      >
                        {preTaskNames.value.length
                          ? preTaskNames.value
                              .map((name, index) => `[${index + 1}] ${name}`)
                              .join('  ')
                          : t('project.task.pre_task_empty')}
                      </span>
                    </div>
                    <div style='font-size: 12px; color: var(--n-text-color-3); margin-top: 2px; line-height: 1.5'>
                      {t('project.task.pre_task_tip')}
                    </div>
                  </div>
                  {preTaskEditable.value ? (
                    <NButton
                      text
                      type='primary'
                      onClick={() => {
                        preTaskModalRef.value = true
                      }}
                    >
                      {t('project.task.pre_task_config')}
                    </NButton>
                  ) : (
                    !props.readonly && (
                      <span style='color: var(--n-text-color-3)'>
                        {t('project.task.pre_task_save_first')}
                      </span>
                    )
                  )}
                </div>
              )}
              {props.from === 1 && !!props.data?.code && (
                <TaskPreTaskModal
                  show={preTaskModalRef.value}
                  onUpdate:show={(value: boolean) => {
                    preTaskModalRef.value = value
                  }}
                  row={{ taskCode: props.data.code }}
                  projectCode={props.projectCode}
                  onRefresh={loadPreTasks}
                />
              )}
            </div>
          ),
          'btn-middle': () =>
            runButtonVisible.value && !referenceMode.value ? (
              <NButton
                secondary
                size='small'
                type='info'
                disabled={['CONDITIONS', 'SWITCH'].includes(
                  props.data?.taskType || ''
                )}
                onClick={onRun}
              >
                {t('project.task.run')}
              </NButton>
            ) : null
        }}
      </Modal>
    )
  }
})

export default NodeDetailModal
