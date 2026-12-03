# DolphinScheduler 开发部署手册

本文整合自 `D:\projects\服务器运维\docs\dolphinscheduler\` 下的部署记录与升级手册，适用于将本仓库 `D:\projects\dolphinscheduler` 的源码构建后部署/升级到三节点集群。后续 AI 或运维人员按本文顺序执行，不要跳过备份、哈希校验、迁移完整性核验或启动验收。

## 固定约束

- 源码目录：`D:\projects\dolphinscheduler`。
- 发行包：`dolphinscheduler-dist\target\apache-dolphinscheduler-dev-SNAPSHOT-bin.tar.gz`。
- 远端发行包：`/opt/dolphinscheduler/releases/apache-dolphinscheduler-dev-SNAPSHOT-bin.tar.gz`。
- 数据库专用账号：`dolphinscheduler`。服务进程实际由 `root` 启动（历史文档记为 `dolphinscheduler` 用户，二者不一致时按实际启动账号启停，详见第三节）。
- 数据库凭据：`/etc/dolphinscheduler/datasource.env`，权限 `0600 dolphinscheduler:dolphinscheduler`。
- **禁止**把 PostgreSQL 管理员账号/密码、SSH 密码写进 YAML、Git、命令历史或本文档。凭据通过受控环境变量或未提交的 `.hosts` 提供。
- ZooKeeper：`bigdata01:2181,bigdata02:2181,bigdata03:2181`（对应 `192.168.0.231/232/233`）。
- 节点角色：`bigdata01`（192.168.0.231）运行 API、Alert；三台均运行 Master、Worker。PostgreSQL 16 位于 `bigdata01`。
- 安装根目录固定 `/opt/dolphinscheduler/`；不删除 `releases/`、`backups/` 与 PostgreSQL 数据。
- PostgreSQL 不为升级做例行重启；先停 DS 服务、备份、再迁移库。

## 集群拓扑

| 组件            | bigdata01 | bigdata02 | bigdata03 | 端口  |
| --------------- | --------- | --------- | --------- | ----- |
| PostgreSQL 16   | 是        | 否        | 否        | 5432  |
| ZooKeeper 3.8.2 | 是        | 是        | 是        | 2181  |
| API Server      | 是        | 否        | 否        | 12345 |
| Alert Server    | 是        | 否        | 否        | 50052 |
| Master Server   | 是        | 是        | 是        | 5678  |
| Worker Server   | 是        | 是        | 是        | 1234  |

所有节点：CentOS 7.9、Java 8、`dolphinscheduler` 运行用户（UID 1001）、约 22GB 可用空间。若 `bigdata01` 存在 Docker 网桥导致服务注册成 `172.30.0.1`，需在各服务 `conf/common.properties` 设置 `dolphin.scheduler.network.interface.preferred=ens33`。

本地主机名 `bigdata0x` 可能不解析，SSH 直接用 IP：`192.168.0.231/232/233`。

## 一、构建发行包

在 `D:\projects\dolphinscheduler` 执行：

```powershell
$env:Path = 'E:\Git\bin;' + $env:Path
$env:MAVEN_OPTS = '-Xmx2g'
.\mvnw.cmd package -Pstaging '-DskipTests' '-Dcheckstyle.skip=true' '-Dspotless.check.skip=true'
Get-Item .\dolphinscheduler-dist\target\apache-dolphinscheduler-dev-SNAPSHOT-bin.tar.gz
Get-FileHash .\dolphinscheduler-dist\target\apache-dolphinscheduler-dev-SNAPSHOT-bin.tar.gz -Algorithm SHA256
git log -1 --oneline
```

**必须使用 `-Pstaging`**：默认构建 `build.assembly.skip=true`，只产生很小的 jar，不能部署。记录字节数、SHA-256 与源码提交号；不要假设同名 `dev-SNAPSHOT` 包内容一致。

## 二、升级前预检与备份

1. 确认 ZooKeeper 三台监听 `2181`，三台可用空间够容纳约 1.5GB 包及解压内容。
2. 查询所有 DS 服务状态。
3. 在 `bigdata01` 用专用环境文件备份元数据（`psql/pg_dump` 不自动读 `SPRING_DATASOURCE_PASSWORD`，需映射为 `PGPASSWORD`）：

```bash
source /etc/dolphinscheduler/datasource.env
export PGPASSWORD="$SPRING_DATASOURCE_PASSWORD"
backup=/opt/dolphinscheduler/backups/dolphinscheduler-$(date +%Y%m%d-%H%M%S).dump
/opt/postgresql16/bin/pg_dump -w -h bigdata01 -U dolphinscheduler -Fc -d dolphinscheduler -f "$backup"
sha256sum "$backup"
ls -lh "$backup"
unset PGPASSWORD
```

备份必须非零且能算出 SHA-256，否则停止升级排障。

## 三、停止服务

顺序严格为：`bigdata01` API/Alert → 三台 Worker → 三台 Master。

> **实际环境说明**：当前集群的 DS 进程是由 `root` 启动的（`ps -ef` 可见 api/master/worker 的 java 进程属主为 root），而历史文档写的是 `dolphinscheduler` 用户。启停必须与实际启动账号一致，否则 `daemon.sh` 的 PID 文件归属不匹配、可能停不干净或起不来。因此**按实际情况用 root 直接调用 `dolphinscheduler-daemon.sh`**；`dolphinscheduler-daemon.sh` 文件本身归属 `dolphinscheduler:dolphinscheduler` 不影响 root 执行。

```bash
/opt/dolphinscheduler/bin/dolphinscheduler-daemon.sh stop api-server       # bigdata01
/opt/dolphinscheduler/bin/dolphinscheduler-daemon.sh stop alert-server     # bigdata01
/opt/dolphinscheduler/bin/dolphinscheduler-daemon.sh stop worker-server    # 三台
/opt/dolphinscheduler/bin/dolphinscheduler-daemon.sh stop master-server    # 三台
```

确认无残留 Java 进程：`ps -ef | grep -i '[d]olphinscheduler'`（只看 `org.apache.dolphinscheduler.*` 的 java 进程，postgres 连接进程不算）。

## 四、分发与哈希校验

上传三台到同一路径：

```text
/opt/dolphinscheduler/releases/apache-dolphinscheduler-dev-SNAPSHOT-bin.tar.gz
```

大包一次只传一台；不要在上一次 SFTP 未结束时重试或并发续传（同名文件可能被并发追加损坏）。每台传完先核对字节数（`stat -c %s`），再校验：

```bash
sha256sum /opt/dolphinscheduler/releases/apache-dolphinscheduler-dev-SNAPSHOT-bin.tar.gz
```

三台 SHA-256 必须与本地完全一致；不一致则删除该台文件、单独完整重传，不得解压未通过校验的包。

## 五、覆盖部署并保留配置

每台节点先备份旧配置，再解压新包并恢复配置目录：

```bash
cd /opt/dolphinscheduler
backup=releases/config-backup-$(date +%Y%m%d-%H%M%S)
mkdir -p "$backup"
cp -a api-server/conf "$backup/api-server-conf"
cp -a master-server/conf "$backup/master-server-conf"
cp -a worker-server/conf "$backup/worker-server-conf"
cp -a alert-server/conf "$backup/alert-server-conf"
cp -a bin/env "$backup/bin-env"

tar -xzf releases/apache-dolphinscheduler-dev-SNAPSHOT-bin.tar.gz --strip-components=1
rm -rf api-server/conf master-server/conf worker-server/conf alert-server/conf bin/env
cp -a "$backup/api-server-conf" api-server/conf
cp -a "$backup/master-server-conf" master-server/conf
cp -a "$backup/worker-server-conf" worker-server/conf
cp -a "$backup/alert-server-conf" alert-server/conf
cp -a "$backup/bin-env" bin/env

find /opt/dolphinscheduler -type f -name '*.sh' -exec sed -i 's/\r$//' {} +
chown -R dolphinscheduler:dolphinscheduler /opt/dolphinscheduler
```

Windows 包脚本带 CRLF，不转换会报 `/bin/bash^M: bad interpreter`。核对四份 `application.yaml` 的 ZooKeeper 串、`bin/env/dolphinscheduler_env.sh` 是否 `source /etc/dolphinscheduler/datasource.env`；密码不写进 YAML（用 `${SPRING_DATASOURCE_PASSWORD}` 占位符）。

## 六、数据库 Schema 升级

只在 `bigdata01` 执行：

```bash
find /opt/dolphinscheduler/tools/bin -type f -name '*.sh' -exec sed -i 's/\r$//' {} +
chmod 755 /opt/dolphinscheduler/tools/bin/*.sh
su -s /bin/bash dolphinscheduler -c '/opt/dolphinscheduler/tools/bin/upgrade-schema.sh'
```

成功标志：日志出现 `upgrade DolphinScheduler finished`。

### 历史半迁移处理规则

升级脚本按版本依次执行 `dolphinscheduler_ddl.sql`、`dolphinscheduler_ddl_post.sql`、`dolphinscheduler_dml.sql`。若已存在的对象导致失败，工具不回滚也不继续后续脚本；不得仅因首个对象存在就改 `t_ds_version`。处理顺序：

1. 保持停机，确认有效备份。
2. 阅读源码对应版本、PostgreSQL 目录下全部 ddl/ddl_post/dml。
3. 用 `information_schema`、`pg_indexes`、`pg_constraint`、`to_regclass()` 逐项核对实际状态。
4. 缺失 DDL 用幂等语句补齐（`ADD COLUMN IF NOT EXISTS`、`CREATE INDEX IF NOT EXISTS`）。
5. 仅当该版本全部 DDL/后置 DDL/DML 实际完成后，才条件化更新版本：

```sql
UPDATE t_ds_version
SET version = '<目标版本>'
WHERE id = 1 AND version = '<当前版本>'
  AND <已验证对象存在的条件>;
```

6. 再次执行 `upgrade-schema.sh`。

本环境已发现的 3.3.2 后置迁移遗漏字段（任何历史库都要核对）：

```sql
ALTER TABLE t_ds_schedules
    ADD COLUMN IF NOT EXISTS misfire_policy smallint NOT NULL DEFAULT 2,
    ADD COLUMN IF NOT EXISTS trigger_type smallint NOT NULL DEFAULT 0;
```

> 注意：这两个字段属于 3.3.2，不应错误放入 3.5.0。

## 七、启动顺序与验收

三台先启动 Master、Worker；确认后只在 `bigdata01` 启动 API、Alert。按实际启动账号用 root 直接调用（见第三节说明）：

```bash
/opt/dolphinscheduler/bin/dolphinscheduler-daemon.sh start master-server   # 三台
/opt/dolphinscheduler/bin/dolphinscheduler-daemon.sh start worker-server   # 三台
/opt/dolphinscheduler/bin/dolphinscheduler-daemon.sh start api-server      # 仅 bigdata01
/opt/dolphinscheduler/bin/dolphinscheduler-daemon.sh start alert-server    # 仅 bigdata01
```

验收清单：

```bash
# 每台节点
bin/dolphinscheduler-daemon.sh status master-server
bin/dolphinscheduler-daemon.sh status worker-server
ss -lnt | grep -E ':5678|:1234'

# bigdata01
bin/dolphinscheduler-daemon.sh status api-server
bin/dolphinscheduler-daemon.sh status alert-server
ss -lnt | grep -E ':12345|:50052|:50053'
curl -fsS http://bigdata01:12345/dolphinscheduler/actuator/health
```

健康端点须返回 `UP` 且 `db` 组件 `UP`。最后在 Web UI 验证工作流定义分页、调度列表与一次实际任务提交；mapper 缺列错误优先查该字段所属历史版本 `ddl_post` 是否遗漏。

入口：`http://bigdata01:12345/dolphinscheduler/ui`。

## 运维辅助脚本

源仓库 `D:\projects\服务器运维\scripts\` 提供三个脚本（部署时可复制到目标机执行，凭据由环境变量注入）：

- `initialize_dolphinscheduler_postgresql.sh`：在 `bigdata01` 创建专用角色与数据库、生成 `/etc/dolphinscheduler/datasource.env`（`POSTGRES_ADMIN_PASSWORD` 由安全渠道注入）。
- `sync_dolphinscheduler_pg_password.sh`：角色密码轮换/库恢复后，用凭据文件同步数据库角色密码。
- `inspect_dolphinscheduler_task_instances.sh`：查询最近 20 条任务实例（含 host、执行路径、日志路径），用于任务分发排障。

调用范式：

```bash
export POSTGRES_ADMIN_PASSWORD='<通过安全渠道提供>'
bash scripts/initialize_dolphinscheduler_postgresql.sh
unset POSTGRES_ADMIN_PASSWORD
```

## UI 静态包（可选热更新）

运维仓库还有预构建的 UI 静态包，用于只更新前端、不重新构建 whole 包：

- `dolphinscheduler-ui-dist-20260821.tar.gz`
- `dolphinscheduler-ui-dist-20260821-style.tar.gz`
- 解压目录 `ui-dist-new/`

用法：解压后覆盖 `/opt/dolphinscheduler/api-server/ui/`（先备份旧 UI），属主 `dolphinscheduler:dolphinscheduler`。此方式仅替换静态资源，不涉及后端与 schema，无需停服务（刷新浏览器缓存即可生效）。

## 构建缺陷：发行包内服务主 jar 为旧版（2026-11-20 实测）

**现象**：`-Pstaging` 构建成功、发行包 SHA-256 三台一致，但部署后 `alert-server` 启动即崩溃：

```
BeanDefinitionStoreException: class path resource
[org/apache/dolphinscheduler/common/model/BaseHeartBeatTask.class] cannot be opened
```

**根因**：`assembly-plugins.sh` 在构建最后一步重新 `tar -zcf` 打包时，把 dist stage 目录里正确的服务主 jar 又替换回了各模块 `target/` 下的旧版本。实测对比：

| jar                                                            | 来源       | 大小  | md5           | 是否含问题类                                               |
| -------------------------------------------------------------- | ---------- | ----- | ------------- | ---------------------------------------------------------- |
| `alert-server/target/*.jar`（模块编译产物，被错误打进 tar）    | target     | 57286 | `5bc1c047...` | 含 `AlertHeartbeatTask` → 引用已删除的 `BaseHeartBeatTask` |
| `dist/target/.../alert-server/libs/*.jar`（正确的 staged jar） | dist stage | 54816 | `7e5f7b23...` | 无问题类                                                   |

`api-server` / `master-server` / `worker-server` 的主 jar 同样被打成旧版，但只有 Alert 触发了兼容问题。

**处置（部署后必查）**：解压后逐台核对四类服务主 jar 是否含已删除类的引用；发现旧 jar 时，用 dist stage 目录里的正确 jar 覆盖（先备份旧文件），属主设为 `dolphinscheduler:dolphinscheduler`，再重启对应服务：

```bash
# 在构建机找到正确 jar
dolphinscheduler-dist/target/apache-dolphinscheduler-dev-SNAPSHOT-bin/alert-server/libs/dolphinscheduler-alert-server-dev-SNAPSHOT.jar
# 上传到目标机 alert-server/libs/ 覆盖后重启 alert-server
```

**根本修复**：修正 `dolphinscheduler-dist/src/main/assembly/assembly-plugins.sh` 的重新打包逻辑，使其不回退服务主 jar。

## 断点续传陷阱：小文件覆盖大文件会失败

`server_ops.py upload` 的续传逻辑在远端文件比本地大时直接报错；本次两次踩坑：

1. 首次上传大包时远端已有旧包，append 模式生成"旧包头+新包尾"的混合文件——大小相同但 SHA-256 不符。**必须先删除远端同名文件再完整上传**（文档已强调）。
2. 用较小的正确 jar（54816）覆盖较大的旧 jar（57286）时同样失败。**先 `rm` 远端文件再 upload**。

任何上传后都必须核对 SHA-256，不能只看字节数。

## 常见故障排查

| 现象                                                        | 检查                                                         | 处理                                                                                  |
| ----------------------------------------------------------- | ------------------------------------------------------------ | ------------------------------------------------------------------------------------- |
| 上传慢/中断                                                 | 本地与远端 `stat -c %s`、SFTP 日志                           | 可续传上传，从远端已有字节继续                                                        |
| `Socket is closed`                                          | Paramiko/SFTP 日志                                           | 降为逐台传输，保留远端部分文件续传                                                    |
| Master/Worker 未注册                                        | `ss -lnt \| grep 2181`、ZK 日志                              | 四份 YAML 均为三节点串，核对主机名解析                                                |
| API 启动失败                                                | `api-server/logs`、JDBC URL、角色、密码                      | 验证 PG 5432 可达，运行 schema 工具                                                   |
| `password authentication failed`                            | `datasource.env` 权限、是否独立 `source`、角色密码一致性     | 执行 `sync_..._pg_password.sh` 后重启 API/Alert/Master                                |
| `/bin/bash^M: bad interpreter`                              | `file bin/dolphinscheduler-daemon.sh`                        | `find ... -name '*.sh' -exec sed -i 's/\r$//' {} +`                                   |
| 注册成 `172.*` Docker 地址                                  | 日志注册地址、`ip -4 -o addr show`                           | 各服务 `common.properties` 设 `preferred=ens33` 后重启                                |
| `Permission denied` 写 logs                                 | `stat` 检查归属                                              | `chown -R dolphinscheduler:dolphinscheduler` 后以专用用户启动                         |
| 无法连库                                                    | `pg_isready -h bigdata01 -p 5432`                            | 检查 `postgresql.conf`/`pg_hba.conf`/防火墙                                           |
| 任务报 default 租户                                         | Worker `application.yaml` 的 `tenant.default-tenant-enabled` | 需要用内置租户则在全部 Worker 设 `true` 并重启                                        |
| `TaskInstanceLogPath is empty`                              | 任务实例 host 对应 Worker 日志 `[TI-<ID>]`                   | 创建 `/tmp/dolphinscheduler/exec`，属主 `dolphinscheduler:dolphinscheduler`，权限 750 |
| SQL 任务 `ClassNotFoundException: com.mysql.cj.jdbc.Driver` | Worker `libs/mysql-connector-java-8.0.16.jar`                | 将验证过的驱动部署到三台 Worker libs，校验 SHA-256 后重启 Worker                      |

## 重新部署流程

1. 停四类服务并确认无残留 Java 进程。
2. 备份 PostgreSQL 元数据；未备份不得删库。
3. 保留 `releases/` 中已校验的发行包。
4. 删除安装内容时仅删服务目录/配置/日志，避免误删 `releases/` 与数据库。
5. 解压新包，写入数据库与 ZooKeeper 配置，执行 schema 升级。
6. 按启动顺序启动并完成验收清单。

---

> 源文档（只读参考）：`D:\projects\服务器运维\docs\dolphinscheduler\源码升级部署文档.md`、`三节点PostgreSQL与ZooKeeper部署记录.md`。本文为整合版，落地时以源文档细节为准。
