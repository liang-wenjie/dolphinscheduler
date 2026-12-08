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

import { defineComponent, PropType, ref, watch } from 'vue'
import { NDataTable, NTag, NText } from 'naive-ui'
import { useI18n } from 'vue-i18n'
import Modal from '@/components/modal'
import { COLUMN_WIDTH_CONFIG } from '@/common/column-width-config'
import {
  queryPreTaskReferences,
  queryTaskDefinitionReferences,
  upgradeTaskDefinitionReferences
} from '@/service/modules/task-definition'

const props = {
  show: {
    type: Boolean as PropType<boolean>,
    default: false
  },
  row: {
    type: Object as PropType<any>,
    default: () => ({})
  },
  projectCode: {
    type: Number as PropType<number>,
    default: 0
  }
}

/**
 * Workflows which use a task definition, a referenced task can be upgraded to its latest version here.
 */
export default defineComponent({
  name: 'task-references-modal',
  props,
  emits: ['update:show', 'refresh'],
  setup(props, context) {
    const { t } = useI18n()
    const loading = ref(false)
    const upgrading = ref(false)
    const confirming = ref(false)
    const rows = ref<any[]>([])
    const checkedRowKeys = ref<any[]>([])
    // tasks which run this task as one of their pre-tasks, they block the deletion of this task
    const preTaskRefs = ref<any[]>([])

    const columns: any[] = [
      { type: 'selection', disabled: (row: any) => !row.upgradable },
      {
        title: t('project.dag.reference_workflow'),
        key: 'workflowDefinitionName',
        ...COLUMN_WIDTH_CONFIG['name'],
        ellipsis: { tooltip: true }
      },
      {
        title: t('project.dag.reference_workflow_version'),
        key: 'workflowDefinitionVersion',
        render: (row: any) => <span>{'v' + row.workflowDefinitionVersion}</span>,
        width: 100
      },
      {
        title: t('project.dag.reference_task_version'),
        key: 'taskDefinitionVersion',
        width: 120,
        render: (row: any) =>
          row.upgradable ? (
            <span>{`v${row.taskDefinitionVersion} → v${row.latestTaskDefinitionVersion}`}</span>
          ) : (
            <span>{'v' + row.taskDefinitionVersion}</span>
          )
      },
      {
        title: t('project.task.upstream_tasks'),
        key: 'upstreamTaskNames',
        render: (row: any) =>
          row.upstreamTaskNames?.length
            ? row.upstreamTaskNames.map((item: string, index: number) => (
                <p>{`[${index + 1}] ${item}`}</p>
              ))
            : '-',
        ...COLUMN_WIDTH_CONFIG['name']
      },
      {
        title: t('project.dag.reference_status'),
        key: 'releaseState',
        width: 130,
        render: (row: any) =>
          row.releaseState === 'OFFLINE' ? (
            <NTag size='small' type='error'>
              {t('project.task.offline')}
            </NTag>
          ) : (
            <NTag size='small' type='info'>
              {t('project.task.online')}
            </NTag>
          )
      }
    ]

    const load = () => {
      const code = props.row?.taskCode
      if (!props.show || !code) return
      loading.value = true
      checkedRowKeys.value = []
      queryTaskDefinitionReferences(code, props.projectCode)
        .then((res: any) => {
          rows.value = Array.isArray(res) ? res : []
        })
        .finally(() => {
          loading.value = false
        })
      queryPreTaskReferences(props.projectCode, code)
        .then((res: any) => {
          preTaskRefs.value = Array.isArray(res) ? res : []
        })
        .catch(() => {
          preTaskRefs.value = []
        })
    }

    watch(() => props.show, load)
    watch(() => props.row, load)

    const doUpgrade = () => {
      confirming.value = false
      upgrading.value = true
      upgradeTaskDefinitionReferences(
        props.projectCode,
        props.row.taskCode,
        checkedRowKeys.value as number[]
      )
        .then(() => {
          window.$message.success(
            t('project.dag.reference_upgrade_success', {
              count: checkedRowKeys.value.length
            })
          )
          context.emit('refresh')
          load()
        })
        .finally(() => {
          upgrading.value = false
        })
    }

    const onConfirm = () => {
      if (!checkedRowKeys.value.length) return
      const hasOnline = rows.value.some(
        (row: any) =>
          checkedRowKeys.value.includes(row.workflowDefinitionCode) &&
          row.releaseState === 'ONLINE'
      )
      if (hasOnline) {
        confirming.value = true
        return
      }
      doUpgrade()
    }

    return () => (
      <>
        <Modal
          show={props.show}
          title={t('project.dag.reference_modal_title')}
          width='860px'
          confirmText={t('project.dag.reference_upgrade')}
          confirmDisabled={!checkedRowKeys.value.length}
          confirmLoading={upgrading.value}
          confirmShow={!confirming.value}
          onConfirm={onConfirm}
          onCancel={() => context.emit('update:show', false)}
        >
          <NDataTable
            size='small'
            loading={loading.value}
            columns={columns}
            data={rows.value}
            rowKey={(row: any) => row.workflowDefinitionCode}
            checkedRowKeys={checkedRowKeys.value}
            onUpdateCheckedRowKeys={(keys: any[]) => {
              checkedRowKeys.value = keys
            }}
            maxHeight={400}
            empty-text={t('project.dag.reference_modal_empty')}
          />
          <div style='margin-top: 16px'>
            <div style='font-weight: 500; margin-bottom: 6px'>
              {t('project.task.pre_task_referenced_by', {
                count: preTaskRefs.value.length
              })}
            </div>
            <div style='border: 1px solid var(--n-border-color); border-radius: 3px; padding: 6px 12px; min-height: 32px'>
              {preTaskRefs.value.length ? (
                preTaskRefs.value.map((item: any, index: number) => (
                  <div key={item.code}>
                    {`[${index + 1}] ${item.name} (${item.taskType} v${item.version})`}
                  </div>
                ))
              ) : (
                <NText depth={3}>
                  {t('project.task.pre_task_referenced_none')}
                </NText>
              )}
            </div>
            {preTaskRefs.value.length > 0 && (
              <div style='font-size: 12px; color: var(--n-text-color-3); margin-top: 4px'>
                {t('project.task.pre_task_referenced_tip')}
              </div>
            )}
          </div>
        </Modal>
        <Modal
          show={confirming.value}
          title={t('project.dag.reference_upgrade')}
          confirmText={t('project.dag.reference_upgrade')}
          confirmLoading={upgrading.value}
          onConfirm={doUpgrade}
          onCancel={() => {
            confirming.value = false
          }}
        >
          {t('project.dag.reference_online_warning')}
        </Modal>
      </>
    )
  }
})