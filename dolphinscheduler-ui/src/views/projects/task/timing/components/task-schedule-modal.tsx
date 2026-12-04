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

import { defineComponent, PropType, onMounted, ref, watch } from 'vue'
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
  NRadio,
  NRadioGroup,
  NSelect,
  NSpace
} from 'naive-ui'
import Modal from '@/components/modal'
import Crontab from '@/components/crontab'
import { timezoneList } from '@/common/timezone'
import {
  createTaskSchedule,
  previewSchedule,
  updateTaskSchedule
} from '@/service/modules/schedules'
import { queryTenantList } from '@/service/modules/tenants'
import { listAlertGroupById } from '@/service/modules/alert-group'
import { queryAllEnvironmentList } from '@/service/modules/environment'
import { queryWorkerGroupsByProjectCode } from '@/service/modules/projects-worker-group'

/**
 * Create or edit the cron schedule bound to a standalone task definition.
 *
 * The same dialog serves both cases: when `row.id` is present the schedule is
 * edited in place, otherwise a new schedule is created for the selected task.
 */
const TaskScheduleModal = defineComponent({
  name: 'task-schedule-modal',
  props: {
    show: { type: Boolean, default: false },
    row: { type: Object as PropType<any>, default: () => ({}) },
    tasks: { type: Array as PropType<any[]>, default: () => [] },
    taskOptionsLoading: { type: Boolean, default: false }
  },
  emits: ['update:show', 'updateList'],
  setup(props, { emit }) {
    const { t } = useI18n()
    const route = useRoute()
    const projectCode = Number(route.params.projectCode)

    const saving = ref(false)
    const form = ref({
      name: '',
      taskCode: null as number | null,
      startEndTime: [] as number[],
      crontab: '0 0 12 * * ? *',
      timezoneId: 'Asia/Shanghai',
      failureStrategy: 'CONTINUE' as 'END' | 'CONTINUE',
      warningType: 'NONE' as 'NONE' | 'SUCCESS' | 'FAILURE' | 'ALL',
      warningGroupId: null as number | null,
      workflowInstancePriority: 'MEDIUM',
      workerGroup: 'default',
      tenantCode: 'default',
      environmentCode: null as number | null
    })
    const previewResult = ref<string[]>([])
    const workerGroups = ref<any[]>([])
    const tenantList = ref<any[]>([])
    const alertGroups = ref<any[]>([])
    const environmentList = ref<any[]>([])

    const isEdit = () => !!props.row?.id

    const toTimestamp = (value: string) => {
      const time = new Date(String(value).replace(/-/g, '/')).getTime()
      return Number.isNaN(time) ? Date.now() : time
    }

    const resetForm = () => {
      const row = props.row || {}
      previewResult.value = []
      if (row.id) {
        form.value = {
          name: row.name || '',
          taskCode: row.taskDefinitionCode,
          startEndTime: [toTimestamp(row.startTime), toTimestamp(row.endTime)],
          crontab: row.crontab,
          timezoneId: row.timezoneId || 'Asia/Shanghai',
          failureStrategy: row.failureStrategy === 'END' ? 'END' : 'CONTINUE',
          warningType: row.warningType || 'NONE',
          warningGroupId: row.warningGroupId || null,
          workflowInstancePriority: row.workflowInstancePriority || 'MEDIUM',
          workerGroup: row.workerGroup || 'default',
          tenantCode: row.tenantCode || 'default',
          environmentCode: row.environmentCode > 0 ? row.environmentCode : null
        }
        return
      }
      const now = Date.now()
      form.value = {
        name: '',
        taskCode: null,
        startEndTime: [now, now + 7 * 24 * 3600 * 1000],
        crontab: '0 0 12 * * ? *',
        timezoneId: 'Asia/Shanghai',
        failureStrategy: 'CONTINUE',
        warningType: 'NONE',
        warningGroupId: null,
        workflowInstancePriority: 'MEDIUM',
        workerGroup: 'default',
        tenantCode: 'default',
        environmentCode: null
      }
    }

    watch(
      () => props.show,
      (show) => show && resetForm(),
      { immediate: true }
    )

    const buildScheduleJson = () => {
      const [start, end] = form.value.startEndTime || []
      return JSON.stringify({
        startTime: format(new Date(start), 'yyyy-MM-dd HH:mm:ss'),
        endTime: format(new Date(end), 'yyyy-MM-dd HH:mm:ss'),
        crontab: form.value.crontab,
        timezoneId: form.value.timezoneId
      })
    }

    const validate = () => {
      if (!isEdit() && !form.value.taskCode) {
        window.$message.warning(t('project.task.timing_task_required'))
        return false
      }
      if (!form.value.startEndTime || form.value.startEndTime.length !== 2) {
        window.$message.warning(t('project.workflow.start_and_stop_time'))
        return false
      }
      if (form.value.startEndTime[0] >= form.value.startEndTime[1]) {
        window.$message.warning(t('project.task.timing_end_time_invalid'))
        return false
      }
      if (!form.value.crontab) {
        window.$message.warning(t('project.workflow.timing'))
        return false
      }
      if (form.value.warningType !== 'NONE' && !form.value.warningGroupId) {
        window.$message.warning(t('project.workflow.alarm_group'))
        return false
      }
      return true
    }

    const handlePreview = async () => {
      if (!form.value.crontab) return
      try {
        const res = await previewSchedule(
          { schedule: buildScheduleJson() },
          projectCode
        )
        previewResult.value = (res || []).map((item: any) =>
          typeof item === 'string' ? item : item.time
        )
      } catch (err) {
        previewResult.value = []
      }
    }

    const params = () => ({
      schedule: buildScheduleJson(),
      name: form.value.name.trim(),
      warningType: form.value.warningType,
      warningGroupId: form.value.warningGroupId || 0,
      failureStrategy: form.value.failureStrategy,
      workflowInstancePriority: form.value.workflowInstancePriority as any,
      workerGroup: form.value.workerGroup,
      tenantCode: form.value.tenantCode,
      environmentCode: form.value.environmentCode || -1
    })

    const handleConfirm = async () => {
      if (saving.value || !validate()) return
      saving.value = true
      try {
        const selected = props.tasks.find(
          (item) => item.code === form.value.taskCode
        )
        if (isEdit()) {
          await updateTaskSchedule(projectCode, props.row.id, {
            ...params(),
            taskDefinitionCode: form.value.taskCode as number,
            taskDefinitionVersion: selected?.version
          })
        } else {
          await createTaskSchedule(projectCode, form.value.taskCode as number, {
            ...params(),
            taskDefinitionVersion: selected?.version
          })
        }
        window.$message.success(t('project.workflow.success'))
        emit('updateList')
        emit('update:show', false)
      } finally {
        saving.value = false
      }
    }

    const close = () => emit('update:show', false)

    onMounted(() => {
      queryWorkerGroupsByProjectCode(projectCode).then((res: any) => {
        workerGroups.value = (res?.data || []).map((item: any) => ({
          label: item.workerGroup,
          value: item.workerGroup
        }))
      })
      queryTenantList().then((res: any) => {
        tenantList.value = (res || []).map((item: any) => ({
          label: item.tenantCode,
          value: item.tenantCode
        }))
      })
      listAlertGroupById().then((res: any) => {
        alertGroups.value = (res || []).map((item: any) => ({
          label: item.groupName,
          value: item.id
        }))
      })
      queryAllEnvironmentList().then((res: any) => {
        environmentList.value = (res || []).map((item: any) => ({
          label: item.name,
          value: item.code
        }))
      })
    })

    const taskOptions = () => {
      const list = props.tasks.slice()
      const row = props.row || {}
      // keep the task of the edited schedule selectable even when it is outside the loaded page
      if (
        row.id &&
        row.taskDefinitionCode &&
        !list.some((item: any) => item.code === row.taskDefinitionCode)
      ) {
        list.unshift({
          code: row.taskDefinitionCode,
          name: row.taskDefinitionName,
          taskType: row.taskDefinitionType,
          version: row.taskDefinitionVersion,
          __scheduled: false
        })
      }
      return list
    }

    return {
      t,
      saving,
      form,
      previewResult,
      workerGroups,
      tenantList,
      alertGroups,
      environmentList,
      isEdit,
      taskOptions,
      handlePreview,
      handleConfirm,
      close
    }
  },
  render() {
    const { t } = this
    return (
      <Modal
        show={this.show}
        title={this.isEdit() ? t('project.workflow.edit') : t('project.task.task_timing')}
        onCancel={this.close}
        onConfirm={this.handleConfirm}
        confirmLoading={this.saving}
      >
        <NForm label-placement='left' label-width='130'>
          <NFormItem label={t('project.task.timing_name')}>
            <NInput
              v-model:value={this.form.name}
              clearable
              maxlength={255}
              placeholder={t('project.task.timing_name_placeholder')}
            />
          </NFormItem>
          <NFormItem label={t('project.task.task_name')}>
            <NSelect
              v-model:value={this.form.taskCode}
              options={this.taskOptions().map((item: any) => ({
                label: item.__scheduled
                  ? `${item.name} (${item.taskType}) - ${t('project.task.timing_task_scheduled')}`
                  : `${item.name} (${item.taskType})`,
                value: item.code,
                disabled: item.__scheduled
              }))}
              filterable
              loading={this.taskOptionsLoading}
              placeholder={t('project.task.timing_task_required')}
            />
          </NFormItem>
          <NFormItem label={t('project.workflow.start_and_stop_time')}>
            <NDatePicker
              type='datetimerange'
              clearable
              v-model:value={this.form.startEndTime}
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
                  trigger: () => (
                    <NInput
                      readonly
                      value={this.form.crontab}
                      style={{ width: '100%' }}
                    />
                  ),
                  default: () => <Crontab v-model:value={this.form.crontab} />
                }}
              </NPopover>
              <NButton type='primary' ghost onClick={this.handlePreview}>
                {t('project.workflow.execute_time')}
              </NButton>
            </NInputGroup>
          </NFormItem>
          {this.previewResult.length > 0 && (
            <NFormItem label={t('project.workflow.next_five_execution_times')}>
              <div style='color: #666'>
                {this.previewResult.slice(0, 5).join(' , ')}
              </div>
            </NFormItem>
          )}
          <NFormItem label={t('project.workflow.timezone')}>
            <NSelect
              v-model:value={this.form.timezoneId}
              options={timezoneList.map((item) => ({
                label: item,
                value: item
              }))}
              filterable
            />
          </NFormItem>
          <NFormItem label={t('project.workflow.failure_strategy')}>
            <NRadioGroup v-model:value={this.form.failureStrategy}>
              <NSpace>
                <NRadio value='CONTINUE'>
                  {t('project.workflow.continue')}
                </NRadio>
                <NRadio value='END'>{t('project.workflow.end')}</NRadio>
              </NSpace>
            </NRadioGroup>
          </NFormItem>
          <NFormItem label={t('project.workflow.notification_strategy')}>
            <NSelect
              v-model:value={this.form.warningType}
              options={[
                { value: 'NONE', label: t('project.workflow.none_send') },
                { value: 'SUCCESS', label: t('project.workflow.success_send') },
                { value: 'FAILURE', label: t('project.workflow.failure_send') },
                { value: 'ALL', label: t('project.workflow.all_send') }
              ]}
            />
          </NFormItem>
          {this.form.warningType !== 'NONE' && (
            <NFormItem label={t('project.workflow.alarm_group')}>
              <NSelect
                v-model:value={this.form.warningGroupId}
                options={this.alertGroups}
                placeholder={t('project.workflow.please_choose')}
                filterable
                clearable
              />
            </NFormItem>
          )}
          <NFormItem label={t('project.workflow.workflow_priority')}>
            <NSelect
              v-model:value={this.form.workflowInstancePriority}
              options={['HIGHEST', 'HIGH', 'MEDIUM', 'LOW', 'LOWEST'].map(
                (item) => ({ label: item, value: item })
              )}
            />
          </NFormItem>
          <NFormItem label={t('project.workflow.worker_group')}>
            <NSelect
              v-model:value={this.form.workerGroup}
              options={this.workerGroups}
              filterable
            />
          </NFormItem>
          <NFormItem label={t('project.workflow.tenant_code')}>
            <NSelect
              v-model:value={this.form.tenantCode}
              options={this.tenantList}
              filterable
            />
          </NFormItem>
          <NFormItem label={t('project.workflow.environment_name')}>
            <NSelect
              v-model:value={this.form.environmentCode}
              options={this.environmentList}
              filterable
              clearable
            />
          </NFormItem>
        </NForm>
      </Modal>
    )
  }
})

export default TaskScheduleModal