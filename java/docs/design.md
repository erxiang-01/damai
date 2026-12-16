# 数据流与权限约定

## 入口与身份

Vue 登录时请求 GET /api/captcha。接口返回随机 challengeId 和 PNG 数据地址，响应不缓存。四位字母由 SecureRandom 生成，排除 I、O，不区分大小写。验证码保存在 Redis 的 `daimai:captcha:<challengeId>`，120 秒自动过期。POST /api/login 提交 name、password、challengeId、captcha。Lua 在一次调用内读取并删除验证码，再进行比对。输入错误、密码错误和并发重试都必须重新拿图。换图会切换页面使用的编号，未提交的旧编号按各自时限失效。

登录后仅发放随机 HttpOnly Cookie。正式环境启用 Secure 和 SameSite=Strict。Redis 使用 `daimai:session:<SHA256(令牌)>`，绝对有效期 8 小时。内容为用户编号、登录名、姓名、电话、职位、启用状态、管理员标志、店铺、模块与授权版本。管理员按角色拥有全店权限。口令、盐、密码摘要均不进入会话或浏览器存储。每次请求核对账号启用状态与授权版本。改密和停用会使旧会话失效，修改个人资料后签发新令牌。退出删除对应 Redis 记录并清除 Cookie。Redis 故障不会绕开验证。

GET /api/state 返回授权店铺、记录和成本。页面仅通过角色与页面权限显示菜单。API 独立检查 Origin、X-Daimai、当前登录人、店铺及模块权限。文件读取也校验店铺、记录类型和模块。禁止将 MEDIA_ROOT 暴露为静态站点。当前规模采用按授权店铺读取及前端分页，记录量增长时应改用服务端分页并单独计算汇总。

## Java 分层

| 目录 | 职责 |
| --- | --- |
| controller | 每个模块独立接入 HTTP，校验请求中的当前操作人并调用服务接口。文件下载使用流，其余成功响应使用 model/common/Result 的 code、msg、data。 |
| service、service/impl | 接口声明业务边界，实现在事务内校验店铺、模块、版本、品类和金额。店铺及账号服务使用 MyBatis-Plus 的 IService 与 ServiceImpl。 |
| dao、dao/base | Mapper 接口按实体划分。账本明细使用 BaseMapper 和带店铺范围的读写方法。 |
| model、model/dto | 持久化实体对应带中文注释的业务列。DTO 描述装箱分配和文件索引。密码衍生字段禁止返回。 |
| domain | 处理装箱、按分分摊、单品成本和收支报表。后端根据授权后的记录计算，页面只显示核算结果。 |
| config、filter、security | 配置 MyBatis-Plus、统一异常及响应头，在登录拦截器中验证来源、令牌和实时撤权。 |
| resources/mapper | 版本行锁、授权、批次外键调整、审计和附件索引用 XML 语句，全部使用绑定参数。 |
| resources | application.yml 为通用配置，dev、test、prod 分开保存环境策略。upload.properties 引用环境变量。samples 提供空表头，tables.json 是跨语言明细映射。 |

### 维护路径

- 店铺维护依次经过 ShopController、ShopService、ShopServiceImpl、ShopMapper。普通增改使用 MyBatis-Plus，锁定版本使用 ShopMapper.xml。
- 批量改价经过 ProductController、ProductService、ProductServiceImpl。跨店按固定顺序加锁，LedgerDataServiceImpl 协调 ProductMapper 等具体明细映射器和审计。
- 账号与权限经过 AccountController、AccountService、AccountServiceImpl、AccountMapper 和 AccountMapper.xml。
- 业务明细主键为店铺和行编号的组合，不能用单列的 selectById 或 updateById。启动时框架会提示复合主键实体没有单列 TableId。这些表只使用带双列条件的更新，禁止将行编号单独标成主键。
- 上传通过 POST /api/attach/{action} 的 multipart/form-data 表单传输。payload 是 JSON，file 是主文件，label 是小标签，files 是成组外箱标。UploadController 和 DocumentServiceImpl 处理，原件按 SHA-256 存入 pictures 或 attachments。下载通过 DocumentMapper.xml 按店铺和记录编号查询。
- Python 本地进程只接收文件内容和解析所需字段，不读写正式媒体目录。它解析表格、PDF、图片和缩略图，输出 JSON。Java 在同目录临时写入后原子发布原件，再提交数据库引用。回滚可能留下未被引用的文件，须在对账后处理。
- Vue 下的 views 按页面和弹窗拆分，component 保存通用组件，static/js/webApi.js 统一调用 Java，static/js/tool.js 管理展示状态和导出，static/css 保存样式。第三方依赖通过 npm 锁定版本。

## 核算与并发

商品归属于店铺。进货行保存当次采购价，改价仅对后续批次生效。分仓、商品与批次通过同店复合外键关联。按整批比例、每箱相同或逐仓分配三种模式计算。指定分仓件数时合计必须与每款进货量一致。结算优先，整批手填、发票、分仓报价和明细估算按条件使用。不能匹配的费用单独标记。分摊按整数分使用最大余数法，尾差按固定顺序归属。付款冲减应付。首页盈亏按回款减投入、信用卡和独立费用暂估，包括未售库存。

保存携带店铺 rev。服务层锁定版本，冲突返回 409，重新载入核对后提交。跨店批量操作按店号有序加锁，全部成功才提交。用户与业务操作写入 audit_event，记录操作者、时间、资源及业务行的变更摘要。摘要用于追踪，恢复完整旧值需备份。归档保留原件及历史，不允许单独恢复整批删除的行。
