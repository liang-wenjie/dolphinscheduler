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

package org.apache.dolphinscheduler.api.service;

import org.apache.dolphinscheduler.api.utils.Result;
import org.apache.dolphinscheduler.dao.entity.User;

/**
 * Script console service: run ad-hoc scripts (shell / python / javascript / sql) for
 * development testing. Scripts themselves are persisted as resource center files by the
 * frontend; this service only handles the "run test" execution.
 */
public interface ScriptConsoleService {

    /**
     * Run a script snippet and return its output.
     *
     * @param loginUser    login user
     * @param projectCode  project code
     * @param language     script language: SHELL / PYTHON / JAVASCRIPT / SQL
     * @param content      script content
     * @param datasourceId datasource id, required when language is SQL
     */
    Result runScript(User loginUser, long projectCode, String language, String content, Integer datasourceId);
}
