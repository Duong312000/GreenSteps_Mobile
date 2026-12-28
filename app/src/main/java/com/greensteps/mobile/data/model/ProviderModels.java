package com.greensteps.mobile.data.model;
import java.util.List;
public final class ProviderModels {
    private ProviderModels(){}
    public static final class Order {
        public String id,type,serviceType,serviceName,status,bookingStatus,paymentStatus,escrowStatus,operationStatus,bookingDate,checkOutDate;
        public Integer guests; public Double bookingValue;
        public Boolean canAccept,canCheckIn,canComplete;
        public boolean actionable(){return Boolean.TRUE.equals(canAccept)||Boolean.TRUE.equals(canCheckIn)||Boolean.TRUE.equals(canComplete);}
    }
    public static final class OrdersResponse {public boolean success; public String message; public List<Order> orders; public Boolean hasMore,truncated; public Integer total;}
    public static final class ActionResponse {public boolean success; public String message; public Order order;}
    public static final class CheckInRequest {public String evoucherCode;public CheckInRequest(String code){evoucherCode=code;}}
}
