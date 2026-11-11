/*!40103 SET @OLD_TIME_ZONE=@@TIME_ZONE */;
/*!40103 SET TIME_ZONE='+00:00' */;
/*!40014 SET @OLD_UNIQUE_CHECKS=@@UNIQUE_CHECKS, UNIQUE_CHECKS=0 */;
/*!40014 SET @OLD_FOREIGN_KEY_CHECKS=@@FOREIGN_KEY_CHECKS, FOREIGN_KEY_CHECKS=0 */;
/*!40101 SET @OLD_SQL_MODE=@@SQL_MODE, SQL_MODE='NO_AUTO_VALUE_ON_ZERO' */;
/*!40111 SET @OLD_SQL_NOTES=@@SQL_NOTES, SQL_NOTES=0 */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `payment_order` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `pay_no` varchar(64) NOT NULL COMMENT '支付单号',
  `order_no` varchar(64) NOT NULL COMMENT '业务订单号',
  `user_id` bigint DEFAULT NULL,
  `amount` decimal(10,2) NOT NULL COMMENT '支付金额',
  `subject` varchar(128) DEFAULT NULL COMMENT '标题',
  `channel` varchar(32) DEFAULT NULL COMMENT '支付渠道 MOCK',
  `status` tinyint NOT NULL DEFAULT '0' COMMENT '0待支付 1已支付 2已关闭',
  `notify_url` varchar(255) DEFAULT NULL COMMENT '回调地址',
  `notify_status` tinyint NOT NULL DEFAULT '0' COMMENT '0未通知 1已通知',
  `notify_count` int NOT NULL DEFAULT '0' COMMENT '已重试次数',
  `third_trade_no` varchar(64) DEFAULT NULL COMMENT '第三方交易号（支付宝 trade_no）',
  `pay_time` datetime DEFAULT NULL,
  `create_time` datetime DEFAULT NULL,
  `update_time` datetime DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_pay_no` (`pay_no`),
  KEY `idx_order_no` (`order_no`),
  KEY `idx_notify` (`status`,`notify_status`)
) ENGINE=InnoDB AUTO_INCREMENT=34 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='支付单（一个订单可能有多笔支付尝试）';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40103 SET TIME_ZONE=@OLD_TIME_ZONE */;

/*!40101 SET SQL_MODE=@OLD_SQL_MODE */;
/*!40014 SET FOREIGN_KEY_CHECKS=@OLD_FOREIGN_KEY_CHECKS */;
/*!40014 SET UNIQUE_CHECKS=@OLD_UNIQUE_CHECKS */;
/*!40111 SET SQL_NOTES=@OLD_SQL_NOTES */;

