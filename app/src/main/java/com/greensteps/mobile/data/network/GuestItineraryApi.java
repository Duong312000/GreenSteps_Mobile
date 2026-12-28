package com.greensteps.mobile.data.network;
import com.greensteps.mobile.config.AppConfig;
import com.greensteps.mobile.data.model.GuestItineraryModels;
import com.greensteps.mobile.data.model.BookingModels;
import java.util.concurrent.TimeUnit;
import okhttp3.OkHttpClient;
import retrofit2.Call;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;
import retrofit2.http.Body;
import retrofit2.http.POST;

/** Separate unauthenticated service: no login token and no creation of an account. */
public interface GuestItineraryApi {
    @POST("guest-itineraries/quote") Call<GuestItineraryModels.QuoteResponse> quote(@Body GuestItineraryModels.QuoteRequest request);
    @POST("guest-itineraries/checkout") Call<BookingModels.CreateBookingResponse> checkout(@Body GuestItineraryModels.CheckoutRequest request);
    static GuestItineraryApi get(){return Holder.INSTANCE;}
    final class Holder {
        static final GuestItineraryApi INSTANCE=new Retrofit.Builder().baseUrl(AppConfig.API_BASE_URL)
            .client(EndpointGuard.configure(new OkHttpClient.Builder()).connectTimeout(AppConfig.NETWORK_TIMEOUT_SECONDS,TimeUnit.SECONDS)
                    .readTimeout(AppConfig.NETWORK_TIMEOUT_SECONDS,TimeUnit.SECONDS).writeTimeout(AppConfig.NETWORK_TIMEOUT_SECONDS,TimeUnit.SECONDS).build())
            .addConverterFactory(GsonConverterFactory.create()).build().create(GuestItineraryApi.class);
        private Holder(){}
    }
}