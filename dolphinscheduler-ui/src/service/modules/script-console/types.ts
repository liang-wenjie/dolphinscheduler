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

export type ScriptLanguage = 'SHELL' | 'PYTHON' | 'JAVASCRIPT' | 'SQL'

export interface ScriptRunReq {
  language: ScriptLanguage
  content: string
  datasourceId?: number
}

export interface ScriptRunResult {
  success: boolean
  exitCode: number
  stdout: string
  stderr: string
  durationMs: number
  columns?: string[]
  rows?: Array<Record<string, string | null>>
  updateCount?: number
}

export interface ScriptFile {
  fullName: string
  alias: string
  fileName: string
  language: ScriptLanguage
  updateTime?: string
}
