-- MYSQL_DATABASE 由官方入口按环境变量建库并选中，字符集与时区由 Compose 注入
SET NAMES utf8mb4;
SET time_zone='+00:00';
CREATE TABLE schema_migration(version_no VARCHAR(40) PRIMARY KEY COMMENT '版本',checksum CHAR(64) NOT NULL COMMENT '文件摘要',applied_at DATETIME(3) NOT NULL COMMENT '执行时间') COMMENT='迁移历史';

CREATE TABLE sys_user (
  id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY COMMENT '编号',
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
  version INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '并发版本',
  `account` VARCHAR(32) NOT NULL COMMENT '登录名',
  `mobile` VARCHAR(11) NOT NULL COMMENT '手机',
  `nickname` VARCHAR(40) NOT NULL COMMENT '昵称',
  `role` VARCHAR(12) NOT NULL COMMENT '角色',
  `enabled` TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '启用',
  `large_text` TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '大字',
  `failed_count` INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '失败数',
  `locked_until` DATETIME(3) COMMENT '锁定截止',
  UNIQUE KEY (account),
  UNIQUE KEY (mobile),
  KEY (role,enabled),
  CONSTRAINT chk_user_role CHECK (role IN ('USER','WORKER','ADMIN'))
) ENGINE=InnoDB COMMENT='用户';

CREATE TABLE sys_user_credential (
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

CREATE TABLE auth_session (
  id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY COMMENT '编号',
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
  `user_id` BIGINT UNSIGNED NOT NULL COMMENT '账号',
  `token_hash` CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '凭证摘要',
  `last_seen_at` DATETIME(3) NOT NULL COMMENT '活动',
  `expires_at` DATETIME(3) NOT NULL COMMENT '到期',
  `revoked_at` DATETIME(3) COMMENT '撤销',
  UNIQUE KEY (token_hash),
  KEY (user_id,revoked_at),
  KEY (expires_at),
  FOREIGN KEY (user_id) REFERENCES sys_user(id)
) ENGINE=InnoDB COMMENT='会话';

CREATE TABLE elder (
  id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY COMMENT '编号',
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
  version INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '并发版本',
  `owner_id` BIGINT UNSIGNED NOT NULL COMMENT '本人',
  `active_revision_id` BIGINT UNSIGNED COMMENT '现行版本',
  UNIQUE KEY (owner_id),
  KEY (active_revision_id),
  FOREIGN KEY (owner_id) REFERENCES sys_user(id)
) ENGINE=InnoDB COMMENT='老人';

CREATE TABLE elder_revision (
  id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY COMMENT '编号',
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
  version INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '并发版本',
  `elder_id` BIGINT UNSIGNED NOT NULL COMMENT '档案',
  `revision_no` INT UNSIGNED NOT NULL COMMENT '版本序号',
  `full_name` VARCHAR(50) NOT NULL COMMENT '姓名',
  `sex` VARCHAR(8) NOT NULL COMMENT '性别',
  `birth_date` DATE NOT NULL COMMENT '生日',
  `address` VARCHAR(200) NOT NULL COMMENT '地址',
  `health_status` VARCHAR(500) NOT NULL COMMENT '健康',
  `history` VARCHAR(1000) COMMENT '病史',
  `allergy` VARCHAR(300) COMMENT '过敏',
  `status` VARCHAR(16) NOT NULL COMMENT '审核',
  `submitted_at` DATETIME(3) COMMENT '提交',
  `reviewer_id` BIGINT UNSIGNED COMMENT '审核员',
  `reviewed_at` DATETIME(3) COMMENT '审核',
  `reason` VARCHAR(300) COMMENT '意见',
  UNIQUE KEY (elder_id,revision_no),
  KEY (status,submitted_at,id),
  FOREIGN KEY (elder_id) REFERENCES elder(id),
  FOREIGN KEY (reviewer_id) REFERENCES sys_user(id)
) ENGINE=InnoDB COMMENT='档案版本';

CREATE TABLE emergency_contact (
  id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY COMMENT '编号',
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
  `revision_id` BIGINT UNSIGNED NOT NULL COMMENT '资料',
  `name` VARCHAR(50) NOT NULL COMMENT '姓名',
  `mobile` VARCHAR(11) NOT NULL COMMENT '电话',
  `relation` VARCHAR(30) NOT NULL COMMENT '关系',
  `is_primary` TINYINT UNSIGNED NOT NULL COMMENT '首选',
  UNIQUE KEY (revision_id,mobile),
  FOREIGN KEY (revision_id) REFERENCES elder_revision(id)
) ENGINE=InnoDB COMMENT='联系人';

CREATE TABLE care_link (
  id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY COMMENT '编号',
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
  version INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '并发版本',
  `elder_id` BIGINT UNSIGNED NOT NULL COMMENT '档案',
  `user_id` BIGINT UNSIGNED NOT NULL COMMENT '账号',
  `kind` VARCHAR(10) NOT NULL COMMENT '关系',
  `status` VARCHAR(12) NOT NULL COMMENT '状态',
  `inviter_id` BIGINT UNSIGNED NOT NULL COMMENT '邀请人',
  `expires_at` DATETIME(3) COMMENT '到期',
  `accepted_at` DATETIME(3) COMMENT '生效',
  `ended_at` DATETIME(3) COMMENT '结束',
  UNIQUE KEY (elder_id,user_id,kind),
  KEY (user_id,status,elder_id),
  KEY (elder_id,status,kind),
  KEY (status,expires_at),
  FOREIGN KEY (elder_id) REFERENCES elder(id),
  FOREIGN KEY (user_id) REFERENCES sys_user(id),
  FOREIGN KEY (inviter_id) REFERENCES sys_user(id),
  CHECK (kind IN ('WORKER','FAMILY'))
) ENGINE=InnoDB COMMENT='监护关系';

CREATE TABLE rule_version (
  id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY COMMENT '编号',
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
  `revision_no` INT UNSIGNED NOT NULL COMMENT '序号',
  `settings` JSON NOT NULL COMMENT '配置',
  `operator_id` BIGINT UNSIGNED NOT NULL COMMENT '操作人',
  `reason` VARCHAR(300) NOT NULL COMMENT '说明',
  UNIQUE KEY (revision_no),
  FOREIGN KEY (operator_id) REFERENCES sys_user(id)
) ENGINE=InnoDB COMMENT='规则';

CREATE TABLE device (
  id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY COMMENT '编号',
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
  version INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '并发版本',
  `serial` VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '编号',
  `elder_id` BIGINT UNSIGNED NOT NULL COMMENT '绑定',
  `name` VARCHAR(60) NOT NULL COMMENT '名称',
  `key_hash` CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '凭证摘要',
  `enabled` TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '启用',
  `last_seen_at` DATETIME(3) COMMENT '活动',
  UNIQUE KEY (serial),
  KEY (elder_id,enabled),
  FOREIGN KEY (elder_id) REFERENCES elder(id)
) ENGINE=InnoDB COMMENT='设备';

CREATE TABLE alert (
  id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY COMMENT '编号',
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
  version INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '并发版本',
  `number` VARCHAR(32) NOT NULL COMMENT '单号',
  `elder_id` BIGINT UNSIGNED COMMENT '档案',
  `reporter_id` BIGINT UNSIGNED COMMENT '报告人',
  `source` VARCHAR(16) NOT NULL COMMENT '来源',
  `dedup_key` VARCHAR(160) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '幂等键',
  `level` VARCHAR(2) NOT NULL COMMENT '等级',
  `initial_level` VARCHAR(2) NOT NULL COMMENT '初始',
  `status` VARCHAR(16) NOT NULL COMMENT '状态',
  `owner_id` BIGINT UNSIGNED COMMENT '经办人',
  `snapshot_revision_id` BIGINT UNSIGNED COMMENT '资料快照',
  `round_no` INT UNSIGNED NOT NULL DEFAULT 1 COMMENT '轮次',
  `round_due_at` DATETIME(3) NOT NULL COMMENT '本轮截至',
  `simulated` TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '模拟',
  `payload_hash` CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '内容摘要',
  `rule_id` BIGINT UNSIGNED NOT NULL COMMENT '规则',
  `summary` VARCHAR(300) NOT NULL COMMENT '摘要',
  `location` VARCHAR(200) COMMENT '位置',
  `accept_due_at` DATETIME(3) NOT NULL COMMENT '首接期限',
  `resolve_due_at` DATETIME(3) NOT NULL COMMENT '处置期限',
  `accepted_at` DATETIME(3) COMMENT '首接',
  `resolved_at` DATETIME(3) COMMENT '已处置',
  `closed_at` DATETIME(3) COMMENT '归档',
  `overdue_at` DATETIME(3) COMMENT '首次逾期',
  `outcome` VARCHAR(16) COMMENT '结果',
  `result_text` VARCHAR(1000) COMMENT '说明',
  UNIQUE KEY (number),
  UNIQUE KEY (dedup_key),
  KEY (elder_id,created_at,id),
  KEY (owner_id,status,id),
  KEY (status,round_due_at),
  KEY (status,resolve_due_at),
  KEY (status,resolved_at),
  KEY (created_at,status,overdue_at),
  KEY (status,created_at,id),
  FOREIGN KEY (elder_id) REFERENCES elder(id),
  FOREIGN KEY (reporter_id) REFERENCES sys_user(id),
  FOREIGN KEY (owner_id) REFERENCES sys_user(id),
  FOREIGN KEY (snapshot_revision_id) REFERENCES elder_revision(id),
  FOREIGN KEY (rule_id) REFERENCES rule_version(id),
  CHECK (status IN ('PENDING','PROCESSING','RESOLVED','CLOSED','FALSE_ALARM') AND level IN ('L1','L2','L3'))
) ENGINE=InnoDB COMMENT='告警';

CREATE TABLE device_event (
  id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY COMMENT '编号',
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
  `device_id` BIGINT UNSIGNED NOT NULL COMMENT '设备',
  `event_no` VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '事件编号',
  `event_type` VARCHAR(16) NOT NULL COMMENT '类型',
  `occurred_at` DATETIME(3) NOT NULL COMMENT '发生',
  `payload` JSON NOT NULL COMMENT '数据',
  `simulated` TINYINT UNSIGNED NOT NULL COMMENT '模拟',
  `alert_id` BIGINT UNSIGNED NOT NULL COMMENT '告警',
  UNIQUE KEY (device_id,event_no),
  UNIQUE KEY (alert_id),
  KEY (created_at,id),
  FOREIGN KEY (device_id) REFERENCES device(id),
  FOREIGN KEY (alert_id) REFERENCES alert(id)
) ENGINE=InnoDB COMMENT='上报';

CREATE TABLE dispatch (
  id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY COMMENT '编号',
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
  version INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '并发版本',
  `alert_id` BIGINT UNSIGNED NOT NULL COMMENT '告警',
  `round_no` INT UNSIGNED NOT NULL COMMENT '轮次',
  `candidate_id` BIGINT UNSIGNED NOT NULL COMMENT '候选',
  `assigned_by` BIGINT UNSIGNED COMMENT '指派人',
  `status` VARCHAR(12) NOT NULL COMMENT '状态',
  `responded_at` DATETIME(3) COMMENT '响应',
  UNIQUE KEY (alert_id,round_no,candidate_id),
  KEY (candidate_id,status,alert_id),
  FOREIGN KEY (alert_id) REFERENCES alert(id),
  FOREIGN KEY (candidate_id) REFERENCES sys_user(id),
  FOREIGN KEY (assigned_by) REFERENCES sys_user(id)
) ENGINE=InnoDB COMMENT='派单';

CREATE TABLE alert_action (
  id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY COMMENT '编号',
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
  `alert_id` BIGINT UNSIGNED NOT NULL COMMENT '告警',
  `actor_id` BIGINT UNSIGNED COMMENT '人员',
  `action` VARCHAR(32) NOT NULL COMMENT '动作',
  `before_status` VARCHAR(16) COMMENT '原状态',
  `after_status` VARCHAR(16) NOT NULL COMMENT '新状态',
  `round_no` INT UNSIGNED NOT NULL COMMENT '轮次',
  `details` JSON COMMENT '变动',
  `note` VARCHAR(1000) COMMENT '备注',
  `request_key` VARCHAR(160) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '请求键',
  `payload_hash` CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '摘要',
  UNIQUE KEY (request_key),
  KEY (alert_id,created_at,id),
  FOREIGN KEY (alert_id) REFERENCES alert(id),
  FOREIGN KEY (actor_id) REFERENCES sys_user(id)
) ENGINE=InnoDB COMMENT='处置动作';

CREATE TABLE media_file (
  id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY COMMENT '编号',
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
  version INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '并发版本',
  `alert_id` BIGINT UNSIGNED NOT NULL COMMENT '告警',
  `action_id` BIGINT UNSIGNED COMMENT '动作',
  `uploader_id` BIGINT UNSIGNED NOT NULL COMMENT '上传者',
  `storage_key` VARCHAR(160) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '存储键',
  `mime` VARCHAR(32) NOT NULL COMMENT '类型',
  `bytes` INT UNSIGNED NOT NULL COMMENT '长度',
  `status` VARCHAR(12) NOT NULL COMMENT '状态',
  `expires_at` DATETIME(3) COMMENT '到期',
  UNIQUE KEY (storage_key),
  KEY (alert_id,action_id),
  KEY (status,expires_at),
  FOREIGN KEY (alert_id) REFERENCES alert(id),
  FOREIGN KEY (action_id) REFERENCES alert_action(id),
  FOREIGN KEY (uploader_id) REFERENCES sys_user(id)
) ENGINE=InnoDB COMMENT='图片';

CREATE TABLE feedback (
  id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY COMMENT '编号',
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
  `alert_id` BIGINT UNSIGNED NOT NULL COMMENT '告警',
  `resolution_action_id` BIGINT UNSIGNED NOT NULL COMMENT '处置',
  `user_id` BIGINT UNSIGNED NOT NULL COMMENT '用户',
  `decision` VARCHAR(12) NOT NULL COMMENT '意见',
  `rating` INT UNSIGNED COMMENT '评分',
  `comment` VARCHAR(500) COMMENT '说明',
  UNIQUE KEY (resolution_action_id,user_id),
  KEY (alert_id,created_at),
  KEY (user_id,created_at),
  FOREIGN KEY (alert_id) REFERENCES alert(id),
  FOREIGN KEY (resolution_action_id) REFERENCES alert_action(id),
  FOREIGN KEY (user_id) REFERENCES sys_user(id),
  CHECK (rating BETWEEN 1 AND 5)
) ENGINE=InnoDB COMMENT='反馈';

CREATE TABLE checkin (
  id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY COMMENT '编号',
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
  `elder_id` BIGINT UNSIGNED NOT NULL COMMENT '档案',
  `day_local` DATE NOT NULL COMMENT '日期',
  `user_id` BIGINT UNSIGNED NOT NULL COMMENT '用户',
  `note` VARCHAR(200) COMMENT '备注',
  `location` VARCHAR(200) COMMENT '地点',
  UNIQUE KEY (elder_id,day_local),
  KEY (user_id,created_at),
  FOREIGN KEY (elder_id) REFERENCES elder(id),
  FOREIGN KEY (user_id) REFERENCES sys_user(id)
) ENGINE=InnoDB COMMENT='报平安';

CREATE TABLE visit (
  id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY COMMENT '编号',
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
  version INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '并发版本',
  `elder_id` BIGINT UNSIGNED NOT NULL COMMENT '档案',
  `worker_id` BIGINT UNSIGNED COMMENT '网格员',
  `change_reason` VARCHAR(300) COMMENT '变更',
  `scheduled_at` DATETIME(3) NOT NULL COMMENT '预约',
  `status` VARCHAR(16) NOT NULL COMMENT '状态',
  `checked_at` DATETIME(3) COMMENT '到访',
  `location` VARCHAR(200) COMMENT '位置',
  `conclusion` VARCHAR(500) COMMENT '结论',
  `abnormal` TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '异常',
  `alert_id` BIGINT UNSIGNED COMMENT '告警',
  UNIQUE KEY (alert_id),
  KEY (worker_id,status,scheduled_at),
  KEY (elder_id,scheduled_at),
  KEY (status,scheduled_at),
  FOREIGN KEY (elder_id) REFERENCES elder(id),
  FOREIGN KEY (worker_id) REFERENCES sys_user(id),
  FOREIGN KEY (alert_id) REFERENCES alert(id)
) ENGINE=InnoDB COMMENT='探访';

CREATE TABLE med_plan (
  id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY COMMENT '编号',
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
  version INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '并发版本',
  `elder_id` BIGINT UNSIGNED NOT NULL COMMENT '档案',
  `creator_id` BIGINT UNSIGNED NOT NULL COMMENT '创建人',
  `drug_name` VARCHAR(80) NOT NULL COMMENT '药品',
  `dose_text` VARCHAR(80) NOT NULL COMMENT '剂量',
  `local_time` TIME NOT NULL COMMENT '时点',
  `start_day` DATE NOT NULL COMMENT '开始',
  `end_day` DATE COMMENT '结束',
  `next_day` DATE COMMENT '生成游标',
  `enabled` TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '启用',
  KEY (elder_id,enabled),
  KEY (enabled,next_day,id),
  FOREIGN KEY (elder_id) REFERENCES elder(id),
  FOREIGN KEY (creator_id) REFERENCES sys_user(id),
  CHECK (end_day>=start_day)
) ENGINE=InnoDB COMMENT='用药计划';

CREATE TABLE med_task (
  id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY COMMENT '编号',
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
  version INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '并发版本',
  `plan_id` BIGINT UNSIGNED NOT NULL COMMENT '计划',
  `day_local` DATE NOT NULL COMMENT '日期',
  `due_at` DATETIME(3) NOT NULL COMMENT '到期',
  `status` VARCHAR(12) NOT NULL COMMENT '状态',
  `confirmed_by` BIGINT UNSIGNED COMMENT '确认者',
  `confirmed_at` DATETIME(3) COMMENT '确认',
  `note` VARCHAR(200) COMMENT '说明',
  UNIQUE KEY (plan_id,day_local),
  KEY (status,due_at),
  FOREIGN KEY (plan_id) REFERENCES med_plan(id),
  FOREIGN KEY (confirmed_by) REFERENCES sys_user(id)
) ENGINE=InnoDB COMMENT='用药任务';

CREATE TABLE health_record (
  id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY COMMENT '编号',
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
  `elder_id` BIGINT UNSIGNED NOT NULL COMMENT '档案',
  `recorder_id` BIGINT UNSIGNED NOT NULL COMMENT '记录人',
  `metric` VARCHAR(12) NOT NULL COMMENT '指标',
  `value_main` DECIMAL(7,2) NOT NULL COMMENT '主值',
  `value_aux` DECIMAL(7,2) COMMENT '副值',
  `measured_at` DATETIME(3) NOT NULL COMMENT '测量',
  `abnormal` TINYINT UNSIGNED NOT NULL COMMENT '异常',
  `rule_id` BIGINT UNSIGNED NOT NULL COMMENT '规则',
  `alert_id` BIGINT UNSIGNED COMMENT '告警',
  `request_key` VARCHAR(160) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '请求键',
  `payload_hash` CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '摘要',
  UNIQUE KEY (request_key),
  UNIQUE KEY (alert_id),
  KEY (elder_id,metric,measured_at),
  KEY (measured_at,abnormal),
  FOREIGN KEY (elder_id) REFERENCES elder(id),
  FOREIGN KEY (recorder_id) REFERENCES sys_user(id),
  FOREIGN KEY (rule_id) REFERENCES rule_version(id),
  FOREIGN KEY (alert_id) REFERENCES alert(id),
  CHECK ((metric='BP' AND value_aux IS NOT NULL AND value_main>value_aux) OR (metric IN ('GLUCOSE','TEMP') AND value_aux IS NULL))
) ENGINE=InnoDB COMMENT='测量';

CREATE TABLE inbox (
  id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY COMMENT '编号',
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
  version INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '并发版本',
  `recipient_id` BIGINT UNSIGNED NOT NULL COMMENT '收件人',
  `topic` VARCHAR(32) NOT NULL COMMENT '类型',
  `biz_type` VARCHAR(24) NOT NULL COMMENT '对象',
  `biz_id` BIGINT UNSIGNED NOT NULL COMMENT '对象编号',
  `title` VARCHAR(80) NOT NULL COMMENT '标题',
  `body` VARCHAR(300) NOT NULL COMMENT '内容',
  `dedup_key` VARCHAR(160) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '去重',
  `read_at` DATETIME(3) COMMENT '已读',
  UNIQUE KEY (recipient_id,dedup_key),
  KEY (recipient_id,read_at,created_at),
  KEY (recipient_id,created_at,id),
  FOREIGN KEY (recipient_id) REFERENCES sys_user(id)
) ENGINE=InnoDB COMMENT='消息';

CREATE TABLE audit_log (
  id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY COMMENT '编号',
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
  `actor_id` BIGINT UNSIGNED COMMENT '账号',
  `action` VARCHAR(48) NOT NULL COMMENT '动作',
  `target_type` VARCHAR(32) NOT NULL COMMENT '对象',
  `target_id` BIGINT UNSIGNED COMMENT '编号',
  `trace_id` VARCHAR(64) NOT NULL COMMENT '追踪',
  `result` VARCHAR(12) NOT NULL COMMENT '结果',
  `summary` VARCHAR(500) NOT NULL COMMENT '摘要',
  KEY (actor_id,created_at),
  KEY (target_type,target_id,created_at),
  KEY (trace_id),
  KEY (created_at,id),
  FOREIGN KEY (actor_id) REFERENCES sys_user(id)
) ENGINE=InnoDB COMMENT='审计';
