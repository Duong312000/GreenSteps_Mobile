package com.greensteps.mobile.data.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Only catalog service identifiers and a time/day are sent for a guest quote. */
public final class GuestItineraryModels {
    private GuestItineraryModels() {}
    public record Line(String serviceId,int day,String time) {}
    public record QuoteRequest(String bookingDate,int guests,int days,List<Line> lines) {
        public static QuoteRequest from(FullApiModels.SaveItineraryRequest plan,String bookingDate,int guests) {
            List<Line> out=new ArrayList<>();
            if(plan.daysData!=null)for(int i=0;i<plan.daysData.size();i++){
                List<Map<String,Object>> rows=plan.daysData.get(i);if(rows==null)continue;
                for(Map<String,Object> row:rows){
                    if(row==null)continue;
                    String id=first(row,"service_id","serviceId","greenServiceId");
                    if(!id.isEmpty())out.add(new Line(id,i+1,first(row,"time")));
                }
            }
            return new QuoteRequest(bookingDate,guests,Math.max(plan.days,plan.daysData==null?0:plan.daysData.size()),out);
        }
        private static String first(Map<String,Object> row,String... names){
            for(String n:names){
                Object val=row.get(n);
                if(val instanceof String s&&!s.isBlank())return s.trim();
                if(val instanceof com.google.gson.JsonPrimitive p&&p.isString()&&!p.getAsString().isBlank())return p.getAsString().trim();
            }
            return "";
        }
    }
    public static class QuoteLine {
        public String serviceId,name,serviceDate,reason,time;
        public int day;
        public double unitPrice,total;
    }
    public static class QuotePricing extends FullApiModels.Pricing {
        public List<QuoteLine> partnerLines,excludedLines;
    }
    public static class QuoteResponse {
        public boolean success,checkoutEnabled;
        public String quoteToken,message;
        public long expiresAt;
        public QuotePricing pricing;
    }
    public record ServiceQuoteRequest(String targetId,String bookingDate,int guests,String roomId,Integer roomCount,String checkOutDate,String kind) { public ServiceQuoteRequest(String targetId,String bookingDate,int guests,String roomId,Integer roomCount,String checkOutDate){this(targetId,bookingDate,guests,roomId,roomCount,checkOutDate,null);} }
    public record CheckoutRequest(String quoteToken,String customerName,String customerEmail,String customerPhone) {}
    /** Persist before first request; a network retry uses the same signed quote/contact. */
    public static class Pending {
        public String quoteToken,bookDate,title,name,email,phone,bookingId,paymentCapability,managementCapability;
        public int guests;
        public Double amount;
        public Pending() {}
        public Pending(String token,String date,String title,int guests,GuestContact contact){
            quoteToken=token;bookDate=date;this.title=title;this.guests=guests;name=contact.name();email=contact.email();phone=contact.phone();
        }
        public CheckoutRequest checkout(){return new CheckoutRequest(quoteToken,name,email,phone);}
        public boolean complete(){return bookingId!=null&&!bookingId.isBlank()&&paymentCapability!=null&&!paymentCapability.isBlank();}
        public boolean retryable(){return quoteToken!=null&&!quoteToken.isBlank()&&name!=null&&email!=null&&phone!=null;}
        public void finish(BookingModels.CreateBookingResponse order){
            bookingId=order.bookingId;paymentCapability=order.sepayPaymentCapability;managementCapability=order.guestManagementCapability;
            amount=order.payment==null?null:order.payment.amount;quoteToken=null;name=null;email=null;phone=null;
        }
    }
}