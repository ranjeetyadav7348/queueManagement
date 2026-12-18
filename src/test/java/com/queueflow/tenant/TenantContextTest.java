package com.queueflow.tenant;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TenantContextTest {

    @AfterEach
    void clearAfterEachTest() {
        TenantContext.clear();
    }

    @Test
    void startsEmpty() {
        assertNull(TenantContext.getTenantId());
        assertFalse(TenantContext.isBypass());
    }

    @Test
    void clearRemovesTenantIdAndBypassFlag() {
        TenantContext.setTenantId(42L);
        TenantContext.runWithBypass(() -> null);
        TenantContext.clear();

        assertNull(TenantContext.getTenantId());
        assertFalse(TenantContext.isBypass());
    }

    @Test
    void bypassIsScopedToTheSupplierCallOnly() {
        TenantContext.setTenantId(7L);
        assertFalse(TenantContext.isBypass());

        String result = TenantContext.runWithBypass(() -> {
            assertTrue(TenantContext.isBypass());
            return "ran-with-bypass";
        });

        assertEquals("ran-with-bypass", result);
        assertFalse(TenantContext.isBypass(), "bypass must not leak past the call that needed it");
        assertEquals(7L, TenantContext.getTenantId(), "tenant id is untouched by a bypass call");
    }

    @Test
    void bypassClearsEvenIfActionThrows() {
        assertThrows(RuntimeException.class, () -> TenantContext.runWithBypass(() -> {
            throw new RuntimeException("boom");
        }));
        assertFalse(TenantContext.isBypass());
    }
}
