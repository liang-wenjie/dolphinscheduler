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

package org.apache.dolphinscheduler.dao.repository.impl;

import org.apache.dolphinscheduler.dao.entity.TaskPreTask;
import org.apache.dolphinscheduler.dao.mapper.TaskPreTaskMapper;
import org.apache.dolphinscheduler.dao.repository.BaseDao;
import org.apache.dolphinscheduler.dao.repository.TaskPreTaskDao;

import org.apache.commons.collections4.CollectionUtils;

import java.util.Collection;
import java.util.Collections;
import java.util.Date;
import java.util.List;

import lombok.NonNull;

import org.springframework.stereotype.Repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;

@Repository
public class TaskPreTaskDaoImpl extends BaseDao<TaskPreTask, TaskPreTaskMapper> implements TaskPreTaskDao {

    public TaskPreTaskDaoImpl(@NonNull TaskPreTaskMapper taskPreTaskMapper) {
        super(taskPreTaskMapper);
    }

    @Override
    public List<TaskPreTask> queryByTaskCode(long taskCode) {
        return mybatisMapper.selectList(new LambdaQueryWrapper<TaskPreTask>()
                .eq(TaskPreTask::getTaskCode, taskCode)
                .orderByAsc(TaskPreTask::getSortOrder)
                .orderByAsc(TaskPreTask::getId));
    }

    @Override
    public List<TaskPreTask> queryByTaskCodes(Collection<Long> taskCodes) {
        if (CollectionUtils.isEmpty(taskCodes)) {
            return Collections.emptyList();
        }
        return mybatisMapper.selectList(new LambdaQueryWrapper<TaskPreTask>()
                .in(TaskPreTask::getTaskCode, taskCodes)
                .orderByAsc(TaskPreTask::getSortOrder)
                .orderByAsc(TaskPreTask::getId));
    }

    @Override
    public void updateByTaskCode(long taskCode, List<TaskPreTask> preTasks) {
        mybatisMapper.delete(new LambdaQueryWrapper<TaskPreTask>().eq(TaskPreTask::getTaskCode, taskCode));
        if (CollectionUtils.isEmpty(preTasks)) {
            return;
        }
        final Date now = new Date();
        for (int i = 0; i < preTasks.size(); i++) {
            final TaskPreTask preTask = preTasks.get(i);
            preTask.setId(null);
            preTask.setTaskCode(taskCode);
            preTask.setSortOrder(i);
            preTask.setCreateTime(now);
            preTask.setUpdateTime(now);
            mybatisMapper.insert(preTask);
        }
    }

    @Override
    public List<TaskPreTask> queryByPreTaskCode(long preTaskCode) {
        return mybatisMapper.selectList(new LambdaQueryWrapper<TaskPreTask>()
                .eq(TaskPreTask::getPreTaskCode, preTaskCode)
                .orderByAsc(TaskPreTask::getSortOrder)
                .orderByAsc(TaskPreTask::getId));
    }

    @Override
    public void deleteByPreTaskCode(long preTaskCode) {
        mybatisMapper.delete(new LambdaQueryWrapper<TaskPreTask>().eq(TaskPreTask::getPreTaskCode, preTaskCode));
    }
}