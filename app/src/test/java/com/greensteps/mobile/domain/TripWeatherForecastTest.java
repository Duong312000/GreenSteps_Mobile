package com.greensteps.mobile.domain;
import org.junit.Test;
import static org.junit.Assert.*;
import com.greensteps.mobile.data.network.OpenMeteoWeatherClient;
public class TripWeatherForecastTest {
    private static final String FIXTURE="{\"latitude\":11.94,\"longitude\":108.45,\"timezone\":\"Asia/Ho_Chi_Minh\",\"utc_offset_seconds\":25200,\"current_units\":{\"time\":\"iso8601\",\"interval\":\"seconds\",\"temperature_2m\":\"°C\",\"precipitation\":\"mm\",\"weather_code\":\"wmo code\",\"wind_speed_10m\":\"km/h\"},\"daily_units\":{\"time\":\"iso8601\",\"weather_code\":\"wmo code\",\"temperature_2m_max\":\"°C\",\"temperature_2m_min\":\"°C\",\"precipitation_probability_max\":\"%\",\"precipitation_sum\":\"mm\",\"wind_speed_10m_max\":\"km/h\"},\"current\":{\"time\":\"2030-01-02T10:15\",\"interval\":900,\"temperature_2m\":23.5,\"precipitation\":null,\"weather_code\":2,\"wind_speed_10m\":8.2},\"daily\":{\"time\":[\"2030-01-02\",\"2030-01-03\",\"2030-01-04\"],\"weather_code\":[2,61,999],\"temperature_2m_max\":[25,24,null],\"temperature_2m_min\":[15,14,null],\"precipitation_probability_max\":[20,80,null],\"precipitation_sum\":[0,3.1,null],\"wind_speed_10m_max\":[10,15,null]}}";
    private static final TripWeatherForecast.Point POINT=TripWeatherForecast.Point.from(11.9404,108.4504);
    @Test public void validForecastRetainsUnknownAndWmoAndLocalTime(){
        var f=TripWeatherForecast.parse(FIXTURE,POINT);
        assertEquals("Asia/Ho_Chi_Minh",f.timezone);assertEquals("2030-01-02T10:15",f.current.time);
        assertEquals(23.5,f.current.temperature,0.001);assertNull(f.current.precipitation);assertEquals(3,f.days.size());
        assertEquals(80.0,f.days.get(1).rainProbability,0.001);assertNull(f.days.get(2).high);
        assertEquals("Mưa",TripWeatherForecast.describe(61));assertTrue(TripWeatherForecast.describe(999).contains("999"));
    }
    @Test public void invalidCoordinatesAndFixedHttpsUrlAndRounding(){
        assertEquals("11.940",POINT.lat);assertEquals("108.450",POINT.lng);
        assertNull(TripWeatherForecast.Point.from(0.0,0.0));assertNull(TripWeatherForecast.Point.from(Double.NaN,1.0));
        assertNull(TripWeatherForecast.Point.from(91.0,1.0));assertNull(TripWeatherForecast.Point.from(1.0,181.0));
        var url=OpenMeteoWeatherClient.url(POINT);
        assertEquals("https",url.scheme());assertEquals("api.open-meteo.com",url.host());assertEquals("/v1/forecast",url.encodedPath());
        assertEquals("11.940",url.queryParameter("latitude"));assertEquals("108.450",url.queryParameter("longitude"));assertEquals("3",url.queryParameter("forecast_days"));assertEquals("auto",url.queryParameter("timezone"));
        assertNull(url.queryParameter("apikey"));assertNull(url.queryParameter("token"));
    }
    @Test public void malformedForecastRejectsBeforeDisplaying(){
        for(String bad:new String[]{FIXTURE.replace("Asia/Ho_Chi_Minh","not/zone"),FIXTURE.replace("2030-01-02T10:15","2030-02-30T10:15"),
            FIXTURE.replace("23.5","123.5"),FIXTURE.replace("[2,61,999]","[2,61]"),FIXTURE.replace("11.94","71.94"),FIXTURE.replace("km/h","mph"),
            "{\"error\":true}","x".repeat(TripWeatherForecast.MAX_RESPONSE+1)})
            assertThrows(IllegalArgumentException.class,()->TripWeatherForecast.parse(bad,POINT));
    }
}
