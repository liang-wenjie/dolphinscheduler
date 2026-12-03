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

import java.util.HashMap;
import java.util.Map;

import lombok.Getter;

import com.baomidou.mybatisplus.annotation.EnumValue;

/**
 * What a schedule triggers.
 *
 * <p>Historically a schedule could only trigger a workflow definition. To let a task definition be
 * scheduled on its own, a schedule now carries the target type.
 */
@Getter
public enum ScheduleTargetType {

    /**
     * The schedule triggers a workflow definition (legacy behaviour).
     */
    WORKFLOW(0, "workflow"),

    /**
     * The schedule triggers a standalone task definition.
     */
    TASK(1, "task"),
    ;

    @EnumValue
    private final int code;

    private final String descp;

    private static final Map<Integer, ScheduleTargetType> TYPE_MAP = new HashMap<>();

    static {
        for (ScheduleTargetType type : ScheduleTargetType.values()) {
            TYPE_MAP.put(type.code, type);
        }
    }

    ScheduleTargetType(int code, String descp) {
        this.code = code;
        this.descp = descp;
    }

    public static ScheduleTargetType of(Integer code) {
        if (code == null) {
            return WORKFLOW;
        }
        final ScheduleTargetType type = TYPE_MAP.get(code);
        return type == null ? WORKFLOW : type;
    }
}
