package com.aitutor.system.mapper;

import com.aitutor.system.entity.SysTenant;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

/**
 * 租户表 Mapper。sys_tenant 为平台级表，不参与租户行级隔离。
 */
public interface SysTenantMapper extends BaseMapper<SysTenant> {
}
