package com.greensteps.mobile.data.network;

import com.greensteps.mobile.config.AppConfig;
import com.greensteps.mobile.data.model.GuestItineraryModels;
import com.greensteps.mobile.data.model.FullApiModels;
import java.util.List;
import java.util.concurrent.TimeUnit;
import okhttp3.OkHttpClient;
import retrofit2.Call;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;
import retrofit2.http.*;

public interface TransportPilotApi {
    record QuoteRequest(String kind,String targetId,Integer guests,String pickupStopId,String dropoffStopId,String rentalStart,String rentalEnd) {
        public static QuoteRequest from(FullApiModels.TransportBookingRequest r){return r.rental_id!=null?new QuoteRequest("rental",r.rental_id,null,null,null,r.rental_start,r.rental_end):new QuoteRequest("trip",r.trip_id,r.passenger_count,r.pickup_stop_id,r.dropoff_stop_id,null,null);}
    }
    class Pricing {public long total,subtotal,amountDueNow,remaining,securityDepositAtPickup;}
    class Details {public String name;public com.google.gson.JsonElement pickup,dropoff;}
    class Quote {public String quoteToken,name,start,end,cancellationStart;public int cancellationHours;public com.google.gson.JsonElement pickup,dropoff;public Pricing pricing;public boolean checkoutEnabled;}
    class Order {public String id,kind,offerId,serviceStart,serviceEnd,status,bookingStatus,paymentStatus,bundleParentId,evoucherCode,sepayPaymentCapability,managementCapability,cancellationStart;public int cancellationHours;public Pricing pricing;public Details details;}
    class Result<T>{public boolean success;public String message,code;public T data;}
    @POST("transport/pilot/quote") Call<Result<Quote>> quote(@Header("Authorization") String auth,@Body QuoteRequest request);
    @POST("transport/pilot/checkout") Call<Result<Order>> checkout(@Header("Authorization") String auth,@Body GuestItineraryModels.CheckoutRequest request);
    @GET("transport/pilot/orders/me") Call<Result<List<Order>>> orders(@Header("Authorization") String auth);
    @GET("transport/pilot/orders/{id}") Call<Result<Order>> detail(@Header("Authorization") String auth,@Header("x-transport-management-capability") String key,@Path("id") String id);
    @POST("transport/pilot/orders/{id}/change-quote") Call<Result<Quote>> quoteChange(@Header("Authorization") String auth,@Header("x-transport-management-capability") String key,@Path("id") String id,@Body QuoteRequest request);
    @POST("transport/pilot/orders/{id}/change-date") Call<Result<Order>> changeDate(@Header("Authorization") String auth,@Header("x-transport-management-capability") String key,@Path("id") String id,@Body java.util.Map<String,String> quote);
    @POST("transport/pilot/orders/{id}/cancel") Call<Result<Order>> cancel(@Header("Authorization") String auth,@Header("x-transport-management-capability") String key,@Path("id") String id,@Body java.util.Map<String,String> body);
    static TransportPilotApi get(){return Holder.INSTANCE;}
    final class Holder {
        static final TransportPilotApi INSTANCE=new Retrofit.Builder().baseUrl(AppConfig.API_BASE_URL)
            .client(EndpointGuard.configure(new OkHttpClient.Builder()).connectTimeout(AppConfig.NETWORK_TIMEOUT_SECONDS,TimeUnit.SECONDS)
               .readTimeout(AppConfig.NETWORK_TIMEOUT_SECONDS,TimeUnit.SECONDS).writeTimeout(AppConfig.NETWORK_TIMEOUT_SECONDS,TimeUnit.SECONDS).build())
            .addConverterFactory(GsonConverterFactory.create()).build().create(TransportPilotApi.class);
    }
}
