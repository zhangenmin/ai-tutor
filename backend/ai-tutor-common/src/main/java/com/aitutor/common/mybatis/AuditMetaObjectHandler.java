package com.aitutor.common.mybatis;

import com.aitutor.common.tenant.TenantContext;
import com.baomidou.mybatisplus.core.handlers.MetaObjectHandler;
import org.apache.ibatis.reflection.MetaObject;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;

/**
 * 审计字段自动填充：createdAt / updatedAt / createdBy / updatedBy。
 * <p>tenant_id 由 MyBatis-Plus 租户拦截器在 INSERT 时自动写入，不在实体中手工赋值，
 * 避免业务代码遗漏或写错租户。
 */
public class AuditMetaObjectHandler implements MetaObjectHandler {

    @Override
    public void insertFill(MetaObject metaObject) {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        strictInsertFill(metaObject, "createdAt", OffsetDateTime.class, now);
        strictInsertFill(metaObject, "updatedAt", OffsetDateTime.class, now);
        Long userId = TenantContext.getUserId();
        if (userId != null) {
            strictInsertFill(metaObject, "createdBy", Long.class, userId);
            strictInsertFill(metaObject, "updatedBy", Long.class, userId);
        }
    }

    @Override
    public void updateFill(MetaObject metaObject) {
        // 更新场景下强制覆盖 updatedAt / updatedBy：strictUpdateFill 在实体已带有旧值时不保证覆盖
        if (metaObject.hasSetter("updatedAt")) {
            setFieldValByName("updatedAt", OffsetDateTime.now(ZoneOffset.UTC), metaObject);
        }
        Long userId = TenantContext.getUserId();
        if (userId != null && metaObject.hasSetter("updatedBy")) {
            setFieldValByName("updatedBy", userId, metaObject);
        }
    }
}
