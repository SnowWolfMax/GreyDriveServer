-- 1.0.4 高频查询复合索引（H2 支持 IF NOT EXISTS）
CREATE INDEX IF NOT EXISTS idx_files_owner_deleted_updated ON files (user_id, deleted, updated_at);
CREATE INDEX IF NOT EXISTS idx_files_owner_deleted_created ON files (user_id, deleted, created_at);
CREATE INDEX IF NOT EXISTS idx_files_owner_folder_deleted_name ON files (user_id, folder_id, deleted, name);
CREATE INDEX IF NOT EXISTS idx_files_owner_ext_deleted ON files (user_id, ext, deleted);
CREATE INDEX IF NOT EXISTS idx_files_owner_deleted_size ON files (user_id, deleted, size);
CREATE INDEX IF NOT EXISTS idx_logs_owner_action_time ON operation_logs (user_id, action, created_at);
CREATE INDEX IF NOT EXISTS idx_shares_owner_status ON shares (user_id, status);
CREATE INDEX IF NOT EXISTS idx_refresh_user_revoked ON refresh_tokens (user_id, revoked_at);
