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
import {
  NButton,
  NForm,
  NFormItem,
  NInput,
  NModal,
  NSelect,
  NSpace,
  NSpin
} from 'naive-ui'
import { useRoute } from 'vue-router'
import { runTaskDefinition } from '@/service/modules/task-definition'
import { queryAllWorkerGroups } from '@/service/modules/worker-groups'
import { queryTenantList } from '@/service/modules/tenants'

/**
 * A dialog to run a standalone task definition without any workflow instance.
 */
const RunStandaloneModal = defineComponent({
  name: 'run-standalone-modal',
  props: {
    show: { type: Boolean, default: false },
    row: { type: Object, default: () => ({}) }
  },
  emits: ['confirm', 'cancel'],
  setup(props, { emit }) {
    const { t } = useI18n()
    const route = useRoute()
    const projectCode = Number(route.params.projectCode)

    const loading = ref(false)
    const submitting = ref(false)
    const workerGroups = ref<any[]>([])
    const tenants = ref<any[]>([])
    const form = ref({
      workerGroup: 'default',
      tenantCode: 'default',
      startParams: '',
      dryRun: 0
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
        if (props.row?.workerGroup) {
          form.value.workerGroup = props.row.workerGroup
        }
      } finally {
        loading.value = false
      }
    }

    watch(
      () => props.show,
      (show) => {
        if (show) {
          form.value = {
            workerGroup: props.row?.workerGroup || 'default',
            tenantCode: 'default',
            startParams: '',
            dryRun: 0
          }
          loadOptions()
        }
      }
    )

    const handleConfirm = async () => {
      if (submitting.value) return
      submitting.value = true
      try {
        await runTaskDefinition(projectCode, props.row.taskCode, {
          version: props.row.taskVersion,
          workerGroup: form.value.workerGroup,
          tenantCode: form.value.tenantCode,
          startParams: form.value.startParams || undefined,
          dryRun: form.value.dryRun
        })
        emit('confirm')
      } finally {
        submitting.value = false
      }
    }

    return { t, loading, submitting, workerGroups, tenants, form, handleConfirm }
  },
  render() {
    const {
      t,
      loading,
      submitting,
      workerGroups,
      tenants,
      form,
      handleConfirm
    } = this

    return (
      <NModal
        show={this.show}
        title={t('project.task.run_standalone')}
        preset='card'
        style={{ width: '520px' }}
        onUpdateShow={(show: boolean) => !show && this.$emit('cancel')}
      >
        <NSpin show={loading}>
          <NForm label-placement='left' label-width='100'>
            <NFormItem label={t('project.task.worker_group')}>
              <NSelect
                v-model={[form.workerGroup, 'value']}
                options={workerGroups.map((item: any) => ({
                  label: item,
                  value: item
                }))}
              />
            </NFormItem>
            <NFormItem label={t('project.task.tenant_code')}>
              <NSelect v-model={[form.tenantCode, 'value']} options={tenants} />
            </NFormItem>
            <NFormItem label={t('project.task.startup_parameter')}>
              <NInput
                v-model={[form.startParams, 'value']}
                type='textarea'
                placeholder='{"key":"value"}'
              />
            </NFormItem>
          </NForm>
        </NSpin>
        <template slot='footer'>
          <NSpace justify='end'>
            <NButton onClick={() => this.$emit('cancel')}>
              {t('project.task.cancel')}
            </NButton>
            <NButton type='primary' loading={submitting} onClick={handleConfirm}>
              {t('project.task.confirm')}
            </NButton>
          </NSpace>
        </template>
      </NModal>
    )
  }
})

export default RunStandaloneModal
