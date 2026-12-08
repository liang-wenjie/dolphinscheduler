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

package org.apache.dolphinscheduler.api.dto.task;

import org.apache.dolphinscheduler.common.enums.ReleaseState;

import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * A workflow that references a task definition, used by the task center to show where a task is used and
 * whether the workflow still pins an old task version.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TaskDefinitionReference {

    private long taskDefinitionCode;

    /**
     * The task version pinned by the workflow.
     */
    private int taskDefinitionVersion;

    /**
     * The current version of the task definition.
     */
    private int latestTaskDefinitionVersion;

    private long workflowDefinitionCode;

    private String workflowDefinitionName;

    private int workflowDefinitionVersion;

    private ReleaseState releaseState;

    /**
     * Names of the tasks which are the upstream of this task inside the workflow, ordered by definition code.
     */
    private List<String> upstreamTaskNames;

    /**
     * Whether the workflow pins an old task version and can be upgraded.
     */
    public boolean isUpgradable() {
        return taskDefinitionVersion < latestTaskDefinitionVersion;
    }
}
