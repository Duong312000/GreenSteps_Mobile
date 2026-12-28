package com.greensteps.mobile.data.network;

import com.greensteps.mobile.config.AppConfig;
import java.io.IOException;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;

/** No staging API call can redirect to, or directly access, another origin. */
final class EndpointGuard {
    private EndpointGuard(){}
    static OkHttpClient.Builder configure(OkHttpClient.Builder builder){
        if(!AppConfig.STAGING)return builder;
        final HttpUrl expected=HttpUrl.get(AppConfig.API_BASE_URL);
        return builder.followRedirects(false).followSslRedirects(false).addInterceptor(chain->{
            HttpUrl url=chain.request().url();
            if(!StagingRequestPolicy.sameOrigin(url.scheme(),url.host(),url.port(),expected.scheme(),expected.host(),expected.port()))
                throw new IOException("Staging API origin refused");
            if(!StagingRequestPolicy.isRequestAllowed(AppConfig.STAGING_CONFIGURED,AppConfig.STAGING_ALLOW_WRITES,chain.request().method(),url.encodedPath()))
                throw new IOException("Staging API is unconfigured or read-only; sandbox writes must be enabled explicitly");
            return chain.proceed(chain.request());
        });
    }
}
