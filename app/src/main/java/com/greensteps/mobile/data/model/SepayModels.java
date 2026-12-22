package com.greensteps.mobile.data.model;

import com.google.gson.annotations.SerializedName;

import java.util.Map;

public final class SepayModels {

    public static class CreateSepayRequest {
        public String bookingId;

        public CreateSepayRequest(String bookingId) {
            this.bookingId = bookingId;
        }
    }

    public static class CreateSepayResponse {
        public boolean success;
        public String message;
        public String bookingId;
        public String checkoutUrl;
        public Map<String, String> fields;
    }

    public static class BookingStatusDto {
        public String id;
        public String status;
        @SerializedName("payment_status")
        public String paymentStatus;
        @SerializedName("payment_method")
        public String paymentMethod;
        @SerializedName("paid_amount")
        public double paidAmount;
    }

    public static class PaymentAttemptDto {
        public String status;
        public double amount;
        public String transactionId;
        public boolean reconciliationRequired;
    }

    public static class SepayStatusResponse {
        public boolean success;
        public String message;
        public BookingStatusDto booking;
        public PaymentAttemptDto payment;
    }
}
