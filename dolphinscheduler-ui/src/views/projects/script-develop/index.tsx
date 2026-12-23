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

import { defineComponent, h, onMounted } from 'vue'
import type { CSSProperties } from 'vue'
import { useI18n } from 'vue-i18n'
import {
  NSpace,
  NButton,
  NInput,
  NSelect,
  NDataTable,
  NTag,
  NSpin,
  NEllipsis,
  NEmpty
} from 'naive-ui'
import Card from '@/components/card'
import MonacoEditor from '@/components/monaco-editor'
import ButtonLink from '@/components/button-link'
import { useScript } from './use-script'
import type { ScriptLanguage } from '@/service/modules/script-console/types'

const outputPreStyle: CSSProperties = {
  margin: '8px 0 0',
  padding: '8px',
  background: 'var(--n-merged-table-color, #f5f5f5)',
  border: '1px solid var(--n-border-color, #eee)',
  borderRadius: '4px',
  whiteSpace: 'pre-wrap',
  wordBreak: 'break-all',
  fontSize: '12px',
  lineHeight: '1.6',
  maxHeight: '220px',
  overflow: 'auto'
}

export default defineComponent({
  name: 'projects-script-develop',
  setup() {
    const { t } = useI18n()
    const {
      variables,
      init,
      newScript,
      selectScript,
      changeLanguage,
      save,
      run,
      clearOutput,
      LANG_MONACO
    } = useScript()

    const langOptions = [
      { label: t('script_console.shell'), value: 'SHELL' },
      { label: t('script_console.python'), value: 'PYTHON' },
      { label: t('script_console.javascript'), value: 'JAVASCRIPT' },
      { label: t('script_console.sql'), value: 'SQL' }
    ]

    const dsOptions = variables.datasources.map((item) => ({
      label: item.name,
      value: item.id
    }))

    const scriptColumns = [
      {
        title: '#',
        key: 'index',
        width: 50,
        render: (_row: any, index: number) => index + 1
      },
      {
        title: t('script_console.name'),
        key: 'alias',
        render: (row: any) =>
          h(
            ButtonLink,
            { onClick: () => selectScript(row) },
            {
              default: () => h(NEllipsis, null, () => row.alias)
            }
          )
      },
      {
        title: t('script_console.language'),
        key: 'language',
        width: 90,
        render: (row: any) => row.language
      }
    ]

    const outputColumns = (variables.output?.columns || []).map((column) => ({
      title: column,
      key: column
    }))

    onMounted(init)

    return {
      t,
      variables,
      langOptions,
      dsOptions,
      scriptColumns,
      outputColumns,
      newScript,
      selectScript,
      changeLanguage,
      save,
      run,
      clearOutput,
      LANG_MONACO
    }
  },
  render() {
    const { t, variables } = this
    const output = variables.output

    return (
      <NSpace vertical>
        <Card title={t('script_console.title')}>
          <NSpace justify='space-between' wrap>
            <NSpace wrap>
              <NInput
                v-model={[variables.active.fileName, 'value']}
                placeholder={t('script_console.name_tips')}
                size='small'
                style={{ width: '220px' }}
              />
              <NSelect
                v-model={[variables.active.language, 'value']}
                options={this.langOptions}
                size='small'
                style={{ width: '130px' }}
                onUpdateValue={(value: ScriptLanguage) =>
                  this.changeLanguage(value)
                }
              />
              {variables.active.language === 'SQL' && (
                <NSelect
                  v-model={[variables.datasourceId, 'value']}
                  options={this.dsOptions}
                  placeholder={t('script_console.select_datasource')}
                  size='small'
                  clearable
                  style={{ width: '200px' }}
                />
              )}
            </NSpace>
            <NSpace>
              <NButton size='small' onClick={this.newScript}>
                {t('script_console.new_script')}
              </NButton>
              <NButton
                size='small'
                type='primary'
                loading={variables.saving}
                onClick={this.save}
              >
                {t('script_console.save')}
              </NButton>
              <NButton
                size='small'
                type='primary'
                loading={variables.running}
                onClick={this.run}
              >
                {t('script_console.run')}
              </NButton>
            </NSpace>
          </NSpace>
        </Card>

        <div
          style={{
            display: 'flex',
            gap: '12px',
            alignItems: 'flex-start'
          }}
        >
          <div style={{ width: '240px', flex: 'none' }}>
            <Card title={t('script_console.title')}>
              <NSpin show={variables.listLoading}>
                {variables.scripts.length ? (
                  <NDataTable
                    columns={this.scriptColumns}
                    data={variables.scripts}
                    size='small'
                    striped
                    rowKey={(row: any) => row.fullName}
                  />
                ) : (
                  <NEmpty />
                )}
              </NSpin>
            </Card>
          </div>

          <div style={{ flex: 1, minWidth: 0 }}>
            <NSpace vertical>
              <Card title={t('script_console.content')}>
                <MonacoEditor
                  key={variables.active.language}
                  v-model={[variables.active.content, 'value']}
                  height='340px'
                  options={{
                    language: this.LANG_MONACO[variables.active.language]
                  }}
                />
              </Card>

              {output && (
                <Card title={t('script_console.output')}>
                  <NSpace vertical>
                    <NSpace wrap>
                      <NTag type={output.success ? 'success' : 'error'}>
                        {output.success
                          ? t('script_console.success')
                          : t('script_console.failed')}
                      </NTag>
                      <span>
                        {t('script_console.exit_code')}: {output.exitCode}
                      </span>
                      <span>
                        {t('script_console.duration')}: {output.durationMs} ms
                      </span>
                      <NButton text size='small' onClick={this.clearOutput}>
                        {t('script_console.clear')}
                      </NButton>
                    </NSpace>

                    {output.stdout && (
                      <pre style={outputPreStyle}>{output.stdout}</pre>
                    )}
                    {output.stderr && (
                      <pre
                        style={{
                          ...outputPreStyle,
                          color: '#d03050'
                        }}
                      >
                        {output.stderr}
                      </pre>
                    )}

                    {output.rows && output.rows.length > 0 && (
                      <NDataTable
                        columns={this.outputColumns}
                        data={output.rows}
                        size='small'
                        striped
                        maxHeight='220px'
                      />
                    )}
                    {typeof output.updateCount === 'number' && (
                      <span>
                        {t('script_console.update_count')}: {output.updateCount}
                      </span>
                    )}
                  </NSpace>
                </Card>
              )}
            </NSpace>
          </div>
        </div>
      </NSpace>
    )
  }
})
