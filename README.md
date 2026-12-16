# 大麦店铺工作台

这个项目是我用AI开发的一款记账软件，主要用于亚马逊记账

三个开发工程共用根目录的一个 Git 仓库。分别打开对应目录即可编辑，跨工程的提交、打包和联调从仓库根目录执行。选品与 AI 自动化暂缓。

| 打开目录 | 开发工具 | 主要入口 |
| --- | --- | --- |
| [java](java/) | IntelliJ IDEA | 导入 [pom.xml](java/pom.xml)，运行 [Daimai.java](java/src/main/java/cn/damai/Daimai.java) |
| [vue](vue/) | VS Code | 打开集成终端运行 `npm ci`、`npm run dev`，入口 [src/main.js](vue/src/main.js) |
| [python](python/) | PyCharm | 配置 Python 3.13 解释器，工作目录为 python，解析模块入口 [reader/__main__.py](python/reader/__main__.py) |
| [测试文件](测试文件/README.md) | 按语言分组 | Java 单元测试、Vue 浏览器测试、Python 接口测试与恢复演练。运行结果只保留在本机 |

## 业务分工

| 业务 | Java 后端 | Vue 页面 | Python 本地处理 |
| --- | --- | --- | --- |
| 登录、权限、店铺 | 登录校验、Redis 验证码与会话、资料维护、店铺及模块授权、撤权 | 登录、换图、切店、店铺维护、个人资料和用户管理 | 不参与登录 |
| 产品 | 店内商品编码唯一性、采购价、箱规、批量更新、归档恢复、附件访问授权 | 列表筛选、分页、多选、只读详情、上传主图和小标签 | 表格导入预检、主图校验、缩略图生成和小标签内容检查 |
| 补货与物流 | 单价快照、混装分仓校验、物流计价、成本分摊、批次改名和恢复 | 同店多选、装箱方式、分仓录入、货件及运费核对 | 解析外箱标、货代下单及结算单、运单匹配、重复导入检查 |
| 首页、回款与费用 | 保存回款、信用卡、产品费用和付款，核算到仓成本、应付余额和店铺暂估盈亏 | 按店、按商品展示成本、回款及暂估盈亏，导出筛选结果 | 解析历史补货、提现及对账表 |
| 发票 | 上传保存、原件授权、重复校验、核销金额及运费计入规则 | 上传、识别结果核对、手填金额、关联批次和下载 | 解析文字型文件，图片识别依赖本机识别工具。原件按内容摘要存储 |
| 数据与发布 | MySQL 持久化、版本冲突、事务和审计 | 展示授权范围内的数据和错误提示 | 旧账本迁移、备份、恢复与发布打包 |

以外箱标为例，Vue 收集文件，Java 校验当前店铺与模块权限，Python 解析目的仓、箱号和件数。用户核对分仓后，Java 校验总量并在事务中保存，Vue 重新读取成本结果。Python 解析进程按次启动，不需要常驻服务。正式业务写入由 Java 负责，迁移和恢复脚本单独运行。

## 目录与开发环境

- Java 业务代码位于 [cn.damai](java/src/main/java/cn/damai/)。接口、服务契约、实现、Mapper 与实体分别在 controller、service、service/impl、dao 和 model。自定义 SQL 在 resources/mapper。详见[数据流与权限约定](java/docs/design.md)。
- Vue 页面位于 [src/views](vue/src/views/)，共用组件位于 [src/component](vue/src/component/)。[webApi.js](vue/src/static/js/webApi.js) 统一访问 Java 接口，[display.js](vue/src/static/js/display.js) 组织展示数据。分页为客户端分页。
- Python 解析位于 [reader](python/reader/)，迁移与备份位于 [ops](python/ops/)。正式运行时 Java 只向解析进程传递必要环境变量。
- 新建空库使用 [schema.sql](java/database/schema.sql)。旧版数据库先备份再按[升级说明](java/database/README.md)更新。表及字段均有中文注释。

以下命令以仓库根目录为工作目录。准备 JDK 21、Maven 3.9、Node 22.12+、Python 3.13、MySQL 8 和 Redis。

在 IDEA 中将项目 SDK、Maven 导入器和运行器都选为 JDK 21。系统仍默认使用 Java 8 时，可在项目终端临时设置 JAVA_HOME，并用 Maven 3.9 执行 `mvn -version` 核对实际版本。无需修改其他项目的 SDK。运行时复制 `java/target/daimai-api.jar` 到单独的运行目录，避免 Windows 文件锁影响下一次打包。

1. 创建 Python 虚拟环境，执行 `python -m pip install -r python/requirements.txt -r python/ops/requirements.txt` 和 `npm ci --prefix vue`。仅运行单据解析时只需 python/requirements.txt。
2. 按 [app.env.example](python/ops/deploy/app.env.example) 为 Java 运行配置注入变量。仅限本机开发使用 `APP_ORIGIN=http://127.0.0.1:15173` 和 `HTTPS_ONLY=false`。PARSER_DIR 指向 python 的绝对路径，PARSER_PYTHON 指向虚拟环境解释器，MEDIA_ROOT 指向独立可写目录。示例配置不会自动加载。
3. 迁移现有账本时对新建且未录入数据的库执行 `python python/ops/migrate.py <只读快照目录>`，快照应含 SHA256.json 和 data/store.sqlite3。登录账号沿用旧账本，密码只能校验，项目不预置通用登录口令。
4. 运行 `mvn -f java/pom.xml spring-boot:run` 与 `npm --prefix vue run dev`，浏览器打开 http://127.0.0.1:15173 。本机预览、验收和正式账本独立运行，数据不会自动同步。

## 变更流程

一个变更围绕一个业务目标。先写复现或用例，再调整业务层、数据库脚本、接口和页面，记录变更原因与回退办法。合并前运行 Java 测试、前端构建、接口回归、浏览器验收。账务或迁移变更另做金额对账及恢复演练。项目本地 Git 独立管理。不要提交 .local、环境文件、密码、真实单据、数据库、镜像或编译产物。

详细步骤见[本机验收](测试文件/README.md)和[版本发布与回退](python/ops/deploy/README.md)。
