package com.greensteps.mobile.data.network;

import android.content.Context;

import com.greensteps.mobile.config.AppConfig;

import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

public final class ApiClient {
    private static volatile GreenStepsApi instance;

    private ApiClient() {}

    public static GreenStepsApi get(Context context) {
        if (instance == null) {
            synchronized (ApiClient.class) {
                if (instance == null) {
                    OkHttpClient client = EndpointGuard.configure(new OkHttpClient.Builder())
                            .addInterceptor(new AuthInterceptor(context))
                            .connectTimeout(AppConfig.NETWORK_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                            .readTimeout(AppConfig.NETWORK_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                            .writeTimeout(AppConfig.NETWORK_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                            .build();

                    Retrofit retrofit = new Retrofit.Builder()
                            .baseUrl(AppConfig.API_BASE_URL)
                            .client(client)
                            .addConverterFactory(GsonConverterFactory.create())
                            .build();

                    instance = retrofit.create(GreenStepsApi.class);
                }
            }
        }
        return instance;
    }
}
