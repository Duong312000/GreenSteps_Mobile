package com.greensteps.mobile.data.network;

import com.greensteps.mobile.domain.TripWeatherForecast;
import com.greensteps.mobile.domain.TripWeatherForecast.Point;
import com.greensteps.mobile.domain.TripWeatherForecast.Forecast;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;
import okhttp3.*;

/** Fixed HTTPS public non-commercial demo endpoint. No app account token, cookies, cache or logs. */
public final class OpenMeteoWeatherClient implements WeatherTransport {
    private static final OkHttpClient CLIENT=new OkHttpClient.Builder()
        .connectTimeout(6,TimeUnit.SECONDS).readTimeout(8,TimeUnit.SECONDS).writeTimeout(6,TimeUnit.SECONDS).callTimeout(12,TimeUnit.SECONDS)
        .followRedirects(false).followSslRedirects(false).retryOnConnectionFailure(false)
        .cookieJar(CookieJar.NO_COOKIES).authenticator(Authenticator.NONE).proxyAuthenticator(Authenticator.NONE).build();
    public static HttpUrl url(Point p){
        if(p==null)throw new IllegalArgumentException("Invalid forecast location");
        return new HttpUrl.Builder().scheme("https").host("api.open-meteo.com").addPathSegments("v1/forecast")
            .addQueryParameter("latitude",p.lat).addQueryParameter("longitude",p.lng).addQueryParameter("timezone","auto")
            .addQueryParameter("forecast_days","3").addQueryParameter("timeformat","iso8601")
            .addQueryParameter("temperature_unit","celsius").addQueryParameter("wind_speed_unit","kmh").addQueryParameter("precipitation_unit","mm")
            .addQueryParameter("current","temperature_2m,precipitation,weather_code,wind_speed_10m")
            .addQueryParameter("daily","weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max,precipitation_sum,wind_speed_10m_max").build();
    }
    public Cancelable request(Point point,Listener listener){
        Request request=new Request.Builder().url(url(point)).header("Accept","application/json").header("Cache-Control","no-store").get().build();
        Call call=CLIENT.newCall(request);
        call.enqueue(new Callback(){
            @Override public void onFailure(Call c,IOException error){if(!c.isCanceled())listener.error(ErrorKind.NETWORK);}
            @Override public void onResponse(Call c,Response response){
                try(Response close=response){
                    if(c.isCanceled())return;
                    if(response.code()==429){listener.error(ErrorKind.RATE_LIMIT);return;}
                    if(!response.isSuccessful()||response.body()==null){listener.error(ErrorKind.NETWORK);return;}
                    ResponseBody body=response.body();
                    if(body.contentLength()>TripWeatherForecast.MAX_RESPONSE){listener.error(ErrorKind.INVALID_DATA);return;}
                    if(body.contentType()==null||!"application".equals(body.contentType().type())||!"json".equals(body.contentType().subtype())){listener.error(ErrorKind.INVALID_DATA);return;}
                    try(InputStream in=body.byteStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                        byte[] buffer=new byte[4096];int total=0,n;
                        while((n=in.read(buffer))!=-1){if(c.isCanceled())return;if(n>TripWeatherForecast.MAX_RESPONSE-total)throw new IllegalArgumentException("response too large");out.write(buffer,0,n);total+=n;}
                        Forecast model=TripWeatherForecast.parse(new String(out.toByteArray(),StandardCharsets.UTF_8),point);
                        if(!c.isCanceled())listener.success(model);
                    }
                }catch(IOException e){if(!c.isCanceled())listener.error(ErrorKind.NETWORK);}
                catch(RuntimeException e){if(!c.isCanceled())listener.error(ErrorKind.INVALID_DATA);}
            }
        });
        return call::cancel;
    }
}
