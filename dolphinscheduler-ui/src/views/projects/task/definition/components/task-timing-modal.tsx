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

import { defineComponent, ref, watch } from 'vue'
import { useI18n } from 'vue-i18n'
import { useRoute } from 'vue-router'
import { format } from 'date-fns'
import {
  NButton,
  NDatePicker,
  NForm,
  NFormItem,
  NInput,
  NInputGroup,
  NPopover,
  NSelect,
  NSpin
} from 'naive-ui'
import Modal from '@/components/modal'
import Crontab from '@/components/crontab'
import { createTaskSchedule } from '@/service/modules/schedules'
import { previewSchedule } from '@/service/modules/schedules'
import { queryAllWorkerGroups } from '@/service/modules/worker-groups'
import { queryTenantList } from '@/service/modules/tenants'

/**
 * A dialog to create a cron schedule for a standalone task definition.
 */
const TaskTimingModal = defineComponent({
  name: 'task-timing-modal',
  props: {
    show: { type: Boolean, default: false },
    row: { type: Object, default: () => ({}) }
  },
  emits: ['confirm', 'cancel'],
  setup(props, { emit }) {
    const { t } = useI18n()
    const route = useRoute()
    const projectCode = Number(route.params.projectCode)

    const saving = ref(false)
    const loading = ref(false)
    const workerGroups = ref<any[]>([])
    const tenants = ref<any[]>([])
    const form = ref({
      startEndTime: [Date.now(), Date.now() + 7 * 24 * 3600 * 1000] as number[],
      crontab: '0 0 12 * * ? *',
      timezoneId: 'Asia/Shanghai',
      failedStrategy: 'CONTINUE' as any,
      warningType: 'NONE' as any,
      workerGroup: 'default',
      tenantCode: 'default',
      previewResult: [] as string[]
    })

    const loadOptions = async () => {
      loading.value = true
      try {
        const [workerRes, tenantRes] = await Promise.all([
          queryAllWorkerGroups(),
          queryTenantList()
        ])
        workerGroups.value = (workerRes || []).map((item: any) =>
          typeof item === 'string' ? item : item.workerGroup
        )
        tenants.value = (tenantRes || []).map((item: any) => ({
          label: item.tenantCode,
          value: item.tenantCode
        }))
      } finally {
        loading.value = false
      }
    }

    watch(
      () => props.show,
      (show) => {
        if (show) {
          form.value.workerGroup = props.row?.workerGroup || 'default'
          form.value.tenantCode = 'default'
          loadOptions()
        }
      }
    )

    const buildScheduleJson = () => {
      const start = format(new Date(form.value.startEndTime[0]), 'yyyy-MM-dd HH:mm:ss')
      const end = format(new Date(form.value.startEndTime[1]), 'yyyy-MM-dd HH:mm:ss')
      return JSON.stringify({
        startTime: start,
        endTime: end,
        crontab: form.value.crontab,
        timezoneId: form.value.timezoneId
      })
    }

    const handlePreview = async () => {
      try {
        const res = await previewSchedule(
          { schedule: buildScheduleJson() },
          projectCode
        )
        form.value.previewResult = (res || []).map((item: any) =>
          typeof item === 'string' ? item : item.time
        )
      } catch (err) {
        form.value.previewResult = []
      }
    }

    const handleConfirm = async () => {
      if (saving.value) return
      saving.value = true
      try {
        await createTaskSchedule(projectCode, props.row.taskCode, {
          taskDefinitionVersion: props.row.taskVersion,
          schedule: buildScheduleJson(),
          warningType: form.value.warningType,
          failureStrategy: form.value.failedStrategy,
          workerGroup: form.value.workerGroup,
          tenantCode: form.value.tenantCode
        })
        emit('confirm')
      } finally {
        saving.value = false
      }
    }

    return {
      t,
      saving,
      loading,
      workerGroups,
      tenants,
      form,
      handlePreview,
      handleConfirm
    }
  },
  render() {
    const {
      t,
      saving,
      loading,
      workerGroups,
      tenants,
      form,
      handlePreview,
      handleConfirm
    } = this
    return (
      <Modal
        show={this.show}
        title={t('project.workflow.time_up_line')}
        confirmLoading={saving}
        onConfirm={handleConfirm}
        onCancel={() => this.$emit('cancel')}
      >
        <NSpin show={loading}>
          <NForm label-placement='left' label-width='110'>
            <NFormItem label={t('project.workflow.start_time')}>
              <NDatePicker
                type='datetimerange'
                clearable
                v-model={[form.startEndTime, 'value']}
              />
            </NFormItem>
            <NFormItem label={t('project.workflow.timing')}>
              <NInputGroup>
                <NPopover
                  trigger='click'
                  showArrow={false}
                  placement='bottom'
                  style={{ width: '500px' }}
                >
                  {{
                    trigger: () => <NInput readonly value={form.crontab} />,
                    default: () => <Crontab v-model:value={form.crontab} />
                  }}
                </NPopover>
                <NButton type='primary' ghost onClick={handlePreview}>
                  {t('project.workflow.execute_time')}
                </NButton>
              </NInputGroup>
            </NFormItem>
            {form.previewResult.length > 0 && (
              <NFormItem label={t('project.workflow.next_five_execution_times')}>
                <div style='color: #666'>{form.previewResult.slice(0, 5).join(' , ')}</div>
              </NFormItem>
            )}
            <NFormItem label={t('project.workflow.worker_group')}>
              <NSelect
                v-model={[form.workerGroup, 'value']}
                options={workerGroups.map((item: any) => ({
                  label: item,
                  value: item
                }))}
                filterable
              />
            </NFormItem>
            <NFormItem label={t('project.workflow.tenant_code')}>
              <NSelect
                v-model={[form.tenantCode, 'value']}
                options={tenants}
                filterable
              />
            </NFormItem>
          </NForm>
        </NSpin>
      </Modal>
    )
  }
})

export default TaskTimingModal
