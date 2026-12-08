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

package org.apache.dolphinscheduler.dao.entity;

import org.apache.dolphinscheduler.common.enums.ReleaseState;

import java.util.Date;
import java.util.List;
import java.util.Map;

import lombok.Data;

@Data
public class TaskMainInfo {

    private long id;

    private String taskName;

    private long taskCode;

    private int taskVersion;

    private String taskType;

    /**
     * create time
     */
    private Date taskCreateTime;

    /**
     * update time
     */
    private Date taskUpdateTime;

    private long projectCode;

    private long processDefinitionCode;

    private int processDefinitionVersion;

    private String processDefinitionName;

    private ReleaseState processReleaseState;

    /**
     * upstreamTaskMap(k:code,v:name)
     */
    private Map<Long, String> upstreamTaskMap;

    private long upstreamTaskCode;

    private String upstreamTaskName;

    /**
     * The names of the pre-tasks configured on the task definition itself, not the upstream nodes of
     * a workflow. A pre-task must succeed before the task can run, even for a standalone run.
     */
    private List<String> preTaskNames;
}
