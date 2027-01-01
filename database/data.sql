SET NAMES utf8mb4;
SET time_zone='+00:00';
-- 仅在空卷首次导入。八个预置身份默认不能登录，首次 start 由本地终端一次设密。
INSERT INTO sys_user(account,mobile,nickname,role) VALUES
('elder01','13900000001','林阿姨','USER'),
('family01','13900000002','林晓','USER'),
('worker01','13900000003','陈网格','WORKER'),
('admin01','13900000004','许主管','ADMIN'),
('admin02','13900000005','孙复核','ADMIN'),
('family02','13900000006','林辰','USER'),
('worker02','13900000007','徐网格','WORKER'),
('outside1','13900000008','周邻居','USER');
INSERT INTO sys_user_credential(user_id,password_md5,state)
SELECT id, NULL, 'PENDING'
FROM sys_user
WHERE account IN ('elder01','family01','worker01','admin01','admin02','family02','worker02','outside1');
INSERT INTO elder(owner_id) VALUES(1);
INSERT INTO elder_revision(elder_id,revision_no,full_name,sex,birth_date,address,health_status,history,status,reviewer_id,reviewed_at)
 VALUES(1,1,'林阿姨','F','1950-04-20','安宁社区示范楼 101 室','行动稍慢','演示档案','APPROVED',4,now());
UPDATE elder SET active_revision_id=1 WHERE id=1;
INSERT INTO emergency_contact(revision_id,name,mobile,relation,is_primary) VALUES(1,'林晓','13900000002','女儿',1);
INSERT INTO care_link(elder_id,user_id,kind,status,inviter_id,accepted_at) VALUES(1,2,'FAMILY','ACTIVE',1,now()),(1,3,'WORKER','ACTIVE',4,now()),(1,7,'WORKER','ACTIVE',4,now());
INSERT INTO device(serial,elder_id,name,key_hash) VALUES('DEMO01',1,'客厅跌倒传感器',sha2(uuid(),256));
INSERT INTO rule_version(revision_no,settings,operator_id,reason) VALUES(1,'{"L1":{"acceptMinutes":2,"resolveMinutes":15},"L2":{"acceptMinutes":10,"resolveMinutes":60},"L3":{"acceptMinutes":30,"resolveMinutes":240},"bpMain":{"min":90,"max":140},"bpAux":{"min":60,"max":90},"temp":{"min":36,"max":37.5},"glucose":{"min":4,"max":8},"healthAlertEnabled":true}',4,'演示范围，仅用于测试');
INSERT INTO visit(elder_id,worker_id,scheduled_at,status) VALUES(1,3,now()+interval 2 hour,'PLANNED');
INSERT INTO med_plan(elder_id,creator_id,drug_name,dose_text,local_time,start_day,next_day) VALUES(1,1,'演示药品','遵医嘱','08:00',date(now()+interval 8 hour)-interval 1 day,date(now()+interval 8 hour)+interval 1 day);
INSERT INTO med_task(plan_id,day_local,due_at,status) VALUES(1,date(now()+interval 8 hour)-interval 1 day,now()-interval 1 day,'MISSED'),(1,date(now()+interval 8 hour),now()-interval 5 minute,'NOTIFIED');
INSERT INTO health_record(elder_id,recorder_id,metric,value_main,value_aux,measured_at,abnormal,rule_id,request_key,payload_hash) VALUES
(1,1,'BP',118,76,now()-interval 0 day,0,1,uuid(),sha2(uuid(),256)),
(1,1,'BP',121,77,now()-interval 1 day,0,1,uuid(),sha2(uuid(),256)),
(1,1,'BP',124,78,now()-interval 2 day,0,1,uuid(),sha2(uuid(),256)),
(1,1,'BP',127,79,now()-interval 3 day,0,1,uuid(),sha2(uuid(),256)),
(1,1,'BP',146,76,now()-interval 4 day,1,1,uuid(),sha2(uuid(),256)),
(1,1,'BP',118,77,now()-interval 5 day,0,1,uuid(),sha2(uuid(),256)),
(1,1,'BP',121,78,now()-interval 6 day,0,1,uuid(),sha2(uuid(),256)),
(1,1,'BP',124,79,now()-interval 7 day,0,1,uuid(),sha2(uuid(),256)),
(1,1,'BP',127,76,now()-interval 8 day,0,1,uuid(),sha2(uuid(),256)),
(1,1,'BP',130,77,now()-interval 9 day,0,1,uuid(),sha2(uuid(),256)),
(1,1,'BP',118,78,now()-interval 10 day,0,1,uuid(),sha2(uuid(),256)),
(1,1,'BP',121,79,now()-interval 11 day,0,1,uuid(),sha2(uuid(),256)),
(1,1,'BP',124,76,now()-interval 12 day,0,1,uuid(),sha2(uuid(),256)),
(1,1,'BP',127,77,now()-interval 13 day,0,1,uuid(),sha2(uuid(),256)),
(1,1,'BP',130,78,now()-interval 32 day,0,1,uuid(),sha2(uuid(),256));
INSERT INTO alert(number,elder_id,reporter_id,source,dedup_key,level,initial_level,status,owner_id,snapshot_revision_id,round_due_at,payload_hash,rule_id,summary,accept_due_at,resolve_due_at,created_at,accepted_at,resolved_at,closed_at,overdue_at,outcome,result_text) VALUES('DEMO001',1,1,'SOS',uuid(),'L1','L1','CLOSED',3,1,now()-interval 18 minute,sha2(uuid(),256),1,'演示求助 1',now()-interval 18 minute,now()-interval 5 minute,now()-interval 20 minute,now()-interval 19 minute,now()-interval 12 minute,now()-interval 8 minute,null,'NORMAL','已入户确认安全');
INSERT INTO dispatch(alert_id,round_no,candidate_id,status) VALUES(1,1,3,'TAKEN');
INSERT INTO alert_action(alert_id,actor_id,action,after_status,round_no,request_key,payload_hash,created_at) VALUES
(1,1,'CREATE','PENDING',1,uuid(),sha2(uuid(),256),now()-interval 20 minute),(1,3,'ACCEPT','PROCESSING',1,uuid(),sha2(uuid(),256),now()-interval 19 minute),(1,3,'RESOLVE','RESOLVED',1,uuid(),sha2(uuid(),256),now()-interval 12 minute),(1,4,'REVIEW','CLOSED',1,uuid(),sha2(uuid(),256),now()-interval 8 minute);
INSERT INTO alert(number,elder_id,reporter_id,source,dedup_key,level,initial_level,status,owner_id,snapshot_revision_id,round_due_at,payload_hash,rule_id,summary,accept_due_at,resolve_due_at,created_at,accepted_at,resolved_at,closed_at,overdue_at,outcome,result_text) VALUES('DEMO002',1,1,'SOS',uuid(),'L1','L1','FALSE_ALARM',3,1,now()-interval 18 minute,sha2(uuid(),256),1,'演示求助 2',now()-interval 18 minute,now()-interval 5 minute,now()-interval 20 minute,now()-interval 19 minute,now()-interval 12 minute,now()-interval 8 minute,null,'FALSE_REQUEST','已入户确认安全');
INSERT INTO dispatch(alert_id,round_no,candidate_id,status) VALUES(2,1,3,'TAKEN');
INSERT INTO alert_action(alert_id,actor_id,action,after_status,round_no,request_key,payload_hash,created_at) VALUES
(2,1,'CREATE','PENDING',1,uuid(),sha2(uuid(),256),now()-interval 20 minute),(2,3,'ACCEPT','PROCESSING',1,uuid(),sha2(uuid(),256),now()-interval 19 minute),(2,3,'RESOLVE','RESOLVED',1,uuid(),sha2(uuid(),256),now()-interval 12 minute),(2,4,'REVIEW','FALSE_ALARM',1,uuid(),sha2(uuid(),256),now()-interval 8 minute);
INSERT INTO alert(number,elder_id,reporter_id,source,dedup_key,level,initial_level,status,owner_id,snapshot_revision_id,round_due_at,payload_hash,rule_id,summary,accept_due_at,resolve_due_at,created_at,accepted_at,resolved_at,closed_at,overdue_at,outcome,result_text) VALUES('DEMO003',1,1,'SOS',uuid(),'L1','L1','RESOLVED',3,1,now()-interval 18 minute,sha2(uuid(),256),1,'演示求助 3',now()-interval 18 minute,now()-interval 5 minute,now()-interval 20 minute,now()-interval 19 minute,now()-interval 12 minute,null,null,'NORMAL','已入户确认安全');
INSERT INTO dispatch(alert_id,round_no,candidate_id,status) VALUES(3,1,3,'TAKEN');
INSERT INTO alert_action(alert_id,actor_id,action,after_status,round_no,request_key,payload_hash,created_at) VALUES
(3,1,'CREATE','PENDING',1,uuid(),sha2(uuid(),256),now()-interval 20 minute),(3,3,'ACCEPT','PROCESSING',1,uuid(),sha2(uuid(),256),now()-interval 19 minute),(3,3,'RESOLVE','RESOLVED',1,uuid(),sha2(uuid(),256),now()-interval 12 minute);
INSERT INTO alert(number,elder_id,reporter_id,source,dedup_key,level,initial_level,status,owner_id,snapshot_revision_id,round_due_at,payload_hash,rule_id,summary,accept_due_at,resolve_due_at,created_at,accepted_at,resolved_at,closed_at,overdue_at,outcome,result_text) VALUES('DEMO004',1,1,'SOS',uuid(),'L1','L1','PROCESSING',3,1,now()-interval 18 minute,sha2(uuid(),256),1,'演示求助 4',now()-interval 18 minute,now()-interval 5 minute,now()-interval 20 minute,now()-interval 19 minute,null,null,now()-interval 4 minute,null,null);
INSERT INTO dispatch(alert_id,round_no,candidate_id,status) VALUES(4,1,3,'TAKEN');
INSERT INTO alert_action(alert_id,actor_id,action,after_status,round_no,request_key,payload_hash,created_at) VALUES
(4,1,'CREATE','PENDING',1,uuid(),sha2(uuid(),256),now()-interval 20 minute),(4,3,'ACCEPT','PROCESSING',1,uuid(),sha2(uuid(),256),now()-interval 19 minute);
INSERT INTO alert(number,elder_id,reporter_id,source,dedup_key,level,initial_level,status,owner_id,snapshot_revision_id,round_due_at,payload_hash,rule_id,summary,accept_due_at,resolve_due_at,created_at,accepted_at,resolved_at,closed_at,overdue_at,outcome,result_text) VALUES('DEMO005',1,1,'SOS',uuid(),'L1','L1','PENDING',null,1,now()-interval 18 minute,sha2(uuid(),256),1,'演示求助 5',now()-interval 18 minute,now()-interval 5 minute,now()-interval 20 minute,null,null,null,now()-interval 4 minute,null,null);
INSERT INTO dispatch(alert_id,round_no,candidate_id,status) VALUES(5,1,3,'OFFERED');
INSERT INTO alert_action(alert_id,actor_id,action,after_status,round_no,request_key,payload_hash,created_at) VALUES
(5,1,'CREATE','PENDING',1,uuid(),sha2(uuid(),256),now()-interval 20 minute);
INSERT INTO feedback(alert_id,resolution_action_id,user_id,decision,rating,comment) VALUES(1,3,1,'CONFIRM',5,'已解决');
INSERT INTO inbox(recipient_id,topic,biz_type,biz_id,title,body,dedup_key) SELECT id,'ALERT','ALERT',5,'紧急求助','请查看处置进度',uuid() FROM sys_user WHERE id<=5;
INSERT INTO schema_migration VALUES('001',sha2('guard-001',256),now(3));
