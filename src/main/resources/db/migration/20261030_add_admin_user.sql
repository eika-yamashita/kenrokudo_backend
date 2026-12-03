CREATE TABLE IF NOT EXISTS admin_user (
  username VARCHAR(20) NOT NULL,
  password_hash VARCHAR(255) NOT NULL,
  display_name VARCHAR(100) NOT NULL,
  role VARCHAR(20) NOT NULL DEFAULT 'ADMIN',
  enabled BOOLEAN NOT NULL DEFAULT TRUE,
  last_login_at TIMESTAMP,
  create_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (username),
  CONSTRAINT admin_user_role_check CHECK (role IN ('ADMIN'))
);

COMMENT ON TABLE admin_user IS '管理画面ログインユーザー';
COMMENT ON COLUMN admin_user.username IS 'ログインID';
COMMENT ON COLUMN admin_user.password_hash IS 'ハッシュ化済みパスワード';
COMMENT ON COLUMN admin_user.display_name IS '表示名';
COMMENT ON COLUMN admin_user.role IS '権限';
COMMENT ON COLUMN admin_user.enabled IS '有効フラグ';
COMMENT ON COLUMN admin_user.last_login_at IS '最終ログイン日時';
