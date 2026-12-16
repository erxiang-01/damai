-- 适用于按第一版结构创建的数据库。仅补充中文字段说明，保留原列类型、默认值、空值规则和索引。
-- 执行前核对现有表结构并备份。使用完整建表脚本创建的新库无需重复执行本文件。

ALTER TABLE `account`
  MODIFY COLUMN salt CHAR(32) NOT NULL COMMENT '校验登录密码所用的随机盐值',
  MODIFY COLUMN verifier CHAR(64) NOT NULL COMMENT '登录密码经 PBKDF2 与 SHA-256 派生的校验值',
  MODIFY COLUMN is_admin BOOLEAN NOT NULL COMMENT '是否拥有全部店铺和页面的管理权限',
  MODIFY COLUMN auth_version BIGINT NOT NULL DEFAULT 0 COMMENT '授权版本号，改密、变更资料或权限后递增，旧会话随即失效';

ALTER TABLE `product`
  MODIFY COLUMN `sku` VARCHAR(255) COMMENT '店铺内的卖家商品编码（SKU）',
  MODIFY COLUMN `name` TEXT COMMENT '商品名称',
  MODIFY COLUMN `asin` VARCHAR(255) COMMENT '亚马逊商品标准识别码（ASIN）',
  MODIFY COLUMN `fnsku` VARCHAR(255) COMMENT '亚马逊物流库存识别码（FNSKU）',
  MODIFY COLUMN `category` TEXT COMMENT '商品类目',
  MODIFY COLUMN `unit` DECIMAL(22,8) COMMENT '当前固定采购单价，单位为元，调整后只影响后续补货',
  MODIFY COLUMN `boxWeight` DECIMAL(22,8) COMMENT '单箱重量，单位为千克',
  MODIFY COLUMN `photo` CHAR(64) COMMENT '主图原件的 SHA-256 摘要，用作存储文件名',
  MODIFY COLUMN `labelToken` CHAR(64) COMMENT '产品小标签原件的 SHA-256 摘要',
  MODIFY COLUMN `pendingSku` BOOLEAN COMMENT '是否尚未补齐卖家商品编码';

ALTER TABLE `purchase_line`
  MODIFY COLUMN `sku` VARCHAR(255) COMMENT '店铺内的卖家商品编码（SKU）',
  MODIFY COLUMN `name` TEXT COMMENT '补货商品名称快照',
  MODIFY COLUMN `asin` VARCHAR(255) COMMENT '亚马逊商品标准识别码（ASIN）',
  MODIFY COLUMN `date` DATE COMMENT '补货日期',
  MODIFY COLUMN `qty` INT COMMENT '本次补货件数',
  MODIFY COLUMN `unit` DECIMAL(22,8) COMMENT '本次补货的采购单价，单位为元',
  MODIFY COLUMN `paid` DECIMAL(20,2) COMMENT '本行采购货款，单位为元，保留历史总账的实记金额',
  MODIFY COLUMN `batchFreight` DECIMAL(20,2) COMMENT '整批手填运费，单位为元，同批多行仅汇总一次',
  MODIFY COLUMN `fba` VARCHAR(255) COMMENT '亚马逊物流货件编号（FBA）',
  MODIFY COLUMN `track` TEXT COMMENT '物流跟踪单号',
  MODIFY COLUMN `weight` DECIMAL(22,8) COMMENT '本行计费重量，单位为千克',
  MODIFY COLUMN `rate` DECIMAL(22,8) COMMENT '本行物流单价，按所选计费方式计算运费';

ALTER TABLE `shipment_route`
  MODIFY COLUMN `fba` VARCHAR(255) COMMENT '亚马逊物流货件编号（FBA）',
  MODIFY COLUMN `track` TEXT COMMENT '物流跟踪单号',
  MODIFY COLUMN `filename` TEXT COMMENT '解析出该货件的外箱标文件名',
  MODIFY COLUMN `weight` DECIMAL(22,8) COMMENT '该目的仓的计费重量，单位为千克',
  MODIFY COLUMN `rate` DECIMAL(22,8) COMMENT '该目的仓的物流报价单价',
  MODIFY COLUMN `method` VARCHAR(255) COMMENT '分仓计费方式，支持整票、按箱或按公斤',
  MODIFY COLUMN `amount` DECIMAL(20,2) COMMENT '该目的仓的预估物流费，单位为元',
  MODIFY COLUMN `packing` VARCHAR(255) COMMENT '装箱方式，支持整批按比例、每箱相同或逐仓指定数量';

ALTER TABLE `freight_bill`
  MODIFY COLUMN `fba` VARCHAR(255) COMMENT '亚马逊物流货件编号（FBA）',
  MODIFY COLUMN `date` DATE COMMENT '货代结算明细日期',
  MODIFY COLUMN `name` TEXT COMMENT '货代结算单所列品名',
  MODIFY COLUMN `weight` DECIMAL(22,8) COMMENT '货代结算计费重量，单位为千克',
  MODIFY COLUMN `rate` DECIMAL(22,8) COMMENT '货代结算单价',
  MODIFY COLUMN `amount` DECIMAL(20,2) COMMENT '货代结算应收金额，单位为人民币元',
  MODIFY COLUMN `provider` VARCHAR(255) COMMENT '货代公司名称';

ALTER TABLE `dispatch_line`
  MODIFY COLUMN `fba` VARCHAR(255) COMMENT '亚马逊物流货件编号（FBA）',
  MODIFY COLUMN `track` TEXT COMMENT '物流跟踪单号',
  MODIFY COLUMN `sku` VARCHAR(255) COMMENT '店铺内的卖家商品编码（SKU）',
  MODIFY COLUMN `name` TEXT COMMENT '货代下单品名',
  MODIFY COLUMN `date` DATE COMMENT '货代下单日期',
  MODIFY COLUMN `qty` INT COMMENT '下单发货件数',
  MODIFY COLUMN `weight` DECIMAL(22,8) COMMENT '下单重量，单位为千克';

ALTER TABLE `batch_expense`
  MODIFY COLUMN `date` DATE COMMENT '费用发生日期',
  MODIFY COLUMN `sku` VARCHAR(255) COMMENT '费用归属的卖家商品编码，未指定时按整批分摊',
  MODIFY COLUMN `name` TEXT COMMENT '费用项目名称',
  MODIFY COLUMN `amount` DECIMAL(20,2) COMMENT '本次费用金额，单位为元';

ALTER TABLE `batch_payment`
  MODIFY COLUMN `date` DATE COMMENT '实际付款日期',
  MODIFY COLUMN `category` TEXT COMMENT '付款类别',
  MODIFY COLUMN `name` TEXT COMMENT '收款人或收款单位',
  MODIFY COLUMN `amount` DECIMAL(20,2) COMMENT '实际付款金额，单位为元，仅冲减批次应付余额',
  MODIFY COLUMN `track` TEXT COMMENT '支付交易流水号';

ALTER TABLE `invoice`
  MODIFY COLUMN `name` TEXT COMMENT '发票开具方名称',
  MODIFY COLUMN `date` DATE COMMENT '开票日期',
  MODIFY COLUMN `amount` DECIMAL(20,2) COMMENT '票面价税合计，单位为元',
  MODIFY COLUMN `filename` TEXT COMMENT '发票原件文件名',
  MODIFY COLUMN `hash` CHAR(64) COMMENT '发票原件的 SHA-256 摘要',
  MODIFY COLUMN `applyFreight` BOOLEAN COMMENT '是否使用该发票金额核算关联批次的运费';

ALTER TABLE `tracking`
  MODIFY COLUMN `fba` VARCHAR(255) COMMENT '亚马逊物流货件编号（FBA）',
  MODIFY COLUMN `track` TEXT COMMENT '物流跟踪单号';

ALTER TABLE `payout`
  MODIFY COLUMN `date` DATE COMMENT '回款日期',
  MODIFY COLUMN `name` TEXT COMMENT '回款渠道或来源',
  MODIFY COLUMN `amount` DECIMAL(20,2) COMMENT '实际到账金额，单位为元';

ALTER TABLE `card_charge`
  MODIFY COLUMN `date` DATE COMMENT '信用卡扣款日期',
  MODIFY COLUMN `name` TEXT COMMENT '信用卡扣款项目',
  MODIFY COLUMN `amount` DECIMAL(20,2) COMMENT '信用卡扣款金额，单位为元',
  MODIFY COLUMN `count` VARCHAR(255) COMMENT '历史扣款计入方式，已包含在成本中的扣款不再扣减盈亏';

ALTER TABLE `product_expense`
  MODIFY COLUMN `date` DATE COMMENT '产品费用发生日期',
  MODIFY COLUMN `category` TEXT COMMENT '手工填写的产品费用类别',
  MODIFY COLUMN `amount` DECIMAL(20,2) COMMENT '本笔产品费用，单位为元',
  MODIFY COLUMN `count` VARCHAR(255) COMMENT '历史产品费用计入方式，防止与信用卡或批次成本重复计算',
  MODIFY COLUMN `sku` VARCHAR(255) COMMENT '店铺内的卖家商品编码（SKU）',
  MODIFY COLUMN `name` TEXT COMMENT '费用所属商品的名称快照',
  MODIFY COLUMN `asin` VARCHAR(255) COMMENT '亚马逊商品标准识别码（ASIN）',
  MODIFY COLUMN `fnsku` VARCHAR(255) COMMENT '亚马逊物流库存识别码（FNSKU）';

ALTER TABLE `packing_history`
  MODIFY COLUMN `name` TEXT COMMENT '原账本箱规对应的商品名称',
  MODIFY COLUMN `weight` TEXT COMMENT '原账本的单箱重量文本，保留原有单位';

ALTER TABLE `ledger_control`
  MODIFY COLUMN `spent` DECIMAL(20,2) COMMENT '原账本对账支出合计，单位为元',
  MODIFY COLUMN `income` DECIMAL(20,2) COMMENT '原账本对账收入合计，单位为元';
