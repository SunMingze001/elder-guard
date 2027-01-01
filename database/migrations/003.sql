-- 停止旧 API 后执行。先核对复制结果再删除旧列，容许 DDL 后重复执行。
SET time_zone='+00:00';
CREATE TABLE IF NOT EXISTS sys_user_credential (
  user_id BIGINT UNSIGNED NOT NULL PRIMARY KEY COMMENT '与 sys_user.id 一对一',
  password_md5 CHAR(32) CHARACTER SET ascii COLLATE ascii_bin DEFAULT NULL COMMENT 'UTF-8 密码的 32 位小写 MD5，仅未领取时为空',
  state ENUM('PENDING','TEMPORARY','ACTIVE','TEST') NOT NULL COMMENT '待领取、临时、正常、隔离测试',
  must_change TINYINT UNSIGNED GENERATED ALWAYS AS (state='TEMPORARY') VIRTUAL COMMENT '兼容原登录返回字段',
  changed_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '凭据最后变更时间，迁移账号以迁移时间为准',
  CONSTRAINT fk_credential_user FOREIGN KEY (user_id) REFERENCES sys_user(id) ON DELETE CASCADE,
  CONSTRAINT chk_credential_digest CHECK (
    (state='PENDING' AND password_md5 IS NULL) OR
    (state<>'PENDING' AND password_md5 IS NOT NULL AND password_md5 REGEXP '^[a-f0-9]{32}$')
  )
) ENGINE=InnoDB COMMENT='用户登录凭据，禁止通过资料接口返回摘要';

DROP PROCEDURE IF EXISTS migrate_credentials_003;
DELIMITER //
CREATE PROCEDURE migrate_credentials_003()
BEGIN
  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    ROLLBACK;
    RESIGNAL;
  END;
  IF EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE()
            AND table_name='sys_user' AND column_name='password_md5') THEN
    START TRANSACTION;
    -- 只核对原始 8 个种子身份，普通用户和已设置独立密码的账号保留原摘要。
    CREATE TEMPORARY TABLE seed_003 AS
      SELECT id, COUNT(*) OVER(PARTITION BY password_md5) AS peers
      FROM sys_user WHERE (id,account) IN
        ((1,'elder01'),(2,'family01'),(3,'worker01'),(4,'admin01'),
         (5,'admin02'),(6,'family02'),(7,'worker02'),(8,'outside1'));
    INSERT INTO sys_user_credential(user_id,password_md5,state)
      SELECT u.id, IF(s.peers>1,NULL,u.password_md5),
             CASE WHEN s.peers>1 THEN 'PENDING' WHEN u.must_change=1 THEN 'TEMPORARY' ELSE 'ACTIVE' END
        FROM sys_user u LEFT JOIN seed_003 s ON s.id=u.id
        LEFT JOIN sys_user_credential c ON c.user_id=u.id WHERE c.user_id IS NULL;
    IF EXISTS(SELECT 1 FROM sys_user u LEFT JOIN seed_003 s ON s.id=u.id
              LEFT JOIN sys_user_credential c ON c.user_id=u.id
              WHERE c.user_id IS NULL OR
                IF(s.peers>1, c.state<>'PENDING',
                   NOT (u.password_md5 <=> c.password_md5) OR c.must_change<>u.must_change)) THEN
      SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Credential migration mismatch';
    END IF;
    UPDATE auth_session a JOIN sys_user_credential c ON a.user_id=c.user_id
      SET a.revoked_at=UTC_TIMESTAMP(3) WHERE c.state='PENDING' AND a.revoked_at IS NULL;
    DROP TEMPORARY TABLE seed_003;
    COMMIT;
    -- 001 的匿名 CHECK 同时校验角色及密码。
    ALTER TABLE sys_user DROP CHECK sys_user_chk_1, DROP COLUMN password_md5, DROP COLUMN must_change,
      ADD CONSTRAINT chk_user_role CHECK (role IN ('USER','WORKER','ADMIN'));
  END IF;
  IF EXISTS(SELECT 1 FROM sys_user u LEFT JOIN sys_user_credential c ON u.id=c.user_id
            WHERE c.user_id IS NULL) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Missing credential';
  END IF;
END//
DELIMITER ;
CALL migrate_credentials_003();
DROP PROCEDURE migrate_credentials_003;
