package com.greensteps.mobile.ui;

import java.util.regex.Pattern;

/** Accept only the voucher formats actually issued by the GreenSteps backend.
 * This validates syntax, not ownership, eligibility or payment/check-in status. */
public final class ProviderVoucherCode {
    private ProviderVoucherCode() {}
    private static final Pattern CODE = Pattern.compile(
            "(?:EV-(?:[0-9]{10}|[0-9a-f]{24})|EV-(?:B|TR)-[0-9a-f]{32})");

    public static String fromScan(String raw) {
        if (raw == null || raw.isEmpty() || raw.length() > 100) return null;
        String code = raw.trim();
        return CODE.matcher(code).matches() ? code : null;
    }
}