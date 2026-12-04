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

import { defineComponent, onMounted, ref, h } from 'vue'
import { useI18n } from 'vue-i18n'
import { useRoute } from 'vue-router'
import {
  NButton,
  NDataTable,
  NIcon,
  NPopconfirm,
  NSpace,
  NTag,
  NTooltip
} from 'naive-ui'
import {
  ArrowDownOutlined,
  ArrowUpOutlined,
  DeleteOutlined
} from '@vicons/antd'
import Card from '@/components/card'
import { COLUMN_WIDTH_CONFIG } from '@/common/column-width-config'
import {
  queryTaskSchedules,
  deleteTaskSchedule,
  offlineTaskSchedule,
  onlineTaskSchedule
} from '@/service/modules/schedules'

/**
 * Tab showing cron schedules bound to standalone task definitions.
 */
const TaskTimingList = defineComponent({
  name: 'task-timing-list',
  setup() {
    const { t } = useI18n()
    const route = useRoute()
    const projectCode = Number(route.params.projectCode)

    const loading = ref(false)
    const rows = ref<any[]>([])

    const load = async () => {
      loading.value = true
      try {
        rows.value = (await queryTaskSchedules(projectCode)) || []
      } finally {
        loading.value = false
      }
    }

    const changeState = async (row: any) => {
      if (row.releaseState === 'ONLINE') {
        await offlineTaskSchedule(projectCode, row.id)
      } else {
        await onlineTaskSchedule(projectCode, row.id)
      }
      await load()
    }

    const columns = [
      { title: '#', key: 'index', render: (_: any, i: number) => i + 1, width: 60 },
      { title: t('project.task.task_name'), key: 'taskDefinitionName', minWidth: 160 },
      { title: t('project.task.task_type'), key: 'taskDefinitionType', ...COLUMN_WIDTH_CONFIG['type'] },
      { title: t('project.workflow.crontab'), key: 'crontab', minWidth: 140 },
      { title: t('project.workflow.schedule_start_time'), key: 'startTime', minWidth: 160 },
      { title: t('project.workflow.schedule_end_time'), key: 'endTime', minWidth: 160 },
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
        ...COLUMN_WIDTH_CONFIG['operation'](2),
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
                { onPositiveClick: async () => { await deleteTaskSchedule(projectCode, row.id); await load() } },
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

    return { t, loading, rows, columns, load }
  },
  render() {
    return (
      <Card title={this.t('project.task.task_timing')}>
        <NDataTable
          loading={this.loading}
          columns={this.columns as any}
          data={this.rows}
          scrollX={1200}
        />
      </Card>
    )
  }
})

export default TaskTimingList
