package com.greensteps.mobile.domain;

import java.util.Locale;

public final class BookingStateMachine {

    public enum State {
        INIT("Khởi tạo"),
        PENDING("Chờ thanh toán"),
        SUCCESS("Đã xác nhận"),
        FAILED("Thất bại / Đã hủy"),
        EXPIRED("Hết hạn QR"),
        REFUNDED("Đã hoàn tiền");

        private final String labelVi;

        State(String labelVi) {
            this.labelVi = labelVi;
        }

        public String getLabelVi() {
            return labelVi;
        }
    }

    private BookingStateMachine() {}

    public static boolean canTransition(State from, State to) {
        if (from == null || to == null) return false;
        return switch (from) {
            case INIT -> to == State.PENDING || to == State.FAILED;
            case PENDING -> to == State.SUCCESS || to == State.FAILED || to == State.EXPIRED;
            case SUCCESS -> to == State.REFUNDED;
            case FAILED, EXPIRED, REFUNDED -> false;
        };
    }

    public static State fromBackend(String bookingStatus, String paymentStatus, String sepayAttemptStatus) {
        String bs = bookingStatus == null ? "" : bookingStatus.trim().toLowerCase(Locale.ROOT);
        String ps = paymentStatus == null ? "" : paymentStatus.trim().toLowerCase(Locale.ROOT);
        String as = sepayAttemptStatus == null ? "" : sepayAttemptStatus.trim().toLowerCase(Locale.ROOT);

        if ("refunded".equals(bs) || "refunded".equals(ps)) {
            return State.REFUNDED;
        }
        if ("rejected".equals(bs) || "cancelled".equals(bs) || "canceled".equals(bs)) {
            return "expired".equals(ps) || "expired".equals(as) ? State.EXPIRED : State.FAILED;
        }
        if ("succeeded".equals(as) || "deposit_paid".equals(ps) || "paid".equals(ps)
                || "deposit".equals(bs) || "approved".equals(bs) || "completed".equals(bs)) {
            return State.SUCCESS;
        }
        if ("expired".equals(ps) || "expired".equals(as)) {
            return State.EXPIRED;
        }
        if ("failed".equals(ps) || "void".equals(as)) {
            return State.FAILED;
        }
        if ("pending".equals(bs) || "pending".equals(ps) || "pending".equals(as)) {
            return State.PENDING;
        }
        return State.INIT;
    }
}
