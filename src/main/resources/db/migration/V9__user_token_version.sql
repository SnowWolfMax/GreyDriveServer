-- 用户级令牌版本：登出、改密、强制下线时递增，使旧 access token 立即失效
ALTER TABLE users ADD COLUMN token_version BIGINT NOT NULL DEFAULT 0;
