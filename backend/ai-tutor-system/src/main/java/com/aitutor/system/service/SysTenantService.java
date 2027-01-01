package com.aitutor.system.service;

import com.aitutor.system.entity.SysTenant;
import com.aitutor.system.mapper.SysTenantMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import org.springframework.stereotype.Service;

/**
 * 租户查询服务。
 */
@Service
public class SysTenantService {

    private final SysTenantMapper tenantMapper;

    public SysTenantService(SysTenantMapper tenantMapper) {
        this.tenantMapper = tenantMapper;
    }

    /**
     * 按租户编码查询未删除的租户（sys_tenant 为平台级表，不参与租户行级隔离）。
     */
    public SysTenant findByCode(String tenantCode) {
        return tenantMapper.selectOne(Wrappers.<SysTenant>lambdaQuery()
                .eq(SysTenant::getTenantCode, tenantCode)
                .last("LIMIT 1"));
    }

    public SysTenant findById(Long id) {
        return tenantMapper.selectById(id);
    }
}
