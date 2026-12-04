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

import { computed, defineComponent, h, onMounted, ref } from 'vue'
import { useI18n } from 'vue-i18n'
import { useRoute } from 'vue-router'
import {
  NButton,
  NDataTable,
  NIcon,
  NInput,
  NPagination,
  NPopconfirm,
  NSpace,
  NTag,
  NTooltip
} from 'naive-ui'
import {
  ArrowDownOutlined,
  ArrowUpOutlined,
  DeleteOutlined,
  EditOutlined,
  PlusOutlined,
  ReloadOutlined,
  SearchOutlined
} from '@vicons/antd'
import Card from '@/components/card'
import {
  COLUMN_WIDTH_CONFIG,
  calculateTableWidth
} from '@/common/column-width-config'
import {
  deleteTaskSchedule,
  offlineTaskSchedule,
  onlineTaskSchedule,
  queryTaskSchedules
} from '@/service/modules/schedules'
import { queryTaskDefinitionListPaging } from '@/service/modules/task-definition'
import TaskScheduleModal from './components/task-schedule-modal'

/**
 * Tab listing the cron schedules bound to standalone task definitions.
 */
const TaskTimingList = defineComponent({
  name: 'task-timing-list',
  setup() {
    const { t } = useI18n()
    const route = useRoute()
    const projectCode = Number(route.params.projectCode)

    const loading = ref(false)
    const rows = ref<any[]>([])
    const keyword = ref('')
    const page = ref(1)
    const pageSize = ref(10)

    const showModal = ref(false)
    const modalRow = ref<any>({})
    const tasks = ref<any[]>([])
    const taskOptionsLoading = ref(false)

    const load = async () => {
      loading.value = true
      try {
        rows.value = (await queryTaskSchedules(projectCode)) || []
      } finally {
        loading.value = false
      }
    }

    const filteredRows = computed(() => {
      const kw = keyword.value.trim().toLowerCase()
      if (!kw) return rows.value
      return rows.value.filter((row: any) =>
        [row.name, row.taskDefinitionName, row.taskDefinitionType, row.crontab]
          .filter(Boolean)
          .some((value) => String(value).toLowerCase().includes(kw))
      )
    })

    const pageCount = computed(() =>
      Math.max(1, Math.ceil(filteredRows.value.length / pageSize.value))
    )

    const pagedRows = computed(() => {
      const start = (page.value - 1) * pageSize.value
      return filteredRows.value.slice(start, start + pageSize.value)
    })

    const handleSearch = () => {
      page.value = 1
    }

    const handlePageSizeChange = () => {
      page.value = 1
    }

    const loadTaskOptions = async (keepTaskCode?: number) => {
      taskOptionsLoading.value = true
      try {
        const res = await queryTaskDefinitionListPaging(
          { pageNo: 1, pageSize: 100, taskExecuteType: 'BATCH' },
          { projectCode }
        )
        const scheduled = new Set(rows.value.map((row: any) => row.taskDefinitionCode))
        tasks.value = (res?.totalList || []).map((item: any) => ({
          ...item,
          __scheduled:
            scheduled.has(item.code) && item.code !== keepTaskCode
        }))
      } finally {
        taskOptionsLoading.value = false
      }
    }

    const openCreate = async () => {
      modalRow.value = {}
      await loadTaskOptions()
      showModal.value = true
    }

    const openEdit = async (row: any) => {
      modalRow.value = { ...row }
      await loadTaskOptions(row.taskDefinitionCode)
      showModal.value = true
    }

    const changeState = async (row: any) => {
      if (row.releaseState === 'ONLINE') {
        await offlineTaskSchedule(projectCode, row.id)
      } else {
        await onlineTaskSchedule(projectCode, row.id)
      }
      window.$message.success(t('project.workflow.success'))
      await load()
    }

    const handleDelete = async (row: any) => {
      await deleteTaskSchedule(projectCode, row.id)
      window.$message.success(t('project.workflow.success'))
      if (pagedRows.value.length === 1 && page.value > 1) {
        page.value -= 1
      }
      await load()
    }

    const columns = [
      {
        title: '#',
        key: 'index',
        ...COLUMN_WIDTH_CONFIG['index'],
        render: (_: any, i: number) => (page.value - 1) * pageSize.value + i + 1
      },
      {
        title: t('project.task.timing_name'),
        key: 'name',
        ...COLUMN_WIDTH_CONFIG['name'],
        render: (row: any) => row.name || row.taskDefinitionName || '-'
      },
      {
        title: t('project.task.task_name'),
        key: 'taskDefinitionName',
        ...COLUMN_WIDTH_CONFIG['name']
      },
      { title: t('project.task.task_type'), key: 'taskDefinitionType', ...COLUMN_WIDTH_CONFIG['type'] },
      { title: t('project.workflow.crontab'), key: 'crontab', width: 140 },
      { title: t('project.workflow.schedule_start_time'), key: 'startTime', ...COLUMN_WIDTH_CONFIG['timeZone'] },
      { title: t('project.workflow.schedule_end_time'), key: 'endTime', ...COLUMN_WIDTH_CONFIG['timeZone'] },
      {
        title: t('project.workflow.status'),
        key: 'releaseState',
        ...COLUMN_WIDTH_CONFIG['state'],
        render: (row: any) =>
          h(
            NTag,
            { type: row.releaseState === 'ONLINE' ? 'success' : 'warning', size: 'small' },
            () => (row.releaseState === 'ONLINE' ? t('project.workflow.up_line') : t('project.workflow.down_line'))
          )
      },
      { title: t('project.workflow.worker_group'), key: 'workerGroup', width: 120 },
      { title: t('project.workflow.tenant_code'), key: 'tenantCode', width: 120 },
      {
        title: t('project.task.operation'),
        key: 'operation',
        ...COLUMN_WIDTH_CONFIG['operation'](3),
        render: (row: any) =>
          h(NSpace, null, {
            default: () => [
              h(
                NTooltip,
                {},
                {
                  trigger: () =>
                    h(
                      NButton,
                      {
                        circle: true,
                        size: 'small',
                        type: 'info',
                        disabled: row.releaseState === 'ONLINE',
                        onClick: () => openEdit(row)
                      },
                      { icon: () => h(NIcon, null, { default: () => h(EditOutlined) }) }
                    ),
                  default: () => t('project.workflow.edit')
                }
              ),
              h(
                NTooltip,
                {},
                {
                  trigger: () =>
                    h(
                      NButton,
                      {
                        circle: true,
                        size: 'small',
                        type: row.releaseState === 'ONLINE' ? 'error' : 'warning',
                        onClick: () => changeState(row)
                      },
                      {
                        icon: () =>
                          h(row.releaseState === 'ONLINE' ? ArrowDownOutlined : ArrowUpOutlined)
                      }
                    ),
                  default: () =>
                    row.releaseState === 'ONLINE'
                      ? t('project.workflow.down_line')
                      : t('project.workflow.up_line')
                }
              ),
              h(
                NPopconfirm,
                { onPositiveClick: async () => { await handleDelete(row) } },
                {
                  trigger: () =>
                    h(
                      NTooltip,
                      {},
                      {
                        trigger: () =>
                          h(
                            NButton,
                            { circle: true, size: 'small', type: 'error', disabled: row.releaseState === 'ONLINE' },
                            { icon: () => h(NIcon, null, { default: () => h(DeleteOutlined) }) }
                          ),
                        default: () => t('project.task.delete')
                      }
                    ),
                  default: () => t('project.task.delete_confirm')
                }
              )
            ]
          })
      }
    ]

    onMounted(load)

    const tableWidth = computed(() => calculateTableWidth(columns as any))

    return {
      t,
      loading,
      rows,
      keyword,
      page,
      pageSize,
      pageCount,
      pagedRows,
      columns,
      tableWidth,
      showModal,
      modalRow,
      tasks,
      taskOptionsLoading,
      load,
      handleSearch,
      handlePageSizeChange,
      openCreate,
      openEdit
    }
  },
  render() {
    return (
      <NSpace vertical>
        <Card>
          <NSpace justify='space-between'>
            <NButton size='small' type='primary' onClick={this.openCreate}>
              <NIcon>
                <PlusOutlined />
              </NIcon>
              {this.t('project.task.timing_create')}
            </NButton>
            <NSpace>
              <NInput
                size='small'
                clearable
                value={this.keyword}
                onUpdateValue={(value: string) => {
                  this.keyword = value
                  this.handleSearch()
                }}
                onClear={() => this.handleSearch()}
                placeholder={this.t('project.task.timing_filter_placeholder')}
                style={{ width: '180px' }}
              />
              <NButton size='small' type='primary' onClick={this.handleSearch}>
                <NIcon>
                  <SearchOutlined />
                </NIcon>
              </NButton>
              <NButton size='small' onClick={this.load}>
                <NIcon>
                  <ReloadOutlined />
                </NIcon>
              </NButton>
            </NSpace>
          </NSpace>
        </Card>
        <Card title={this.t('project.task.task_timing')}>
          <NSpace vertical>
            <NDataTable
              loading={this.loading}
              columns={this.columns as any}
              data={this.pagedRows}
              striped
              size={'small'}
              scrollX={this.tableWidth}
            />
            <NSpace justify='center'>
              <NPagination
                v-model:page={this.page}
                v-model:page-size={this.pageSize}
                page-count={this.pageCount}
                show-size-picker
                page-sizes={[10, 30, 50]}
                show-quick-jumper
                onUpdatePage={(value: number) => (this.page = value)}
                onUpdatePageSize={(value: number) => {
                  this.pageSize = value
                  this.handlePageSizeChange()
                }}
              />
            </NSpace>
          </NSpace>
        </Card>
        <TaskScheduleModal
          v-model:show={this.showModal}
          row={this.modalRow}
          tasks={this.tasks}
          taskOptionsLoading={this.taskOptionsLoading}
          onUpdateList={this.load}
        />
      </NSpace>
    )
  }
})

export default TaskTimingList