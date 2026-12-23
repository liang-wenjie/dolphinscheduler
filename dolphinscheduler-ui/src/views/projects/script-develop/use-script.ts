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

import { reactive } from 'vue'
import { useRoute } from 'vue-router'
import { useI18n } from 'vue-i18n'
import { useUserStore } from '@/store/user/user'
import {
  queryResourceListPaging,
  queryBaseDir,
  onlineCreateResource,
  updateResourceContent,
  viewResource,
  createDirectory
} from '@/service/modules/resources'
import { authedDatasource } from '@/service/modules/data-source'
import { runScript } from '@/service/modules/script-console'
import type {
  ScriptFile,
  ScriptLanguage,
  ScriptRunResult
} from '@/service/modules/script-console/types'

const SCRIPT_DIR_NAME = 'script-develop'

const SUFFIX_LANG: Record<string, ScriptLanguage> = {
  sh: 'SHELL',
  py: 'PYTHON',
  js: 'JAVASCRIPT',
  sql: 'SQL'
}

const LANG_SUFFIX: Record<ScriptLanguage, string> = {
  SHELL: 'sh',
  PYTHON: 'py',
  JAVASCRIPT: 'js',
  SQL: 'sql'
}

const LANG_MONACO: Record<ScriptLanguage, string> = {
  SHELL: 'shell',
  PYTHON: 'python',
  JAVASCRIPT: 'javascript',
  SQL: 'sql'
}

const TEMPLATES: Record<ScriptLanguage, string> = {
  SHELL: '#!/bin/bash\n\necho "hello shell"\n',
  PYTHON: 'print("hello python")\n',
  JAVASCRIPT: 'console.log("hello javascript")\n',
  SQL: 'SELECT 1;\n'
}

const joinPath = (base: string, dir: string) =>
  `${base.replace(/\/+$/, '')}/${dir}`

const suffixOf = (fileName: string) => {
  const idx = fileName.lastIndexOf('.')
  return idx >= 0 ? fileName.substring(idx + 1).toLowerCase() : ''
}

export function useScript() {
  const route = useRoute()
  const { t } = useI18n()
  const userStore = useUserStore()

  const variables = reactive({
    projectCode: Number(route.params.projectCode),
    baseDir: '',
    scriptDir: '',
    scripts: [] as ScriptFile[],
    listLoading: false,
    saving: false,
    running: false,
    output: null as null | ScriptRunResult,
    datasources: [] as Array<{ id: number; name: string }>,
    datasourceId: null as number | null,
    active: {
      fullName: '',
      fileName: '',
      language: 'SHELL' as ScriptLanguage,
      content: '',
      isNew: true
    }
  })

  const detectLanguage = (fileName: string): ScriptLanguage => {
    return SUFFIX_LANG[suffixOf(fileName)] || 'SHELL'
  }

  const loadDatasources = async () => {
    const userInfo = userStore.getUserInfo as { id: number }
    if (!userInfo?.id) {
      return
    }
    try {
      const res = await authedDatasource({ userId: userInfo.id })
      variables.datasources = (res || []).map(
        (item: { id: number; name: string }) => ({
          id: item.id,
          name: item.name
        })
      )
    } catch (e) {
      // datasource list is optional for non-SQL scripts
      variables.datasources = []
    }
  }

  const loadScripts = async () => {
    if (!variables.scriptDir) {
      return
    }
    variables.listLoading = true
    try {
      const res = await queryResourceListPaging({
        type: 'FILE',
        tenantCode: '',
        fullName: variables.scriptDir,
        pageNo: 1,
        pageSize: 100
      })
      const list = (res?.totalList || []) as Array<{
        alias: string
        fileName: string
        fullName: string
        directory: boolean
        updateTime?: string
      }>
      variables.scripts = list
        .filter(
          (item) => !item.directory && SUFFIX_LANG[suffixOf(item.fileName)]
        )
        .map((item) => ({
          fullName: item.fullName,
          alias: item.alias,
          fileName: item.fileName,
          language: detectLanguage(item.fileName),
          updateTime: item.updateTime
        }))
    } catch (e) {
      variables.scripts = []
    } finally {
      variables.listLoading = false
    }
  }

  const init = async () => {
    try {
      const baseDir = await queryBaseDir({ type: 'FILE' })
      variables.baseDir = baseDir || ''
      variables.scriptDir = joinPath(variables.baseDir, SCRIPT_DIR_NAME)
    } catch (e) {
      variables.scriptDir = ''
    }
    await Promise.all([loadScripts(), loadDatasources()])
  }

  const resetActive = (language: ScriptLanguage) => {
    variables.active = {
      fullName: '',
      fileName: '',
      language,
      content: TEMPLATES[language],
      isNew: true
    }
    variables.output = null
  }

  const newScript = () => {
    resetActive(variables.active.language)
  }

  const selectScript = async (script: ScriptFile) => {
    try {
      const res = await viewResource({
        fullName: script.fullName,
        tenantCode: '',
        skipLineNum: 0,
        limit: -1
      })
      variables.active = {
        fullName: script.fullName,
        fileName: script.fileName,
        language: script.language,
        content: res?.content || '',
        isNew: false
      }
      variables.output = null
    } catch (e) {
      window.$message.error(t('script_console.load_failed'))
    }
  }

  const changeLanguage = (language: ScriptLanguage) => {
    variables.active.language = language
    if (variables.active.isNew && !variables.active.content) {
      variables.active.content = TEMPLATES[language]
    }
  }

  const ensureScriptDir = async () => {
    try {
      await createDirectory({
        type: 'FILE',
        pid: -1,
        name: SCRIPT_DIR_NAME,
        currentDir: variables.baseDir
      })
    } catch (e) {
      // directory may already exist; ignore and continue saving the file
    }
  }

  const save = async () => {
    const { fileName, language, content, isNew, fullName } = variables.active
    if (!fileName?.trim()) {
      window.$message.warning(t('script_console.name_tips'))
      return
    }
    if (!content?.trim()) {
      window.$message.warning(t('script_console.content_empty_tips'))
      return
    }
    variables.saving = true
    try {
      const suffix = LANG_SUFFIX[language]
      const baseName = fileName.trim().replace(/\.[^.]+$/, '')
      if (isNew) {
        await ensureScriptDir()
        await onlineCreateResource({
          type: 'FILE',
          pid: -1,
          fileName: baseName,
          suffix,
          content,
          currentDir: variables.scriptDir
        })
        await loadScripts()
        const created = variables.scripts.find(
          (item) => item.fileName === `${baseName}.${suffix}`
        )
        variables.active.fullName = created?.fullName || ''
        variables.active.fileName = created?.fileName || `${baseName}.${suffix}`
        variables.active.isNew = false
      } else {
        await updateResourceContent({ fullName, tenantCode: '', content })
        await loadScripts()
      }
      window.$message.success(t('script_console.save_success'))
    } finally {
      variables.saving = false
    }
  }

  const run = async () => {
    const { language, content } = variables.active
    if (!content?.trim()) {
      window.$message.warning(t('script_console.content_empty_tips'))
      return
    }
    if (language === 'SQL' && !variables.datasourceId) {
      window.$message.warning(t('script_console.datasource_required_tips'))
      return
    }
    variables.running = true
    try {
      const res = await runScript(variables.projectCode, {
        language,
        content,
        datasourceId:
          language === 'SQL' ? variables.datasourceId || undefined : undefined
      })
      variables.output = res as ScriptRunResult
    } finally {
      variables.running = false
    }
  }

  const clearOutput = () => {
    variables.output = null
  }

  return {
    variables,
    init,
    newScript,
    selectScript,
    changeLanguage,
    save,
    run,
    clearOutput,
    LANG_MONACO,
    LANG_SUFFIX
  }
}
