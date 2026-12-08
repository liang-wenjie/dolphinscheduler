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
import { NButton, NSelect, NSpace, NText } from 'naive-ui'
import { useI18n } from 'vue-i18n'
import Modal from '@/components/modal'
import {
  queryTaskPreTasks,
  queryTaskDefinitionListPaging,
  updateTaskPreTasks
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
 * Configure the pre-tasks of a task definition.
 *
 * <p>A pre-task is a property of the task: it runs before the task and does not depend on any
 * workflow, so it also applies when the task is run standalone.
 */
export default defineComponent({
  name: 'task-pre-task-modal',
  props,
  emits: ['update:show', 'refresh'],
  setup(props, context) {
    const { t } = useI18n()
    const loading = ref(false)
    const saving = ref(false)
    const selected = ref<any[]>([])
    const options = ref<any[]>([])

    const loadOptions = () => {
      queryTaskDefinitionListPaging(
        { pageNo: 1, pageSize: 500, taskExecuteType: 'BATCH' },
        { projectCode: props.projectCode }
      )
        .then((res: any) => {
          const list = res?.totalList || []
          options.value = list
            .filter((item: any) => item.taskCode !== props.row?.taskCode)
            .map((item: any) => ({
              label: `${item.taskName} (${item.taskType} v${item.taskVersion})`,
              value: item.taskCode,
              name: item.taskName,
              taskType: item.taskType,
              version: item.taskVersion
            }))
        })
        .catch(() => {})
    }

    const loadSelected = () => {
      const code = props.row?.taskCode
      if (!props.show || !code) return
      loading.value = true
      queryTaskPreTasks(props.projectCode, code)
        .then((res: any) => {
          const list = Array.isArray(res) ? res : []
          selected.value = list.map((item: any) => ({
            label: `${item.name} (${item.taskType} v${item.version})`,
            value: item.code,
            name: item.name,
            taskType: item.taskType,
            version: item.version
          }))
        })
        .finally(() => {
          loading.value = false
        })
    }

    watch(
      () => [props.show, props.row?.taskCode],
      ([show]) => {
        if (show) {
          loadOptions()
          loadSelected()
        }
      },
      { immediate: true }
    )

    const onSelect = (values: number[]) => {
      const current = new Map(selected.value.map((item) => [item.value, item]))
      const next = values
        .map((value) => current.get(value) || options.value.find((item) => item.value === value))
        .filter(Boolean)
      selected.value = next as any[]
    }

    const move = (index: number, offset: number) => {
      const target = index + offset
      if (target < 0 || target >= selected.value.length) return
      const list = [...selected.value]
      const [item] = list.splice(index, 1)
      list.splice(target, 0, item)
      selected.value = list
    }

    const onSave = () => {
      const code = props.row?.taskCode
      if (!code) return
      saving.value = true
      updateTaskPreTasks(
        props.projectCode,
        code,
        selected.value.map((item) => item.value)
      )
        .then(() => {
          window.$message.success(t('project.task.pre_task_saved'))
          context.emit('refresh')
          context.emit('update:show', false)
        })
        .finally(() => {
          saving.value = false
        })
    }

    return () => (
      <Modal
        show={props.show}
        title={t('project.task.pre_tasks')}
        width='720px'
        confirmText={t('project.task.pre_task_save')}
        confirmLoading={saving.value}
        onConfirm={onSave}
        onCancel={() => context.emit('update:show', false)}
      >
        <NSpace vertical size={12}>
          <NText depth={3}>{t('project.task.pre_task_tip')}</NText>
          <NSelect
            multiple
            filterable
            loading={loading.value}
            value={selected.value.map((item) => item.value)}
            options={options.value}
            placeholder={t('project.task.pre_task_select')}
            onUpdateValue={onSelect}
            maxTagCount={3}
          />
          <div style='border: 1px solid var(--n-border-color); border-radius: 3px; padding: 8px'>
            {selected.value.length ? (
              selected.value.map((item, index) => (
                <div
                  style='display: flex; align-items: center; justify-content: space-between; padding: 4px 0'
                  key={item.value}
                >
                  <span>{`[${index + 1}] ${item.name}`}</span>
                  <NSpace size={4}>
                    <NButton
                      size='tiny'
                      quaternary
                      disabled={index === 0}
                      onClick={() => move(index, -1)}
                    >
                      {t('project.task.pre_task_move_up')}
                    </NButton>
                    <NButton
                      size='tiny'
                      quaternary
                      disabled={index === selected.value.length - 1}
                      onClick={() => move(index, 1)}
                    >
                      {t('project.task.pre_task_move_down')}
                    </NButton>
                  </NSpace>
                </div>
              ))
            ) : (
              <NText depth={3}>{t('project.task.pre_task_empty')}</NText>
            )}
          </div>
        </NSpace>
      </Modal>
    )
  }
})