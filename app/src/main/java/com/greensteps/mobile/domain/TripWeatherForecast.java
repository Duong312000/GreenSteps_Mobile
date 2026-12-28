package com.greensteps.mobile.domain;

import com.google.gson.*;
import java.util.*;

/** Strict forecast validation; missing model values remain unknown, never become zero. */
public final class TripWeatherForecast {
    private TripWeatherForecast(){}
    public static final int MAX_RESPONSE=64*1024;
    public static final class Point {
        public final String lat,lng;
        private Point(String a,String b){lat=a;lng=b;}
        public static Point from(Double a,Double b){
            if(a==null||b==null||!Double.isFinite(a)||!Double.isFinite(b)||Math.abs(a)>90||Math.abs(b)>180||(a==0&&b==0))return null;
            // Weather grid resolution does not require precise stop coordinates.
            return new Point(String.format(Locale.ROOT,"%.3f",a),String.format(Locale.ROOT,"%.3f",b));
        }
        @Override public boolean equals(Object other){return other instanceof Point&&lat.equals(((Point)other).lat)&&lng.equals(((Point)other).lng);}
        @Override public int hashCode(){return 31*lat.hashCode()+lng.hashCode();}
    }
    public static final class Current {
        public final String time;public final Double temperature,precipitation,wind;public final Integer code,interval;
        Current(String t,Double temp,Double precip,Double w,Integer c,Integer i){time=t;temperature=temp;precipitation=precip;wind=w;code=c;interval=i;}
    }
    public static final class Day {
        public final String date;public final Double high,low,rain,rainProbability,wind;public final Integer code;
        Day(String date,Double high,Double low,Double rain,Double probability,Double wind,Integer code){this.date=date;this.high=high;this.low=low;this.rain=rain;rainProbability=probability;this.wind=wind;this.code=code;}
    }
    public static final class Forecast {
        public final String timezone;public final Current current;public final List<Day> days;
        Forecast(String timezone,Current current,List<Day> days){this.timezone=timezone;this.current=current;this.days=Collections.unmodifiableList(days);}
    }
    private static IllegalArgumentException invalid(){return new IllegalArgumentException("INVALID_WEATHER_RESPONSE");}
    private static JsonObject object(JsonObject o,String key){JsonElement e=o.get(key);if(e==null||!e.isJsonObject())throw invalid();return e.getAsJsonObject();}
    private static String string(JsonElement e){
        if(e==null||!e.isJsonPrimitive()||!e.getAsJsonPrimitive().isString())throw invalid();return e.getAsString();
    }
    private static Double number(JsonElement e,double min,double max){
        if(e==null||e.isJsonNull())return null;
        if(!e.isJsonPrimitive()||!e.getAsJsonPrimitive().isNumber())throw invalid();
        double value=e.getAsDouble();if(!Double.isFinite(value)||value<min||value>max)throw invalid();return value;
    }
    private static Integer integer(JsonElement e,int min,int max){
        Double n=number(e,min,max);if(n==null)return null;if(n!=Math.floor(n))throw invalid();return n.intValue();
    }
    private static void unit(JsonObject units,String field,String expected){if(!expected.equals(string(units.get(field))))throw invalid();}
    private static void date(String s){
        if(!s.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}"))throw invalid();
        int y=Integer.parseInt(s.substring(0,4)),m=Integer.parseInt(s.substring(5,7)),d=Integer.parseInt(s.substring(8,10));
        if(y<1900||m<1||m>12||d<1)throw invalid();boolean leap=y%4==0&&(y%100!=0||y%400==0);
        int[] days={31,leap?29:28,31,30,31,30,31,31,30,31,30,31};
        if(d>days[m-1])throw invalid();
    }
    private static String timestamp(JsonElement e){
        String s=string(e);if(!s.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2}:[0-9]{2}"))throw invalid();
        date(s.substring(0,10));if(Integer.parseInt(s.substring(11,13))>23||Integer.parseInt(s.substring(14,16))>59)throw invalid();return s;
    }
    private static JsonArray array(JsonObject o,String key,int size){JsonElement e=o.get(key);if(e==null||!e.isJsonArray()||e.getAsJsonArray().size()!=size)throw invalid();return e.getAsJsonArray();}
    private static boolean timezone(String value){
        if(value.length()<1||value.length()>80||!value.matches("[A-Za-z0-9_+./-]+"))return false;
        for(String id:TimeZone.getAvailableIDs())if(id.equals(value))return true;return false;
    }
    public static Forecast parse(String body,Point requested){
        if(body==null||body.isEmpty()||body.length()>MAX_RESPONSE||requested==null)throw invalid();
        try{
            JsonElement tree=JsonParser.parseString(body);if(!tree.isJsonObject())throw invalid();JsonObject root=tree.getAsJsonObject();
            if(root.has("error")&&!root.get("error").isJsonNull()&&root.get("error").getAsBoolean())throw invalid();
            Double modelLat=number(root.get("latitude"),-90,90),modelLng=number(root.get("longitude"),-180,180);
            if(modelLat==null||modelLng==null||Math.abs(modelLat-Double.parseDouble(requested.lat))>2||Math.min(Math.abs(modelLng-Double.parseDouble(requested.lng)),360-Math.abs(modelLng-Double.parseDouble(requested.lng)))>2)throw invalid();
            String tz=string(root.get("timezone"));if(!timezone(tz))throw invalid();
            JsonObject cu=object(root,"current_units"),du=object(root,"daily_units");
            unit(cu,"time","iso8601");unit(cu,"interval","seconds");unit(cu,"temperature_2m","°C");unit(cu,"precipitation","mm");unit(cu,"wind_speed_10m","km/h");unit(cu,"weather_code","wmo code");
            unit(du,"time","iso8601");unit(du,"temperature_2m_max","°C");unit(du,"temperature_2m_min","°C");unit(du,"precipitation_sum","mm");unit(du,"precipitation_probability_max","%");unit(du,"wind_speed_10m_max","km/h");unit(du,"weather_code","wmo code");
            JsonObject c=object(root,"current"),d=object(root,"daily");
            Current current=new Current(timestamp(c.get("time")),number(c.get("temperature_2m"),-100,70),number(c.get("precipitation"),0,10000),number(c.get("wind_speed_10m"),0,500),integer(c.get("weather_code"),0,999),integer(c.get("interval"),1,86400));
            JsonElement datesElement=d.get("time");if(datesElement==null||!datesElement.isJsonArray())throw invalid();
            JsonArray dates=datesElement.getAsJsonArray();int n=dates.size();if(n<1||n>3)throw invalid();
            JsonArray high=array(d,"temperature_2m_max",n),low=array(d,"temperature_2m_min",n),rain=array(d,"precipitation_sum",n),prob=array(d,"precipitation_probability_max",n),wind=array(d,"wind_speed_10m_max",n),code=array(d,"weather_code",n);
            List<Day> days=new ArrayList<>();String previous=null;
            for(int i=0;i<n;i++){
                String day=string(dates.get(i));date(day);if(previous!=null&&previous.compareTo(day)>=0||i==0&&!day.equals(current.time.substring(0,10)))throw invalid();previous=day;
                Double h=number(high.get(i),-100,70),l=number(low.get(i),-100,70);if(h!=null&&l!=null&&h<l)throw invalid();
                days.add(new Day(day,h,l,number(rain.get(i),0,10000),number(prob.get(i),0,100),number(wind.get(i),0,500),integer(code.get(i),0,999)));
            }
            return new Forecast(tz,current,days);
        }catch(RuntimeException e){throw invalid();}
    }
    public static String describe(Integer code){
        if(code==null)return "Chưa có dữ liệu";
        switch(code){
            case 0:return "Trời quang";case 1:return "Ít mây";case 2:return "Mây rải rác";case 3:return "Nhiều mây";
            case 45:case 48:return "Sương mù";case 51:case 53:case 55:return "Mưa phùn";case 56:case 57:return "Mưa phùn đóng băng";
            case 61:case 63:case 65:return "Mưa";case 66:case 67:return "Mưa đóng băng";case 71:case 73:case 75:case 77:return "Tuyết";
            case 80:case 81:case 82:return "Mưa rào";case 85:case 86:return "Tuyết rào";case 95:return "Dông";case 96:case 99:return "Dông kèm mưa đá";
            default:return "Mã WMO "+code+" (chưa rõ)";
        }
    }
}
