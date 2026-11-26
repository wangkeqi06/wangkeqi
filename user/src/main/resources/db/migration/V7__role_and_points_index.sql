ALTER TABLE `user`
  MODIFY COLUMN role TINYINT NOT NULL DEFAULT 0 COMMENT '0 member, 1 admin, 2 operator';

CREATE INDEX idx_points_user_type_time
  ON user_points_ledger (user_id, type, create_time);
