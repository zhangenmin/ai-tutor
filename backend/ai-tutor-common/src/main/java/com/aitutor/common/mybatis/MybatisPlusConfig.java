package com.aitutor.common.mybatis;

import com.aitutor.common.tenant.TenantContext;
import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.handler.TenantLineHandler;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.expression.LongValue;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * MyBatis-Plus 全局插件配置：
 * <ul>
 *     <li>租户行级隔离插件：自动为带 {@code tenant_id} 的业务表追加租户条件，平台级表 sys_tenant 除外；</li>
 *     <li>PostgreSQL 分页插件：统一分页查询方言，单页上限 100 条，防止一次拉取过多数据。</li>
 * </ul>
 * 插件顺序约定：多租户插件在前，分页插件在后。
 */
@Configuration
public class MybatisPlusConfig {

    /**
     * 不参与租户隔离的平台级表。
     */
    private static final String TENANT_PLATFORM_TABLE = "sys_tenant";

    private static final long MAX_PAGE_SIZE = 100L;

    @Bean
    public MybatisPlusInterceptor mybatisPlusInterceptor() {
        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();

        interceptor.addInnerInterceptor(new TenantLineInnerInterceptor(new TenantLineHandler() {
            @Override
            public Expression getTenantId() {
                return new LongValue(TenantContext.getRequiredTenantId());
            }

            @Override
            public String getTenantIdColumn() {
                return "tenant_id";
            }

            @Override
            public boolean ignoreTable(String tableName) {
                return TENANT_PLATFORM_TABLE.equalsIgnoreCase(tableName);
            }
        }));

        PaginationInnerInterceptor paginationInterceptor = new PaginationInnerInterceptor(DbType.POSTGRE_SQL);
        paginationInterceptor.setMaxLimit(MAX_PAGE_SIZE);
        paginationInterceptor.setOverflow(false);
        interceptor.addInnerInterceptor(paginationInterceptor);

        return interceptor;
    }
}
