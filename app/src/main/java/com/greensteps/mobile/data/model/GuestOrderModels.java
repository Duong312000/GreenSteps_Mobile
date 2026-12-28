package com.greensteps.mobile.data.model;
import java.util.List;
public final class GuestOrderModels {
    private GuestOrderModels(){}
    public static final class Detail {
        public boolean success;
        public BookingModels.BookingItem booking;
        public List<String> allowedActions;
        public List<Review> requests;
    }
    public static final class Review {
        public String id,type,status,requestedDate,createdAt,stage,nextStep,rejectionReason,updatedAt;
    }
    public static final class Request {
        public final String type,date,reason;
        public Request(String type,String date,String reason){this.type=type;this.date=date;this.reason=reason;}
    }
    public static final class SubmitResponse {
        public boolean success,alreadySubmitted;
        public Review request;
    }
    public static final class RecoveryStart {
        public final String bookingId,email;
        public RecoveryStart(String id,String email){this.bookingId=id;this.email=email;}
    }
    public static final class RecoveryVerify {
        public final String bookingId,challenge,otp;
        public RecoveryVerify(String id,String challenge,String otp){bookingId=id;this.challenge=challenge;this.otp=otp;}
    }
    public static final class RecoveryResponse {
        public boolean success;
        public String challenge,bookingId,managementCapability,kind,sepayPaymentCapability;
    }
    public static String actionName(String type) {
        return switch(type==null?"":type){
            case "date_change" -> "Đổi ngày";
            case "cancel_booking" -> "Hủy đơn";
            case "refund" -> "Yêu cầu hoàn tiền";
            default -> "Yêu cầu khác";
        };
    }
    public static String statusName(String type) {
        return switch(type==null?"":type){
            case "pending" -> "Đang chờ rà soát";
            case "pending_refund" -> "Đang đối soát, chưa hoàn tiền";
            case "checking" -> "Đang xử lý";
            case "rejected" -> "Đã từ chối";
            case "completed" -> "Đã xử lý";
            default -> "Cần kiểm tra trạng thái trực tuyến";
        };
    }
    public static boolean blocksTicket(List<Review> requests) {
        if(requests==null)return false;
        for(var q:requests) if(q!=null && ("cancel_booking".equals(q.type)||"refund".equals(q.type)) && !"rejected".equals(q.status) && !"completed".equals(q.status))return true;
        return false;
    }
}
