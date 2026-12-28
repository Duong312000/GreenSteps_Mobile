package com.greensteps.mobile.data.model;

import com.google.gson.annotations.SerializedName;

public final class BookingModels {

    public static class CreateBookingRequest {
        public String type; // "tour" or "service"
        public String targetId;
        public String bookingDate; // YYYY-MM-DD
        public int guests;
        public String paymentMethod; // "sepay" or "wallet"
        public String customerName;
        public String customerPhone;
        public String customerEmail;
        public String voucherCode;
        public String roomId;
        public Integer roomCount;
        public String checkOutDate;
        public String flashSaleId;

        public CreateBookingRequest(String type, String targetId, String bookingDate, int guests,
                                    String paymentMethod, String customerName, String customerPhone, String customerEmail) {
            this.type = type;
            this.targetId = targetId;
            this.bookingDate = bookingDate;
            this.guests = guests;
            this.paymentMethod = paymentMethod;
            this.customerName = customerName;
            this.customerPhone = customerPhone;
            this.customerEmail = customerEmail;
        }
    }

    public static class PaymentSummary {
        public double amount;
        public String status;
        @SerializedName("transfer_reference")
        public String transferReference;
    }

    public static class CreateBookingResponse {
        public boolean success;
        public String message;
        public String bookingId;
        public String sepayPaymentCapability;
        public String guestManagementCapability;
        public PaymentSummary payment;
    }

    public static class DetailResponse {
        public boolean success;
        public BookingItem booking;
    }

    public static class LookupResponse {
        public boolean success;
        public java.util.List<BookingItem> bookings;
    }

    public static class BookingItem {
        public String phone;
        public String email;
        public boolean matches(String query) {
            String key = query.trim();
            if (key.isEmpty()) return false;
            if (key.equalsIgnoreCase(id) || key.equalsIgnoreCase(email)) return true;
            return phone != null && key.matches("[+0-9 ()-]+") && key.matches(".*[0-9].*")
                    && phone.replaceAll("[^0-9]", "").equals(key.replaceAll("[^0-9]", ""));
        }

        @SerializedName("escrow_status") public String escrowStatus;
        @SerializedName("evoucher_code") public String evoucherCode;
        public String evoucher;
        @SerializedName("check_out_date") public String checkOutDate;

        @SerializedName("operation_status") public String operationStatus;

        public boolean completedTour() {
            return ("tour".equals(type) || (type == null && tourTitle != null))
                    && ("completed".equals(status) || "completed".equals(operationStatus))
                    && !"refunded".equals(escrowStatus) && !"refund_pending".equals(escrowStatus)
                    && !"refunded".equals(paymentStatus) && !"expired".equals(paymentStatus)
                    && com.greensteps.mobile.domain.BookingStateMachine.fromBackend(status, paymentStatus, null)
                    == com.greensteps.mobile.domain.BookingStateMachine.State.SUCCESS;
        }

        public String displayStatus() {
            com.greensteps.mobile.domain.BookingStateMachine.State state =
                    com.greensteps.mobile.domain.BookingStateMachine.fromBackend(status, paymentStatus, null);
            if (state == com.greensteps.mobile.domain.BookingStateMachine.State.FAILED
                    && "refunded".equals(escrowStatus)) return "Đã hoàn tiền";
            if (state != com.greensteps.mobile.domain.BookingStateMachine.State.SUCCESS) return state.getLabelVi();
            if ("refund_pending".equals(escrowStatus)) return "Chờ hoàn tiền";
            if ("completed".equals(status) || "completed".equals(operationStatus)) return "Hoàn thành";
            if ("in_progress".equals(operationStatus) || "ongoing".equals(operationStatus)) return "Đang diễn ra";
            return "Đã xác nhận";
        }

        public boolean canCancel() {
            return editable() && ("pending".equals(status)
                    || ("deposit".equals(status) && "holding".equals(escrowStatus)));
        }

        public boolean editable() {
            return !"completed".equals(operationStatus) && !"in_progress".equals(operationStatus)
                    && !"ongoing".equals(operationStatus) && !"refund_pending".equals(escrowStatus)
                    && ("pending".equals(status) || "approved".equals(status) || "deposit".equals(status)
                    || "confirmed".equals(status)) && !"refunded".equals(paymentStatus)
                    && !"expired".equals(paymentStatus);
        }

        public String id;
        public String type;
        public String title;
        @SerializedName(value="service_name", alternate={"name_service"})
        public String serviceName;
        @SerializedName(value="tour_title", alternate={"tour_name"})
        public String tourTitle;
        public String status;
        @SerializedName("payment_status")
        public String paymentStatus;
        @SerializedName("payment_method")
        public String paymentMethod;
        public Double value;
        @SerializedName("booking_date")
        public String bookingDate;
        public Integer guests;

        public String getDisplayTitle() {
            if (title != null && !title.isEmpty()) return title;
            if (tourTitle != null && !tourTitle.isEmpty()) return tourTitle;
            if (serviceName != null && !serviceName.isEmpty()) return serviceName;
            return "Đơn đặt chỗ #" + (id != null ? id : "");
        }
    }

    public static class CancelBookingRequest {
        public String bookingId;
        public String reason;

        public CancelBookingRequest(String bookingId, String reason) {
            this.bookingId = bookingId;
            this.reason = reason;
        }
    }

    public static class BasicResponse {
        public Long revision;
        public Boolean merged, duplicate;
        public String collaborationRole, inviteId, expiresAt, inviteUrl;
        public String code;
        public String itineraryId;
        public Boolean saved;
        public boolean success;
        public String message;
    }
}
