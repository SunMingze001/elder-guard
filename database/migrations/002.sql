-- 统计查询按模拟标识与创建时间过滤，允许迁移失败后重复执行
SET @ddl=IF(EXISTS(SELECT 1 FROM information_schema.statistics WHERE table_schema=DATABASE() AND table_name='alert' AND index_name='idx_simulated_time'),'SELECT 1','CREATE INDEX idx_simulated_time ON alert(simulated,created_at)');
PREPARE apply_index FROM @ddl;
EXECUTE apply_index;
DEALLOCATE PREPARE apply_index;
