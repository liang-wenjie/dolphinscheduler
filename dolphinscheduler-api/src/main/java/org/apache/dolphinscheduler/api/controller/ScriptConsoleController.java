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

package org.apache.dolphinscheduler.api.controller;

import static org.apache.dolphinscheduler.api.enums.Status.SCRIPT_CONSOLE_EXECUTE_ERROR;

import org.apache.dolphinscheduler.api.exceptions.ApiException;
import org.apache.dolphinscheduler.api.service.ScriptConsoleService;
import org.apache.dolphinscheduler.api.utils.Result;
import org.apache.dolphinscheduler.common.constants.Constants;
import org.apache.dolphinscheduler.dao.entity.User;

import lombok.extern.slf4j.Slf4j;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.Parameters;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;

@Tag(name = "SCRIPT_CONSOLE_TAG")
@RestController
@ConditionalOnProperty(name = "script-console.enabled", havingValue = "true")
@RequestMapping("projects/{projectCode}/script-console")
@Slf4j
public class ScriptConsoleController extends BaseController {

    @Autowired
    private ScriptConsoleService scriptConsoleService;

    @Operation(summary = "runScript", description = "RUN_SCRIPT_CONSOLE_NOTES")
    @Parameters({
            @Parameter(name = "language", description = "SCRIPT_LANGUAGE", required = true,
                    schema = @Schema(implementation = String.class, allowableValues = {"SHELL", "PYTHON", "JAVASCRIPT", "SQL"})),
            @Parameter(name = "content", description = "SCRIPT_CONTENT", required = true,
                    schema = @Schema(implementation = String.class)),
            @Parameter(name = "datasourceId", description = "SCRIPT_DATASOURCE_ID",
                    schema = @Schema(implementation = Integer.class))
    })
    @PostMapping(value = "/run")
    @ResponseStatus(HttpStatus.OK)
    @ApiException(SCRIPT_CONSOLE_EXECUTE_ERROR)
    public Result runScript(@Parameter(hidden = true) @RequestAttribute(value = Constants.SESSION_USER) User loginUser,
                            @Parameter(name = "projectCode", description = "PROJECT_CODE", required = true)
                            @PathVariable long projectCode,
                            @RequestParam("language") String language,
                            @RequestParam("content") String content,
                            @RequestParam(value = "datasourceId", required = false) Integer datasourceId) {
        return scriptConsoleService.runScript(loginUser, projectCode, language, content, datasourceId);
    }
}
