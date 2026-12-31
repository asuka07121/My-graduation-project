-- 仅供已有 app_user 表且尚无 recovery_hash 列的 MySQL 库执行一次。
-- 新建库直接使用 accounts.sql。已有账号登录后可在“我的账号”生成恢复码。
ALTER TABLE app_user ADD COLUMN recovery_hash VARCHAR(255) NULL;
