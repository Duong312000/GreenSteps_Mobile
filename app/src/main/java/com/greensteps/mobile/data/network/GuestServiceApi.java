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
import retrofit2.http.Header;
import retrofit2.http.POST;

/** Dedicated accountless single-provider pilot; no AuthInterceptor or auto-login fallback. */
public interface GuestServiceApi {
    @POST("guest-services/quote") Call<GuestItineraryModels.QuoteResponse> quote(@Header("Authorization") String authorization,@Body GuestItineraryModels.ServiceQuoteRequest request);
    default Call<GuestItineraryModels.QuoteResponse> quote(GuestItineraryModels.ServiceQuoteRequest request){return quote(null,request);}
    @POST("guest-services/checkout") Call<BookingModels.CreateBookingResponse> checkout(@Header("Authorization") String authorization,@Body GuestItineraryModels.CheckoutRequest request);
    default Call<BookingModels.CreateBookingResponse> checkout(GuestItineraryModels.CheckoutRequest request){return checkout(null,request);}
        static GuestServiceApi get(){
      if(com.greensteps.mobile.BuildConfig.STAGING&&com.greensteps.mobile.BuildConfig.LOCAL_DIAGNOSTICS&&!com.greensteps.mobile.BuildConfig.STAGING_CONFIGURED){
        GuestServiceApi fixture=Holder.stagingFixture;if(fixture!=null)return fixture;
      }
      return Holder.INSTANCE;
    }
    /** Isolated instrumentation seam: only unconfigured diagnostic staging can install a fake API.
        Normal and configured staging clients always keep the guarded original holder. */
    static void setStagingFixture(GuestServiceApi fixture){
      if(!com.greensteps.mobile.BuildConfig.STAGING||!com.greensteps.mobile.BuildConfig.LOCAL_DIAGNOSTICS||com.greensteps.mobile.BuildConfig.STAGING_CONFIGURED)
        throw new IllegalStateException("Guest fixture unavailable outside isolated staging");
      Holder.stagingFixture=fixture;
    }
    final class Holder {
      static volatile GuestServiceApi stagingFixture;
      static final GuestServiceApi INSTANCE=new Retrofit.Builder().baseUrl(AppConfig.API_BASE_URL)
          .client(EndpointGuard.configure(new OkHttpClient.Builder()).connectTimeout(AppConfig.NETWORK_TIMEOUT_SECONDS,TimeUnit.SECONDS)
              .readTimeout(AppConfig.NETWORK_TIMEOUT_SECONDS,TimeUnit.SECONDS).writeTimeout(AppConfig.NETWORK_TIMEOUT_SECONDS,TimeUnit.SECONDS).build())
          .addConverterFactory(GsonConverterFactory.create()).build().create(GuestServiceApi.class);
      private Holder(){}
    }
}