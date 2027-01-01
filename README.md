# 安家守护 · 独居老人居家安全监护平台

基于 Spring Boot 和原生微信小程序的本地演示项目。通过老人、家属、社区网格员和管理员之间的协作，演示从监测、告警、派单、处置、反馈到归档和统计的完整流程。三类角色共用一个小程序，管理员也在小程序操作。

**适用范围**　毕业设计、开发联调和本地演示。请使用虚构资料。系统只提供站内通知，不会自动联系急救机构。按课程要求保留了 MD5 密码摘要和共用初始演示密码，其中包含管理员账号。请勿复用其他系统密码、接入真实个人资料或开放公网访问。

[快速启动](#快速启动) · [配置说明](#配置说明) · [小程序预览](#小程序预览) · [测试与运维](#测试与运维) · [常见问题](#常见问题) · [系统使用说明书](docs/03-开发实现/系统使用说明书.md)

## 功能和角色

| 角色 | 演示账号 | 权限和主要功能 |
| --- | --- | --- |
| 个人用户 USER | 本人 `elder01`、家属 `family01`、`family02`、权限对照 `outside1` | 本人或获授权的老人档案、联系人、家属邀请、SOS、健康记录与趋势、服药提醒、平安打卡、处置反馈。未绑定账号不可查看其他老人 |
| 网格员 WORKER | `worker01`、`worker02` | 在分派及服务范围内接单、转派申请、记录处置、上传照片、巡访签到、上报异常 |
| 平台管理员 ADMIN | `admin01`、`admin02` | 账号启停、档案审核、派单和复核、设备模拟与凭据管理、规则配置、超时跟踪、日志及日月统计 |

公开注册只创建个人用户。三类账号均支持登录、恢复会话、修改个人资料和密码、查看消息、退出。示例流程可先用 `elder01` 求助，切换 `worker01` 接单并提交处置，使用 `family01` 查看通知并反馈，再由 `admin01` 复核和查看统计。误报等涉及独立复核的场景可用第二位管理员。

## 运行环境和依赖

使用支持 Linux 容器的 Docker 引擎、BuildKit 和 `docker compose` 命令，需支持 `up --wait`、服务健康依赖与 profiles。已验证 Windows x64、Docker Engine 29.7.2（linux/amd64）、Compose v5.4.0。脚本采用 Compose V2 命令形式。提供 macOS/Linux 脚本，未在 ARM 和独立 Compose 2.x 环境实测。建议预留 4 核、8 GiB 内存、20 GiB 磁盘和额外备份空间。

- 运行前用 `docker version`、`docker compose version` 检查引擎与编排工具，确保 Docker 可读写项目目录。宿主机无需 Java、Maven、数据库、Node、npm 或其他开发运行时。
- 可以直接下载 ZIP。使用 Git 克隆时需要能访问此私有仓库的 GitHub 账号。桌面预览的唯一额外客户端是微信开发者工具，小程序基础库配置为 `3.4.5`。无该工具时可运行全部容器化接口和页面脚本测试。
- 首次构建需能访问镜像仓库与 Maven 仓库。脚本自动下载以下依赖。运行小程序使用原生 WXML、WXSS、JS，无需下载 UI 组件、构建 npm 或安装前端编译器。

| 用途 | 版本与获取位置 |
| --- | --- |
| MySQL、迁移、账号初始化和备份 | `docker.io/library/mysql:8.0.45` |
| Redis、配置生成和缓存备份 | `docker.io/library/redis:7.4.7-alpine` |
| 后端构建、测试与源码检查 | `docker.io/library/maven:3.9.11-eclipse-temurin-17` |
| Java 17 运行与附件备份 | `docker.io/library/eclipse-temurin:17.0.18_8-jre-jammy` |
| 本地后端镜像 | [server/Dockerfile](server/Dockerfile) 多阶段构建生成 `localhost/elder-guard/api:1.1.0` |
| 预览代理和页面脚本测试 | `docker.io/library/node:22.20.0-alpine3.22` |
| Java 依赖 | Spring Boot 3.5.16、MyBatis Spring Boot Starter 3.0.5。Web、校验、Redis、Actuator、MySQL Connector/J 和测试依赖由 [pom.xml](server/pom.xml) 及父工程管理 |
| 可选的界面排版检查 | [layout.Dockerfile](deploy/layout.Dockerfile) 构建 `localhost/elder-guard/layout-test:1.0.0`，在上述 Node 镜像内下载 Chromium、中文字体、puppeteer-core 24.24.1、htmlparser2 10.0.0。浏览器和字体版本跟随镜像内的 Alpine 软件源 |

## 快速启动

1. 在 GitHub 仓库选择 **Code → Download ZIP**，解压并进入含 `docker-compose.yml`、`.env.example`、`.env.test.example` 的根目录。也可在有权限的 Git 客户端中克隆。

```sh
git clone https://github.com/SunMingze001/elder-guard.git
cd elder-guard
```

2. 默认配置无需先编辑文件。请在能输入文字的终端中，按操作系统任选一组命令。端口冲突、网络受限时先看下方配置说明。

**Windows PowerShell**

```powershell
.\guard.cmd start
.\guard.cmd health
.\guard.cmd accounts
```

**macOS / Linux**

```sh
sh guard.sh start
sh guard.sh health
sh guard.sh accounts
```

3. **首次启动会停在设密提示处。** 为八个演示账号输入一次本地统一密码并回车。使用 10 至 64 位可见 ASCII 字符，至少一个英文字母和一个数字，不含空格。输入时屏幕没有星号或字符，属于正常现象。请自行保管密码。仓库没有默认密码或预计算的业务密码摘要，脚本也不会把输入写入 `.env` 或小程序。
4. 查看 `docker compose ps`，应有 `mysql`、`redis`、`api` 三个服务均为 `healthy`。健康检查返回成功，`accounts` 显示八个 `ACTIVE`。账号可直接登录，无需逐个领取临时密码。以后每个账号可以独立改密，重复启动会保留已有密码。
5. 打开小程序，或先调用以下验证命令。它会再询问一次刚设置的密码，依次模拟小程序登录、检查角色首页和个人资料并退出。只用于八个账号仍共用初始密码的演示库。

```sh
docker compose run --rm --no-deps -e DEMO_CHECK=1 ui-test
```

默认接口为 `http://127.0.0.1:18080/api/v1`。项目没有浏览器首页。运行 `start` 已完成配置、构建、数据初始化、迁移、设密及启动。如需排查其中一步，可按顺序执行等价命令。

```sh
docker compose -f deploy/env.yml run --rm envgen
docker compose config --quiet
docker compose build api
docker compose stop api
docker compose up -d --wait mysql redis
docker compose run --rm migrate
docker compose run --rm --no-deps credentials setup
docker compose up -d --wait
docker compose ps
docker compose exec -T api java Probe
```

直接运行 `docker compose up` 会跳过配置生成、迁移和设密。若中途退出，重新运行 `start`。仅当八个预置身份的编号、账号名、启用状态和待初始化状态全部匹配且摘要为空时，才会提示统一设密。旧库若只有部分账号待领取，按[账号凭据与迁移说明](docs/03-开发实现/账号凭据设计与迁移.md)处理。

## 配置说明

需要改端口、库名或镜像源时，首次启动前在根目录运行一次生成器，再用编辑器修改本地文件。

```sh
docker compose -f deploy/env.yml run --rm envgen
```

生成器从 [.env.example](.env.example) 和 [.env.test.example](.env.test.example) 创建缺失的 `.env` 和 `.env.test`，为各服务分别生成随机密码。已存在的文件会被保留并移除废弃的 `DEMO_PASSWORD` 行。不要把带 `CHANGE_ME` 的模板直接用作配置。普通部署用 `.env`，自动化用 `.env.test`，两者不要共用凭据。更改后重跑相应的 `start` 或 `test`，留意终端已有的同名环境变量可能覆盖文件值。

| 位置或变量 | 默认值 | 何时修改及具体内容 |
| --- | --- | --- |
| `API_PORT` | 主库 18080，测试 18081 | 选择空闲端口，两个环境不要相同。容器内部固定 8080，主库仅绑定回环地址。重跑 start 会同步模拟器端口 |
| `PREVIEW_IP`、`PREVIEW_PORT` | 主库 127.0.0.1、18086 | 仅手机预览时把 IP 改为电脑当前 Wi-Fi 的局域网 IPv4。端口冲突时换空闲端口，重新运行 preview |
| `TZ` | Asia/Shanghai | 保持默认。MySQL 默认 +08:00，服务端和 JDBC 使用 UTC，界面及业务自然日按上海时间处理 |
| `DB_HOST`、`DB_PORT` | mysql、3306 | 使用 Compose 内置 MySQL 时保持不变。不要填宿主机地址 |
| `MYSQL_DATABASE`、`MYSQL_USER` | elder_guard、guard_app | 可在首次建库前调整，建议使用英文字母、数字、下划线。应用账号与 root 分离 |
| `MYSQL_PASSWORD`、`MYSQL_ROOT_PASSWORD` | 分别随机生成 | 服务连接和运维专用，不能用来登录小程序。已有数据卷需保留原配置，改文件不会修改库内密码 |
| `REDIS_HOST`、`REDIS_PORT`、`REDIS_PASSWORD` | redis、6379、随机密码 | 内网服务名及端口保持默认。Redis 口令只允许字母、数字、下划线、短横线 |
| `WX_MODE`、`WX_APP_ID`、`WX_APP_SECRET` | mock、留空、留空 | 后端预留项。当前为账号密码登录，无需申请密钥。填写这三项不能启用微信换码或订阅通知 |
| `REGISTRY` | docker.io | 主编排与后端构建的镜像前缀，可改为支持 `library/` 路径的可信镜像仓库，不含协议、末尾斜杠或凭据 |
| `MAVEN_MIRROR_URL` | https://repo.maven.apache.org/maven2 | 由 [settings.xml](server/settings.xml) 使用。受限时改为可信 Maven 镜像的完整 HTTPS 地址，如 `https://maven.aliyun.com/repository/public`，不要在地址中放令牌 |
| `BACKUP_DIR`、`BACKUP_ID` | ./backups，测试 ./backups/test，批次 manual | 目录应使用忽略路径或仓库外目录。每次备份前设置新批次，仅含英文字母、数字、下划线、短横线 |
| 终端可选 `RESTORE_PROJECT`、`RESTORE_PORT` | guardrestore、18082 | 仅恢复时临时指定，使用未占用的项目名、空卷和端口。不要指向正在使用的项目 |

默认项目名为 `elderguard`。同一 Docker 引擎上多份副本会共享同名项目及数据卷。若要并行演示，在独立终端中为第二份副本设置不同的 `COMPOSE_PROJECT_NAME` 和 `API_PORT`，该终端内运行所有管理命令。`guardtest` 和 `guardqa` 专供测试，不作为演示项目名。测试入口固定使用 `guardtest`。

### 数据库与外部服务

- [docker-compose.yml](docker-compose.yml) 创建私有 bridge 网络与命名卷。MySQL 和 Redis 默认不发布宿主端口。首次空卷按顺序执行 [schema.sql](database/schema.sql) 和 [init.sh](deploy/init.sh)，后者导入 [data.sql](database/data.sql) 的虚构资料。字符集为 utf8mb4，无需手工建库、安装客户端或导入 SQL。
- `start` 等待数据库和 Redis 就绪，校验并按顺序执行 [增量迁移](database/migrations/)，再由 [credentials.sh](deploy/credentials.sh) 在容器内读取输入并向 MySQL 写入每个账号的摘要。不要改动已执行的迁移文件。升级前先备份，新迁移另建编号 SQL 文件。
- `mysql_data`、`redis_data` 和 `uploads` 分别存放业务数据、Redis 持久化数据和处置图片。停止、重建容器时保留。若已有数据卷，务必保管与其配对的环境文件。
- 消息通知使用站内信，位置可手填，照片使用本地卷。设备页可以模拟告警。外部设备接入时由管理员登记设备，妥善保管仅展示一次的设备密钥，按[接口手册](docs/03-开发实现/接口手册.md)的设备上报接口传递设备序列号和密钥。无需另购硬件、短信、地图、对象存储、微信订阅模板或 Nginx 服务。

## 小程序预览

### 桌面模拟器

1. 先运行 `start`。在微信开发者工具中导入项目的 **miniprogram 子目录**。该目录直接包含 `app.json`，无需选择云开发。
2. 生成器将 [开发者工具模板](deploy/project.config.example.json) 复制为本机的 `miniprogram/project.config.json`。默认使用 `touristappid`。需要开发者权限时，在本地文件中将 `appid` 改成自己有权限的小程序 AppID。保留 `compileType=miniprogram` 和 `libVersion=3.4.5`。绝不要把 AppSecret 写入客户端。
3. 本地演示使用 HTTP，模板的 `setting.urlCheck` 为 `false`。编译后在登录页输入演示账号和本机设定的密码。模拟器读取自动生成的 `miniprogram/config/local/port.js`。切换端口后重新执行 start 并重编译，无需将本机地址写入源码。

### 手机扫码

1. 电脑和手机连接同一可信 Wi-Fi。准备有开发权限的小程序 AppID。把电脑当前 Wi-Fi 的 IPv4 写入 `.env` 的 `PREVIEW_IP`，确认 `PREVIEW_PORT` 可用。不要填手机地址、回环地址、网关或虚拟网卡地址。
2. Windows 运行 `.\guard.cmd preview`，macOS/Linux 运行 `sh guard.sh preview`。使用手机浏览器打开 `http://电脑内网IP:18086/ping`，替换其中地址和实际端口。返回 `code=0` 表示通道可达。
3. 在微信开发者工具重新编译并生成新的预览二维码。扫码后点“检查连接”，再登录。临时凭证自动写入 `miniprogram/config/local/preview.js`。更换网络、重启预览或超过 8 小时后需要重新生成二维码。
4. 用完运行 `.\guard.cmd preview-stop` 或 `sh guard.sh preview-stop`，关闭通道并清空本地预览配置。不要分享预览文件、二维码或包含请求头的截图。

手机须允许微信访问本地网络。微信平台限制可能阻止开发版 HTTP 请求，桌面关闭域名校验不保证手机也能访问。当前版本仅配置了开发预览。如需正式上线，须另行接入合法 HTTPS 域名、生产接口地址及相应的微信授权服务。

## 测试与运维

在仓库根目录运行。Windows 使用 `.\guard.cmd 操作名`，macOS/Linux 使用 `sh guard.sh 操作名`。

| 操作名 | 用途 |
| --- | --- |
| `start`、`health`、`accounts` | 构建启动、检查健康、只查看预置账号名和状态 |
| `logs`、`shell` | 显示最近 120 行日志，或进入后端容器 |
| `test` | 生成配置，在独立项目 `guardtest` 用随机凭据执行单元、HTTP 集成和页面脚本测试。会向测试库新增虚构记录，不需要输入主库密码 |
| `init`、`migrate` | 已有配置后单独启动数据服务、执行迁移。首次完整启动请使用 start |
| `rebuild`、`stop` | 保留数据卷重建服务、停止主项目。不要用带 `--volumes` 的清理命令处理有用数据 |
| `backup`、`restore` | 使用指定备份批次保存数据库、缓存和图片，或恢复到独立项目。备份会短暂停止 API 写入 |
| `preview`、`preview-stop` | 开关手机预览通道 |

测试过程中 API 使用 `.env.test` 的端口和独立卷。测试后可执行 `docker compose -p guardtest --env-file .env.test down` 停止测试容器。脚本测试模拟微信接口，实际排版、读屏、相机、系统授权和扫码效果仍需在微信客户端核对。三角色交互与排版回归所需的快照、命令及依赖见[完整复跑步骤](docs/03-开发实现/三角色联调与界面回归.md)。

备份前在 `.env` 设置新的 `BACKUP_ID`，执行 `backup`。确认备份目录有 `data.sql`、`dump.rdb`、`photos.tar`、`counts`、`SHA256SUMS`。恢复时保留同一批次编号、目录和源配置，确认目标项目及端口空闲，执行 `restore`。核对隔离项目的健康状态、档案、附件和统计，原库保留。详细步骤见[部署与运行手册](docs/03-开发实现/容器化部署与运行手册.md)。

## 常见问题

| 现象 | 排查和处理 |
| --- | --- |
| Docker 无法连接、挂载失败 | 确认 Docker 引擎可用、使用 Linux 容器，当前目录及磁盘对 Docker 可读写。不要在压缩包内直接运行脚本 |
| 启动时提示配置缺失或 CHANGE_ME | 确认下载了隐藏模板。按配置说明运行 envgen。已有的占位配置须手动换成独立随机值，旧数据库请恢复原连接凭据 |
| 端口被占用、模拟器请求失败 | 修改对应环境的 API_PORT 并重新运行 start。核对本地 port.js、重新编译小程序。测试和恢复端口也须错开 |
| 镜像或依赖下载失败 | 检查代理和仓库访问权限。首次 envgen 固定使用 Docker Hub 的 Redis 镜像，工具清单也有固定仓库。可在联网同架构机器执行 `docker compose -f deploy/images.yml pull`，准备应用镜像和离线归档，按[离线步骤](docs/03-开发实现/容器化部署与运行手册.md#6-镜像加速和离线)导入。离线重编译还需依赖缓存 |
| 数据库长时间不健康或迁移失败 | 运行 `docker compose logs --tail 120 mysql`。确认原卷对应的库名和密码、SQL 的 UTF-8 及 LF 换行。迁移摘要不匹配时先恢复原迁移文件，保留数据卷 |
| 终端等待输入、账号显示 PENDING | 在交互终端执行 start，按提示输入密码并回车。初始密码不显示且无法从环境文件读取。部分旧库账号仍待领取时查阅凭据迁移说明 |
| 登录失败、401、403、429 | 核对账号、大小写、是否被停用、绑定和角色范围。个人改密后用新密码。连续错误 5 次会锁定，按页面提示等待再试 |
| 手机提示网络异常 | 先排查手机浏览器的 ping，检查 Wi-Fi 客户端隔离、电脑 WLAN 地址、指定端口的防火墙规则及 VPN。可达时再检查本地网络授权、二维码是否过期和微信域名限制 |
| 根路径空白或找不到页面 | 使用小程序或自动化测试。容器健康探针位于容器内部，外部浏览器无管理首页 |
| 中文乱码、时间偏差、照片保存失败 | 核对 SQL 和连接字符集、上海时区与 UTC 的换算、uploads 卷权限及磁盘空间。应用使用容器 UID 10001 |

## 提交前检查

```sh
docker compose -f deploy/package.yml run --rm privacy
docker compose -f deploy/package.yml run --rm source
```

第一条命令检查工作区候选和完整 Git 暂存区，命中时只报告文件名。第二条命令可选，生成经过检查的 `release/elder-guard-v1.1-source.zip` 和校验文件。请勿上传整个工作目录、备份、真实配置、导出的 Compose 配置、预览二维码或截图。检查不覆盖旧提交历史和所有类型的密钥。提交前还应人工核对文件差异、提交者身份及邮箱。详见[本地隐私与发布指南](docs/03-开发实现/本地隐私与发布指南.md)。

## 源码与文档

| 路径 | 用途 |
| --- | --- |
| [server](server/) | Spring Boot 后端、配置、MyBatis 映射、单元与集成测试 |
| [miniprogram](miniprogram/) | 原生微信页面、共享样式、请求封装和登录状态 |
| [database](database/) | 建表、虚构演示数据、版本迁移 |
| [deploy](deploy/) | 配置生成、凭据、备份恢复、预览代理、测试、检查和打包 |
| [需求与架构](docs/01-自检与定稿/定稿/01-需求与架构.md) · [数据库设计](docs/01-自检与定稿/定稿/02-数据库设计.md) | 需求评审与设计记录。运行步骤以本页和部署手册为准 |
| [接口手册](docs/03-开发实现/接口手册.md) · [测试用例](docs/03-开发实现/测试用例与自测.md) · [实现追溯矩阵](docs/03-开发实现/实现追溯矩阵.md) | 接口参数、权限、预期结果与代码位置 |
