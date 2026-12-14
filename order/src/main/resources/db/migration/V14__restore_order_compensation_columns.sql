-- 修复：V8 把 V7 的 order_compensation_task 整表 DROP 掉，V9 重建时漏掉了
-- product_id / sku_id / quantity / reference / amount 这 5 列，而
-- OrderCompensationService.record() 的 INSERT 一直在写这 5 列。
--
-- 结果是：所有补偿写入（取消订单回补库存、迟到支付退款、积分返还/冲正、
-- 售后退货回补、全额退款返还券）都抛 SQLSyntaxErrorException，又被
-- record() 里的 catch 吞掉——调用方以为补偿已入队，实际一行都没写，
-- 兜底链路等于完全失效。
--
-- 迁移版本号只增不改：V9 已经在线上执行过，改它会 checksum 失配导致启动失败，
-- 所以这里用新的 V14 把列补回来。

ALTER TABLE order_compensation_task
  ADD COLUMN product_id BIGINT NULL AFTER action,
  ADD COLUMN sku_id BIGINT NULL AFTER product_id,
  ADD COLUMN quantity INT NULL AFTER sku_id,
  ADD COLUMN reference VARCHAR(128) NULL AFTER quantity,
  ADD COLUMN amount DECIMAL(10,2) NULL AFTER reference;

-- 同时把状态注释改回与业务代码一致的口径：
--   0=待执行 1=执行中 2=完成 4=死信
-- （V9 重建时写成了 "1完成 2死信"，与 OrderCompensationService 的取值对不上）
ALTER TABLE order_compensation_task
  MODIFY COLUMN status TINYINT NOT NULL DEFAULT 0 COMMENT '0待执行 1执行中 2完成 4死信';
