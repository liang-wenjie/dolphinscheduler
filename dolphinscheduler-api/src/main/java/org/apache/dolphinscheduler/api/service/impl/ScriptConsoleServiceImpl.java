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

package org.apache.dolphinscheduler.api.service.impl;

import static org.apache.dolphinscheduler.api.enums.Status.SCRIPT_CONSOLE_EXECUTE_ERROR;
import static org.apache.dolphinscheduler.api.enums.Status.SCRIPT_CONTENT_EMPTY;
import static org.apache.dolphinscheduler.api.enums.Status.SCRIPT_DATASOURCE_NOT_EXIST;
import static org.apache.dolphinscheduler.api.enums.Status.SCRIPT_DATASOURCE_REQUIRED;
import static org.apache.dolphinscheduler.api.enums.Status.SCRIPT_EXECUTE_TIMEOUT;
import static org.apache.dolphinscheduler.api.enums.Status.SCRIPT_LANGUAGE_NOT_SUPPORTED;

import org.apache.dolphinscheduler.api.enums.Status;
import org.apache.dolphinscheduler.api.exceptions.ServiceException;
import org.apache.dolphinscheduler.api.service.ProjectService;
import org.apache.dolphinscheduler.api.service.ScriptConsoleService;
import org.apache.dolphinscheduler.api.utils.Result;
import org.apache.dolphinscheduler.dao.entity.DataSource;
import org.apache.dolphinscheduler.dao.entity.User;
import org.apache.dolphinscheduler.dao.repository.DataSourceDao;
import org.apache.dolphinscheduler.plugin.datasource.api.utils.DataSourceUtils;
import org.apache.dolphinscheduler.spi.datasource.ConnectionParam;
import org.apache.dolphinscheduler.spi.enums.DbType;

import org.apache.commons.lang3.StringUtils;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import lombok.extern.slf4j.Slf4j;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
@Slf4j
public class ScriptConsoleServiceImpl extends BaseServiceImpl implements ScriptConsoleService {

    private static final int MAX_OUTPUT_CHARS = 1_000_000;
    private static final int MAX_SQL_ROWS = 500;
    private static final int MAX_SQL_CELL_CHARS = 1000;
    private static final long DEFAULT_TIMEOUT_SECONDS = 60;

    @Autowired
    private ProjectService projectService;

    @Autowired
    private DataSourceDao dataSourceDao;

    @Override
    public Result runScript(User loginUser, long projectCode, String language, String content, Integer datasourceId) {
        projectService.checkHasProjectWritePermissionThrowException(loginUser, projectCode);

        if (StringUtils.isBlank(content)) {
            throw new ServiceException(SCRIPT_CONTENT_EMPTY);
        }
        String lang = StringUtils.upperCase(StringUtils.trimToEmpty(language));
        Map<String, Object> data;
        switch (lang) {
            case "SQL":
                data = runSql(datasourceId, content);
                break;
            case "SHELL":
            case "PYTHON":
            case "JAVASCRIPT":
                data = runProcess(lang, content);
                break;
            default:
                throw new ServiceException(SCRIPT_LANGUAGE_NOT_SUPPORTED, language);
        }

        Result result = new Result();
        result.setCode(Status.SUCCESS.getCode());
        result.setMsg(Status.SUCCESS.getMsg());
        result.setData(data);
        return result;
    }

    private Map<String, Object> runProcess(String language, String content) {
        String suffix;
        List<String> command = new ArrayList<>();
        switch (language) {
            case "SHELL":
                suffix = ".sh";
                command.add(envOr("DS_SCRIPT_CONSOLE_SHELL_CMD", "bash"));
                break;
            case "PYTHON":
                suffix = ".py";
                command.add(envOr("DS_SCRIPT_CONSOLE_PYTHON_CMD", "python"));
                break;
            case "JAVASCRIPT":
                suffix = ".js";
                command.add(envOr("DS_SCRIPT_CONSOLE_NODE_CMD", "node"));
                break;
            default:
                throw new ServiceException(SCRIPT_LANGUAGE_NOT_SUPPORTED, language);
        }

        Path script = null;
        try {
            script = Files.createTempFile("ds-script-", suffix);
            Files.write(script, content.getBytes(StandardCharsets.UTF_8), StandardOpenOption.CREATE,
                    StandardOpenOption.TRUNCATE_EXISTING);
            command.add(script.toString());

            ProcessBuilder pb = new ProcessBuilder(command);
            pb.directory(script.getParent().toFile());
            long start = System.currentTimeMillis();
            Process process = pb.start();

            StreamGobbler stdout = new StreamGobbler(process.getInputStream());
            StreamGobbler stderr = new StreamGobbler(process.getErrorStream());
            stdout.start();
            stderr.start();

            long timeout = timeoutSeconds();
            boolean finished = process.waitFor(timeout, TimeUnit.SECONDS);
            if (!finished) {
                process.destroyForcibly();
                throw new ServiceException(SCRIPT_EXECUTE_TIMEOUT, timeout * 1000L);
            }
            stdout.join(2000);
            stderr.join(2000);

            Map<String, Object> data = new HashMap<>();
            data.put("exitCode", process.exitValue());
            data.put("stdout", stdout.getContent());
            data.put("stderr", stderr.getContent());
            data.put("durationMs", System.currentTimeMillis() - start);
            data.put("success", process.exitValue() == 0);
            return data;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ServiceException(SCRIPT_CONSOLE_EXECUTE_ERROR, e.getMessage());
        } catch (IOException e) {
            throw new ServiceException(SCRIPT_CONSOLE_EXECUTE_ERROR, e.getMessage());
        } finally {
            if (script != null) {
                try {
                    Files.deleteIfExists(script);
                } catch (IOException e) {
                    log.warn("Delete temp script file failed: {}", script, e);
                }
            }
        }
    }

    private Map<String, Object> runSql(Integer datasourceId, String sql) {
        if (datasourceId == null) {
            throw new ServiceException(SCRIPT_DATASOURCE_REQUIRED);
        }
        DataSource dataSource = dataSourceDao.queryById(datasourceId);
        if (dataSource == null) {
            throw new ServiceException(SCRIPT_DATASOURCE_NOT_EXIST, datasourceId);
        }

        DbType dbType = dataSource.getType();
        ConnectionParam connectionParam =
                DataSourceUtils.buildConnectionParams(dbType, dataSource.getConnectionParams());
        long start = System.currentTimeMillis();
        Map<String, Object> data = new HashMap<>();

        try (Connection conn = DataSourceUtils.getConnection(dbType, connectionParam);
             Statement statement = conn.createStatement()) {
            boolean hasResultSet = statement.execute(sql);
            if (hasResultSet) {
                readResultSet(statement, data);
            } else {
                data.put("updateCount", statement.getUpdateCount());
            }
            data.put("success", true);
            data.put("exitCode", 0);
            data.put("stdout", "");
            data.put("stderr", "");
            data.put("durationMs", System.currentTimeMillis() - start);
            return data;
        } catch (Exception e) {
            throw new ServiceException(SCRIPT_CONSOLE_EXECUTE_ERROR, e.getMessage());
        }
    }

    private void readResultSet(Statement statement, Map<String, Object> data) throws SQLException {
        List<String> columns = new ArrayList<>();
        List<Map<String, Object>> rows = new ArrayList<>();
        try (ResultSet rs = statement.getResultSet()) {
            ResultSetMetaData meta = rs.getMetaData();
            int columnCount = meta.getColumnCount();
            for (int i = 1; i <= columnCount; i++) {
                columns.add(meta.getColumnLabel(i));
            }
            while (rs.next() && rows.size() < MAX_SQL_ROWS) {
                Map<String, Object> row = new LinkedHashMap<>();
                for (int i = 1; i <= columnCount; i++) {
                    Object value = rs.getObject(i);
                    row.put(columns.get(i - 1), value == null ? null : truncate(value.toString()));
                }
                rows.add(row);
            }
        }
        data.put("columns", columns);
        data.put("rows", rows);
    }

    private static String truncate(String value) {
        if (value == null) {
            return null;
        }
        return value.length() <= MAX_SQL_CELL_CHARS ? value : value.substring(0, MAX_SQL_CELL_CHARS);
    }

    private static String envOr(String key, String defaultValue) {
        String value = System.getenv(key);
        return StringUtils.isBlank(value) ? defaultValue : value;
    }

    private static long timeoutSeconds() {
        String value = System.getenv("DS_SCRIPT_CONSOLE_TIMEOUT_SECONDS");
        if (StringUtils.isBlank(value)) {
            return DEFAULT_TIMEOUT_SECONDS;
        }
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException e) {
            return DEFAULT_TIMEOUT_SECONDS;
        }
    }

    /**
     * Read an input stream in a background thread so stdout/stderr never block the process.
     */
    private static class StreamGobbler extends Thread {

        private final InputStream inputStream;
        private final StringBuilder content = new StringBuilder();

        private StreamGobbler(InputStream inputStream) {
            this.inputStream = inputStream;
            setDaemon(true);
        }

        @Override
        public void run() {
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(inputStream, StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (content.length() < MAX_OUTPUT_CHARS) {
                        content.append(line).append(System.lineSeparator());
                    }
                }
            } catch (IOException e) {
                content.append("[" ).append(e.getMessage()).append("]");
            }
        }

        private String getContent() {
            return content.toString();
        }
    }
}
