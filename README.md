# LiteOSS

一个用 Spring Boot、MySQL 和 Redis 实现的对象存储服务。用户和 Bucket 权限由 LiteOSS 管理。MySQL 存对象元数据和操作状态，Redis 存登录 Token，文件内容可以写入本地磁盘或 S3 兼容存储。

## 本机分布式集群

需要 JDK 21、Docker Compose 和 OpenSSL。

```bash
./mvnw -DskipTests package
./deploy/cluster-up.sh
```

打开 <http://localhost:8081>。脚本创建两台 LiteOSS 应用实例、三台配置三副本的 Garage 存储节点和同源 HTTP 入口。集群使用独立的 MySQL、Redis、持久卷和随机凭据，凭据保存在被 Git 忽略的 `.env.cluster` 中。如果端口已有应用，指定 `LITEOSS_HTTP_PORT=18081 ./deploy/cluster-up.sh`。停止集群时可以保留卷与数据：

```bash
docker compose --env-file .env.cluster stop
```

Compose 所有节点运行在同一台电脑上。存储节点全部重启或重建后，可重跑启动脚本以重新连接三个节点。MySQL、Redis、入口和物理主机各只有一个实例。线上部署模板在 [deploy/kubernetes.yaml](deploy/kubernetes.yaml)。

## 对象状态与接口

- 上传先在 MySQL 预留一个 `UPLOADING` 对象，存储确认 SHA-256 后再提交 `READY`。只有 `READY` 对象对用户可见。同 Bucket 的对象 Key 由数据库唯一约束保护。
- 删除先提交 `DELETING`，再删除文件和元数据。存储暂不可用时返回 `503`，后台任务会继续处理。后台使用 MySQL 的行锁和 `SKIP LOCKED`，多个实例可以同时领任务。超过 15 分钟仍未完成的上传进入清理。
- 上述流程有两次数据库提交。实例异常退出时，待处理记录和内部存储 Key 仍保存在 MySQL。遇到连接超时等结果不确定的故障，运维仍需定期核对 S3 与 MySQL，以处理远端延迟完成或历史孤儿对象。
- 对象分页接口为 `GET /api/buckets/{bucketId}/objects/page?limit=50&before=<nextBefore>`，响应为 `{items, nextBefore}`。旧列表接口继续返回数组，超过 1,000 条时提示改用分页接口。浏览器已使用分页接口。
- 单次上传默认限制为 64 MiB，请求为 65 MiB。每个实例同时处理 8 个上传，超过该数的请求返回 `429`。调整上限时要同步检查应用临时盘容量和代理配置。当前上传由应用中转并在临时磁盘上暂存，分片上传、预签名直传、断点续传需要另行实现。
- REST API 沿用 LiteOSS 自己的 Bucket 和对象资源结构。S3 协议用于服务端访问后端存储。

## 本地磁盘模式与既有数据迁移

本地开发可以继续用 `LOCAL`，通过环境变量提供原数据库的密码。默认读取项目目录下的 `data/objects`：

```bash
read -rs DB_PASSWORD
export DB_PASSWORD
./mvnw spring-boot:run
```

迁移已有环境时，先备份 MySQL 和文件目录，停止对该库和目录的旧实例写入，并准备独立的私有 S3 Bucket。S3 访问凭据由 AWS SDK 默认凭据链提供。在原磁盘文件可读的机器上，配置 `DB_URL`、`DB_USERNAME`、`DB_PASSWORD`、`LITEOSS_STORAGE_ROOT`、`AWS_REGION`、`LITEOSS_S3_BUCKET`。自定义 S3 地址额外设置 `LITEOSS_S3_ENDPOINT`，按后端要求设置 `LITEOSS_S3_PATH_STYLE=true`。

```bash
java -jar target/liteoss-0.0.1-SNAPSHOT.jar --spring.profiles.active=distributed,migration
```

V3 迁移把既有数据库记录识别为 `LOCAL/READY`。迁移程序逐对象校验大小和已有摘要，把内容写入 S3 的 `objects/<storageKey>`，成功后更新该行的存储后端。旧文件保留。中断后可用相同配置重新执行，已迁移的记录会跳过。如果仍有本地对象，`distributed` 模式会拒绝接受业务流量。割接前通过新实例抽样下载并比较摘要。回退时先停写，按配套的数据库和磁盘备份恢复。已在切换后发生的写入需要先导出和合并，不能直接回退旧数据库。

## 生产部署

Kubernetes 清单提供两个应用副本、跨节点调度、滚动更新、PodDisruptionBudget、资源约束、探针和临时磁盘配额。先将镜像推入企业镜像仓库，并在清单中替换示例镜像地址。用专用的生产 MySQL、Redis 和 S3 实例，准备如下对象再应用清单：

| Kubernetes 配置来源 | 变量 |
| --- | --- |
| ConfigMap `liteoss-config` | `DB_URL`、`DB_USERNAME`、`REDIS_HOST`、`REDIS_PORT`、`REDIS_SSL`、`AWS_REGION`、`LITEOSS_S3_BUCKET` |
| Secret `liteoss-secrets` | `DB_PASSWORD`、`REDIS_PASSWORD`，需要时设置 `REDIS_USERNAME` |
| S3 访问身份 | 优先由运行平台注入短期凭据。使用 Kubernetes 工作负载身份时，按平台配置 ServiceAccount 和投射凭据。使用兼容存储时也可由 Secret 注入 `AWS_ACCESS_KEY_ID` 与 `AWS_SECRET_ACCESS_KEY` |
| 自定义 S3 端点 | `LITEOSS_S3_ENDPOINT` 必须是 HTTPS，必要时开启 `LITEOSS_S3_PATH_STYLE`。明文开关仅给本机 Compose 使用 |

生产 S3 Bucket 应按环境独立、禁止公开访问、启用服务端加密，并给应用最小权限。AWS S3 配置需要 Bucket 的 `s3:ListBucket` 来支持健康检查，以及 `objects/*` 下的 `s3:GetObject`、`s3:PutObject`、`s3:DeleteObject`。如果启用版本控制，删除当前版本的策略、非当前版本回收和保留周期需要由存储管理员配置。[AWS S3 安全最佳实践](https://docs.aws.amazon.com/AmazonS3/latest/userguide/security-best-practices.html)

通过 TLS 入口代理页面和 API。只将 8081 接到入口。模板的 NetworkPolicy 将 8082 限制在 `monitoring` 命名空间，使用时按监控部署位置调整，并确认 CNI 执行网络策略。应用有 `/livez` 和 `/readyz`，后者检查 MySQL、Redis 和对象桶可达性。监控可采集 HTTP 延迟和错误、`liteoss_storage_failures_total`、`liteoss_storage_repairs_total`、连接池和 JVM 指标。文件写入、删除和修复日志包含内部标识，可接入集中日志系统。

生产上线前需要根据预期数据量与并发设定容量、SLO 和告警阈值，验证 MySQL/Redis 故障切换、备份恢复、临时盘饱和、跨机器存储故障和滚动升级。对公网服务还需按组织要求配置登录与注册限流、身份管理和访问审计，确认配额、保留策略与灾备需求。
