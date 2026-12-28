package com.greensteps.mobile.ui;

/** Quote display: discount is provisional until order is confirmed by server. */
record CheckoutAmounts(double total, double dueBeforeVoucher, double voucher) {
    double discount() { return Double.isFinite(voucher) ? Math.max(0,Math.min(dueBeforeVoucher,voucher)) : 0; }
    double due() { return Math.max(0,dueBeforeVoucher-discount()); }
    double later() { return Math.max(0,total-due()); }
    boolean partial() { return later()>0; }
}
