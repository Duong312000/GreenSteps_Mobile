package com.greensteps.mobile.data.network;
import com.greensteps.mobile.domain.TripWeatherForecast;
public interface WeatherTransport {
    enum ErrorKind {NETWORK,RATE_LIMIT,INVALID_DATA}
    interface Cancelable{void cancel();}
    interface Listener{void success(TripWeatherForecast.Forecast result);void error(ErrorKind error);}
    Cancelable request(TripWeatherForecast.Point location,Listener listener);
}
