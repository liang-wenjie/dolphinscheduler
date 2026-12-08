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

import { defineComponent, PropType, reactive, ref, onMounted, h } from 'vue'
import { NAlert, NButton, NDataTable, NInput, NSpace } from 'naive-ui'
import { useI18n } from 'vue-i18n'
import { queryTaskDefinitionListPaging } from '@/service/modules/task-definition'

const props = {
  projectCode: {
    type: Number as PropType<number>,
    default: 0
  }
}

/**
 * List the task definitions created in the task center, the picked one is referenced as a workflow node.
 */
export default defineComponent({
  name: 'reference-task-panel',
  props,
  emits: ['select'],
  setup(props, context) {
    const { t } = useI18n()
    const keyword = ref('')
    const loading = ref(false)
    const rows = ref<any[]>([])

    const pagination = reactive({
      page: 1,
      pageSize: 10,
      itemCount: 0,
      pageSizes: [10, 20, 50],
      showSizePicker: true,
      onChange: (page: number) => {
        pagination.page = page
        load()
      },
      onUpdatePageSize: (pageSize: number) => {
        pagination.pageSize = pageSize
        pagination.page = 1
        load()
      }
    })

    function load() {
      if (!props.projectCode) return
      loading.value = true
      queryTaskDefinitionListPaging(
        {
          searchTaskName: keyword.value,
          taskType: '',
          taskExecuteType: 'BATCH',
          pageNo: pagination.page,
          pageSize: pagination.pageSize
        },
        { projectCode: props.projectCode }
      )
        .then((res: any) => {
          rows.value = Array.isArray(res?.totalList) ? res.totalList : []
          pagination.itemCount = res?.total || 0
        })
        .finally(() => {
          loading.value = false
        })
    }

    const columns = [
      {
        title: t('project.node.task_name'),
        key: 'taskName',
        ellipsis: { tooltip: true }
      },
      {
        title: t('project.dag.reference_task_version'),
        key: 'taskVersion',
        width: 100
      },
      {
        title: t('project.node.task_type'),
        key: 'taskType',
        width: 150
      },
      {
        title: '',
        key: 'actions',
        width: 100,
        render: (row: any) =>
          h(
            NButton,
            {
              size: 'tiny',
              type: 'primary',
              onClick: () => context.emit('select', row.taskCode)
            },
            { default: () => t('project.dag.reference_task') }
          )
      }
    ]

    onMounted(load)

    return () => (
      <NSpace vertical size={12}>
        <NAlert type='info' show-icon>
          {t('project.node.reference_node_tip')}
        </NAlert>
        <NInput
          v-model={[keyword.value, 'value']}
          placeholder={t('project.node.task_name')}
          clearable
          onKeyup={(e: KeyboardEvent) => {
            if (e.key === 'Enter') {
              pagination.page = 1
              load()
            }
          }}
          onClear={() => {
            pagination.page = 1
            load()
          }}
        />
        <NDataTable
          remote
          size='small'
          loading={loading.value}
          columns={columns}
          data={rows.value}
          pagination={pagination}
          rowKey={(row: any) => row.taskCode}
          maxHeight={320}
        />
      </NSpace>
    )
  }
})