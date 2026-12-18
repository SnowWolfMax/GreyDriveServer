# CloudLith

单机云盘服务端，自带 Web 管理后台。只依赖 JDK 21，一个 fat jar 启动即可使用；无需预装数据库、缓存、对象存储、Docker 或任何外部中间件。服务、API 与管理后台共用 **20020** 端口，登录支持 TOTP 二次验证。

## 功能

- Web 管理后台：登录/注册、文件浏览、分片上传进度、分享、回收站、版本、预览、标签、日志、系统统计、个人设置
- 二次验证：TOTP（认证器 App）+ 一次性恢复码，默认强制启用
- 认证与用户：注册、登录（JWT）、refresh token 自动轮换、登录设备管理、资料与密码修改
- 目录管理：新建、列表、重命名、移动、面包屑、软删除
- 文件管理：分片上传、断点续传、秒传（SHA-256 去重）、Range 下载、下载链路带宽压缩（gzip）
- 回收站：软删除、恢复、彻底删除、清空、超期自动清理
- 搜索筛选：关键字、类型、扩展名、大小、标签、收藏、时间范围
- 标签与收藏
- 最近访问
- 分享链接：提取码（只存哈希）、有效期（可永不过期）、权限、目录分享
- 版本历史：列表、指定版本下载、回滚
- 预览：图片缩略图、文本预览
- 操作日志：查询、CSV/JSON 导出
- 安全加固：登录失败锁定、可选全局限流、注册开关、密码策略、安全响应头、IP 黑白名单、上传扩展名限制、Swagger 开关
- 运维诊断：存活/就绪检查、只读诊断、慢请求日志、文件完整性校验、存储巡检（`scrub`）、备份（`backup`）、离线账号救援 CLI
- 系统接口：健康检查、系统信息、存储统计、诊断信息

## 环境要求

- JDK 21 或更高版本
- 首次运行目录必须可写

## 构建

```bash
mvn clean package
```

产物：`target/CloudLith.jar`。

> 当前沙箱环境通过代理访问 Maven 仓库，构建命令为
> `mvn -s maven-settings.xml clean package`。`maven-settings.xml` 仅为该环境准备，正常环境无需使用。

## 启动

```bash
java -jar CloudLith.jar
```

- 服务 / API / 管理后台：**20020**（`server.port`，同一端口）
- 独立管理端口（`cloudlith.admin.port`，默认 80）：**默认关闭**

管理后台与服务同源，直接访问 `http://服务器IP:20020/`。需要调整端口时：

```bash
java -jar CloudLith.jar --server.port=9000
```

如需恢复独立的管理端口，启用 `cloudlith.admin.enabled=true` 并设置 `cloudlith.admin.port`。

启动后日志会打印实际端口与访问地址，例如：

```
 CloudLith 已启动
 服务/API:   http://127.0.0.1:20020/  http://10.0.0.5:20020/
 Swagger:    http://10.0.0.5:20020/swagger-ui/index.html
 OpenAPI:    http://10.0.0.5:20020/v3/api-docs
 工作目录:   /opt/cloudlith
 数据目录:   /opt/cloudlith/data
 日志文件:   /opt/cloudlith/data/logs/cloudlith.log
```

`127.0.0.1` 仅本机可用，后面的局域网 IP 供其他设备访问；两个地址都能用。

- Web 后台：`http://服务器IP:20020/`
- 服务 / API：`http://服务器IP:20020/api/v1/...`
- Swagger UI：`:20020/swagger-ui/index.html`
- OpenAPI JSON：`:20020/v3/api-docs`

## 首次运行自动创建

所有路径相对**启动时的工作目录**，首次启动自动创建，重复启动不会覆盖已有配置：

```
config/application.yml                    # 默认配置（已存在则跳过）
data/db/cloudlith.mv.db                   # H2 数据库
data/storage/blobs/<aa>/<bb>/<sha256>     # 文件内容
data/chunks/<uploadId>/<index>.part       # 上传分片
data/thumbnails/<sha256>/<size>.jpg       # 缩略图缓存
data/tmp/                                 # 合并临时文件
data/secrets/jwt.key                      # JWT 密钥（首次生成，权限 600）
data/logs/cloudlith.log                   # 运行日志
```

把 jar 复制到新目录再运行，相当于一个全新实例；数据不会自动跟随 jar 移动。

已有 `config/application.yml` 时不会覆盖已有配置项；升级后新增的配置键会按新版本默认值自动补齐，已有值保持不变。

## 配置

编辑 `config/application.yml` 后重启生效。常用项：

| 配置项 | 默认值 | 说明 |
|---|---|---|
| `server.port` | 20020 | 服务 / API / 管理后台监听端口 |
| `server.address` | 0.0.0.0 | 监听地址 |
| `cloudlith.admin.port` | 80 | 独立管理端口（仅在 `cloudlith.admin.enabled=true` 时生效） |
| `cloudlith.admin.enabled` | false | 是否额外监听独立管理端口 |
| `cloudlith.data-dir` | ./data | 数据根目录 |
| `cloudlith.chunk-size` | 8388608 | 分片大小（8 MiB） |
| `cloudlith.max-file-size` | 2147483648 | 单文件上限（2 GiB） |
| `cloudlith.security.jwt-ttl` | PT24H | 登录令牌有效期 |
| `cloudlith.security.jwt-secret-file` | ./data/secrets/jwt.key | JWT 密钥文件 |
| `cloudlith.security.share-access-ttl` | PT30M | 分享访问令牌有效期 |
| `cloudlith.security.mfa-required` | true | 是否强制所有用户绑定 TOTP |
| `cloudlith.security.mfa-challenge-ttl` | PT5M | 登录二次验证挑战有效期 |
| `cloudlith.security.mfa-issuer` | CloudLith | 认证器显示的发行方 |
| `cloudlith.security.trusted-proxies` | 空 | 可信反向代理 IP 白名单（为空时不采信 X-Forwarded-For） |
| `cloudlith.upload.session-ttl` | PT24H | 上传会话有效期 |
| `cloudlith.recycle.retention` | P30D | 回收站保留天数 |
| `cloudlith.share.default-ttl` | 不配置=永不过期 | 分享默认有效期 |
| `cloudlith.share.code-required` | true | 未指定提取码时是否自动生成 |
| `cloudlith.preview.text-max-bytes` | 1048576 | 文本预览上限 |
| `cloudlith.preview.thumbnail-sizes` | 256,1024 | 缩略图边长 |
| `cloudlith.pagination.default-size` | 20 | 默认页大小 |
| `cloudlith.pagination.max-size` | 100 | 最大页大小 |
| `cloudlith.cleanup.enabled` | true | 是否启用定时清理 |
| `cloudlith.cleanup.chunk-interval` | PT10M | 过期分片扫描间隔 |
| `cloudlith.cleanup.recycle-interval` | PT1H | 回收站清理间隔 |
| `cloudlith.download.compression.enabled` | true | 下载时按 Accept-Encoding 做 gzip 带宽压缩 |
| `cloudlith.download.compression.min-size` | 1024 | 小于该字节数的文件不做带宽压缩 |
| `cloudlith.download.compression.gzip-level` | 6 | gzip 等级 1–9（越大越小越慢） |

## 数据备份与恢复

1. 停止服务（保证 H2 文件一致）。
2. 备份整个 `data/` 与 `config/`：

```bash
tar czf cloudlith-backup-$(date +%F).tgz config data
```

3. 恢复：停止服务，解压覆盖到工作目录，再启动。

`data/secrets/jwt.key` 必须一并备份；丢失后虽然数据仍在，但已签发的令牌会全部失效（需要重新登录）。

## 升级

1. 备份 `config/` 与 `data/`。
2. 用新 jar 替换旧 jar。
3. 保留原 `config/` 与 `data/` 启动。Flyway 自动迁移表结构，迁移记录见 `flyway_schema_history`。

## 常见问题

| 现象 | 处理 |
|---|---|
| 端口被占用 | 修改 `server.port` 后重启 |
| 管理端口启动失败（Permission denied） | 默认已关闭独立管理端口；如启用，需 root 或 `setcap cap_net_bind_service=+ep $(which java)` |
| 登录后要求绑定二次验证 | 用 Google Authenticator 等 App 扫描页面二维码并输入 6 位验证码 |
| `Database may be already in use` | 同一数据目录只能启动一个实例 |
| 启动报权限错误 | 确认启动目录可读写 |
| 上传返回 413 | 文件超过 `cloudlith.max-file-size` |
| 缩略图/文本预览返回 415 | 文件类型不支持预览 |
| 重启后数据像“清空”了 | 很可能换了工作目录；数据相对于启动目录 |
| 分享链接打不开 | 分享已取消、已过期，或提取码错误 |

## 文档

- API 交互文档：启动后访问 `/swagger-ui/index.html` 或 `/v3/api-docs`
