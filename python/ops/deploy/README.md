# 版本发布与回退

## 交付边界

文中命令均从仓库或解压后的发布包根目录运行。本目录提供服务器配置模板，使用前替换 example.com 及证书路径。线上 MySQL、Redis、Nginx 与证书需通过 SSH 复核。域名解析、ICP备案、证书签发、应用就绪分别验收。北京轻量服务器域名访问的备案要求见[腾讯云说明](https://cloud.tencent.com/document/product/1207/45756)。在正式上线前更新曾在聊天中传递的密码，对不同服务使用独立凭据，确认管理员已改密。不要在聊天、Git、命令参数或构建日志里填写生产密码。

## 本机验证

| 服务 | 预览 | 自动化验收 |
| --- | --- | --- |
| Vue | 127.0.0.1:15173 | 127.0.0.1:15174，由 Playwright 临时启动 |
| API | 127.0.0.1:18765 | 127.0.0.1:18766 |
| MySQL | daimai_preview | daimai_test |
| 媒体 | 独立预览目录 | 独立测试目录 |

预览用于核对，不与旧系统同步。集成测试使用本机副本，禁止输入线上连接信息。验收进程设置 API_PORT=18766、APP_ORIGIN=http://127.0.0.1:15174、HTTPS_ONLY=false、DB_PORT=33307、DB_NAME=daimai_test、REDIS_PORT=36379。测试环境安装 redis-cli、Chrome、MySQL 客户端并配置 Java 和 Python 依赖。恢复演练的本机测试账号须有新建测试库的权限。真实账本用例以本机独立核对过的 baseline.json 为基准，业务量更新后先独立复核预期值。

1. `mvn -f java/pom.xml verify` 与 `npm ci --prefix vue`、`npm ci --prefix 测试文件/vue`、`npm --prefix vue run build`。确认测试报告没有失败。
2. 启动测试 API，依次执行 `python 测试文件/python/verify.py`、`python 测试文件/python/browser_fixture.py`。临时账号仅在测试库创建，运行结束后停用。测试用例在独立店铺写入数据。
3. `python 测试文件/python/documents_verify.py <历史账本> <货代下单表> <物流结算表> <五份外箱标目录>`。只读来源，传入的目录仅放本批五份 PDF。
4. 测试库停止写入后执行 `python 测试文件/python/recovery.py`。逐表核验恢复结果及每个附件。测试备份仅限本机，不可拿来做正式迁移。

## 服务器布局

- /opt/daimai/releases/版本号 存放 api.jar、vue 构建结果、python 和独立 venv。/opt/daimai/current 软链接指向当前版本，应用账号只读。
- /etc/daimai/app.env 由 root 持有，权限 0600。初始化脚本、运行账号、备份账号分别授权。应用无需 MySQL root 或建表权限。限制业务表读写范围，仅允许向审计表追加。MySQL 与 Redis 使用回环地址，不向公网开放管理端口。
- /var/lib/daimai/media/pictures 存主图和缩略图，/var/lib/daimai/media/attachments 存标签及发票。持久目录归 daimai 服务账号所有，权限 0700。禁止在发布替换目录中存放数据。
- /var/backups/daimai 用于加密转存前的本机快照，独立留存异地副本。单台机器上的快照不能覆盖整机丢失场景。

## 首次切换

1. 在已验证指纹的 SSH 会话检查 Ubuntu、可用空间、MySQL 版本、Redis 身份验证、现有监听和站点。检查生产账号最小权限及防火墙，保留现有站点和配置备份。
2. 安装 JRE 21、fontconfig、拉丁字体、Python 虚拟环境和 Nginx。Python 依赖按 requirements.txt 锁定。图片发票识别另需 Tesseract 中英文语言包。确认无头环境能生成可读验证码。证书同时覆盖主域名和 www，验证续签。
3. 执行 `python python/ops/package.py` 生成白名单发布包，核对 SHA-256。上传到新版本目录，校验包内清单，再创建独立虚拟环境。禁止上传 .local、测试数据库或测试备份。
4. 让旧账本暂停录入，重新生成包含数据库及附件的快照，核对摘要。生产 MySQL 先备份，再建全新业务库，使用 utf8mb4 和 utf8mb4_0900_as_cs。新库执行 `java/database/schema.sql`。使用有迁移权限的独立账号在项目目录运行 `python python/ops/migrate.py <正式快照>`，核对店铺、账号、资料、批次、金额和所有原件。禁止把预览库或验收库当正式账本。导入后核对媒体目录所有者和权限。
5. 配置 app.env、daimai.service。先在回环地址检查未登录访问返回 401、验证码响应不可缓存，签发 Cookie 带 Secure。之后按现有 Nginx 配置合并模板，执行 `nginx -t` 后才重载。用实际浏览器回归登录、资料、授权、跨店拒绝、发票下载、退出和移动端。检查服务重启和日志，验收完成才恢复录入。

## 备份与回退

业务库备份执行 `python python/ops/backup.py create /var/backups/daimai`，使用专门备份环境，和相同路径下的媒体快照一并转存。通过 `python python/ops/backup.py verify <快照>` 校验。原件以内容摘要命名，备份期间不要清理原件。先在独立库演练恢复再配置每日自动任务及失败告警。Redis 不恢复登录令牌。

切换失败先关写入口、保存现场和日志。无新增业务时可切回原程序和原账本。已经产生新交易时先对账，禁止直接切回旧账本丢失增量。版本兼容时回指上一版 current。涉及数据库回退时设置新的 DB_NAME 和全新 MEDIA_ROOT，向空库执行 `python python/ops/backup.py restore <受信任快照>`。校验行数、金额、账号及文件后再切换连接。原库和失败快照保留至复核完成。
