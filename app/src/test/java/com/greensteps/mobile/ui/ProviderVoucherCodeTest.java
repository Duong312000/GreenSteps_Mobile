package com.greensteps.mobile.ui;

import org.junit.Test;
import static org.junit.Assert.*;

public class ProviderVoucherCodeTest {
    @Test public void acceptsIssuedFormats() {
        assertEquals("EV-1234567890", ProviderVoucherCode.fromScan("EV-1234567890"));
        assertEquals("EV-0123456789abcdef01234567",
                ProviderVoucherCode.fromScan(" EV-0123456789abcdef01234567 "));
        assertEquals("EV-B-0123456789abcdef0123456789abcdef",
                ProviderVoucherCode.fromScan("EV-B-0123456789abcdef0123456789abcdef"));
        assertEquals("EV-TR-0123456789abcdef0123456789abcdef",
                ProviderVoucherCode.fromScan("EV-TR-0123456789abcdef0123456789abcdef"));
    }
    @Test public void rejectsMalformedOrForeignContent() {
        assertNull(ProviderVoucherCode.fromScan(null));
        assertNull(ProviderVoucherCode.fromScan(""));
        assertNull(ProviderVoucherCode.fromScan("https://example.com/EV-1234567890"));
        assertNull(ProviderVoucherCode.fromScan("{\"code\":\"EV-1234567890\"}"));
        assertNull(ProviderVoucherCode.fromScan("EV-123456789"));
        assertNull(ProviderVoucherCode.fromScan("EV-1234567890\nEV-9876543210"));
        assertNull(ProviderVoucherCode.fromScan("EV-TR-invalid"));
        assertNull(ProviderVoucherCode.fromScan(" ".repeat(100) + "EV-1234567890"));
    }
}