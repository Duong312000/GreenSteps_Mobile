package com.greensteps.mobile.data.network;

import android.content.Context;

import androidx.annotation.NonNull;

import com.greensteps.mobile.data.local.SessionManager;

import java.io.IOException;

import okhttp3.Interceptor;
import okhttp3.Request;
import okhttp3.Response;

public class AuthInterceptor implements Interceptor {
    private final SessionManager sessionManager;
    static boolean isPublicCatalog(String method,String path,String userId){
        return "GET".equals(method)&&userId==null&&("/api/tours".equals(path)||"/api/services".equals(path)||"/api/tours/search".equals(path)||"/api/services/search".equals(path));
    }

    public AuthInterceptor(Context context) {
        this.sessionManager = new SessionManager(context);
    }

    @NonNull
    @Override
    public Response intercept(@NonNull Chain chain) throws IOException {
        Request original = chain.request();
        Request.Builder builder = original.newBuilder()
                .header("Accept", "application/json");

        if(isPublicCatalog(original.method(),original.url().encodedPath(),original.url().queryParameter("userId")))return chain.proceed(builder.build());
        String token = sessionManager.getToken();
        if (token != null && !token.trim().isEmpty()) {
            builder.header("Authorization", "Bearer " + token.trim());
        }
        return chain.proceed(builder.build());
    }
}
