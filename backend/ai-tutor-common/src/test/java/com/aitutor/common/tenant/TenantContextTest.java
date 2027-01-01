package com.aitutor.common.tenant;

import com.aitutor.common.exception.BusinessException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TenantContextTest {

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    @Test
    void shouldExposeTenantAndUserAfterSet() {
        TenantContext.set(new TenantContext.TenantInfo(1L, 100L, "admin", "TENANT_ADMIN"));

        assertEquals(1L, TenantContext.getTenantId());
        assertEquals(100L, TenantContext.getUserId());
        assertEquals(1L, TenantContext.getRequiredTenantId());
    }

    @Test
    void shouldReturnNullWhenContextMissing() {
        assertNull(TenantContext.get());
        assertNull(TenantContext.getTenantId());
        assertNull(TenantContext.getUserId());
    }

    @Test
    void requiredTenantIdShouldThrowUnauthorizedWithoutContext() {
        BusinessException exception = assertThrows(BusinessException.class, TenantContext::getRequiredTenantId);

        assertEquals(401, exception.getCode());
    }

    @Test
    void clearShouldRemoveContext() {
        TenantContext.set(new TenantContext.TenantInfo(1L, 100L, "admin", "TENANT_ADMIN"));
        TenantContext.clear();

        assertNull(TenantContext.get());
    }
}
