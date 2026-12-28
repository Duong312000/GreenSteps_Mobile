package com.greensteps.mobile.data.network;
import com.greensteps.mobile.config.AppConfig;
import com.greensteps.mobile.data.model.GuestItineraryModels;
import java.util.List;
import java.util.concurrent.TimeUnit;
import okhttp3.OkHttpClient;
import retrofit2.Call;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;
import retrofit2.http.*;
public interface BundlePilotApi {
    record Line(String kind,String targetId,String bookingDate,Integer guests,String roomId,Integer roomCount,String checkOutDate,String pickupStopId,String dropoffStopId,String rentalStart,String rentalEnd){
        public static Line service(String kind,String id,String date,int guests,String room,Integer rooms,String out){return new Line(kind,id,date,guests,room,rooms,out,null,null,null,null);}
        public static Line transport(TransportPilotApi.QuoteRequest q){return new Line(q.kind(),q.targetId(),null,q.guests(),null,null,null,q.pickupStopId(),q.dropoffStopId(),q.rentalStart(),q.rentalEnd());}
    }
    record QuoteRequest(List<Line> lines,List<String> nonPayable){}
    class Allocation {public String id,kind,targetId,name,bookingDate,start,end,status,bookingStatus,paymentStatus,managementCapability,reason;public long total,deposit,remaining,amount,securityDepositAtPickup;}
    class Pricing {public List<Allocation> partnerLines,excludedLines;public long total,subtotal,deposit,amountDueNow,remaining;}
    class Quote{public boolean success,checkoutEnabled;public String quoteToken,message;public Pricing pricing;}
    class Order{public boolean success;public String bookingId,status,paymentStatus,sepayPaymentCapability,guestManagementCapability,message;public List<Allocation> lines;public Pricing pricing;public long paid,refunded,remainingCaptured;}
    class Orders {public boolean success;public List<Order> orders;}
    @POST("guest-bundles/quote") Call<Quote> quote(@Header("Authorization") String auth,@Body QuoteRequest req);
    @POST("guest-bundles/checkout") Call<Order> checkout(@Header("Authorization") String auth,@Body GuestItineraryModels.CheckoutRequest req);
    @GET("guest-bundles/me") Call<Orders> list(@Header("Authorization") String auth);
    @GET("guest-bundles/{id}") Call<Order> detail(@Header("Authorization") String auth,@Header("x-bundle-management-capability") String key,@Path("id") String id);
    @POST("guest-bundles/{id}/cancel") Call<Order> cancel(@Header("Authorization") String auth,@Header("x-bundle-management-capability") String key,@Path("id") String id,@Body java.util.Map<String,String> body);
    static BundlePilotApi get(){return Holder.INSTANCE;}
    final class Holder {
        static final BundlePilotApi INSTANCE=new Retrofit.Builder().baseUrl(AppConfig.API_BASE_URL)
          .client(EndpointGuard.configure(new OkHttpClient.Builder()).connectTimeout(AppConfig.NETWORK_TIMEOUT_SECONDS,TimeUnit.SECONDS)
          .readTimeout(AppConfig.NETWORK_TIMEOUT_SECONDS,TimeUnit.SECONDS).writeTimeout(AppConfig.NETWORK_TIMEOUT_SECONDS,TimeUnit.SECONDS).build())
          .addConverterFactory(GsonConverterFactory.create()).build().create(BundlePilotApi.class);
    }
}
