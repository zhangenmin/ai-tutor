-- =====================================================================
-- V2__init_seed_data.sql
-- 第一阶段初始化种子数据：1 个演示租户、1 个管理员账号、1 条示例学生档案
--
-- 管理员初始账号：租户编码 demo / 用户名 admin / 密码 Admin@123456
-- 说明：password_hash 为 BCrypt 哈希，不是明文密码；该账号仅用于本地开发与首次登录验证，
--       生产环境部署后必须立即修改密码（或删除本迁移中的种子账号）。
-- =====================================================================

INSERT INTO sys_tenant (tenant_code, tenant_name, plan_code, contact_name, contact_email, status)
VALUES ('demo', 'AI 私教演示租户', 'FREE', '林老师', 'admin@aitutor.local', 1);

INSERT INTO sys_user (tenant_id, username, password_hash, nickname, email, role_code, status)
SELECT id,
       'admin',
       '$2a$10$IaV.9UscQRPwkhBRJI677uhrByu.iW6Z8VXB4sOr/AdC1gA/cIlcq',
       '林老师',
       'admin@aitutor.local',
       'TENANT_ADMIN',
       1
FROM sys_tenant
WHERE tenant_code = 'demo';

INSERT INTO student (tenant_id, student_no, name, nickname, gender, birth_date, grade, school,
                     guardian_name, guardian_phone, status, remark)
SELECT id,
       'S20260001',
       '林小满',
       '小满',
       2,
       DATE '2014-09-01',
       '初一',
       '示范实验中学',
       '林妈妈',
       '13800000000',
       1,
       'Flyway 种子数据，用于验证租户隔离与学生档案接口'
FROM sys_tenant
WHERE tenant_code = 'demo';
