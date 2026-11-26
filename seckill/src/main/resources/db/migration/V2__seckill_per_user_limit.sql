ALTER TABLE seckill_request
  DROP INDEX uk_seckill_user_activity,
  ADD INDEX idx_seckill_user_activity (activity_id, user_id);
