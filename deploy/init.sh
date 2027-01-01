#!/bin/bash
set -eo pipefail
# 此处只导入虚构资料，业务密码在数据库就绪后单独设置。
MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql --protocol=socket -uroot --default-character-set=utf8mb4 --database="$MYSQL_DATABASE" < /seed/data.sql
