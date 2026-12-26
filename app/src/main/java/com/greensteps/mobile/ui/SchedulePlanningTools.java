package com.greensteps.mobile.ui;
import java.util.*;
import java.text.SimpleDateFormat;
final class SchedulePlanningTools {
 static class Notebook{String note="";List<Check> checklist=new ArrayList<>();}
 static class Check{String text;boolean done;Check(String t){text=t;}}
 static Calendar date(String value){if(value==null||!value.matches("\\d{4}-\\d{2}-\\d{2}"))return null;try{SimpleDateFormat f=new SimpleDateFormat("yyyy-MM-dd",Locale.US);f.setTimeZone(TimeZone.getTimeZone("UTC"));f.setLenient(false);Calendar c=Calendar.getInstance(TimeZone.getTimeZone("UTC"));c.setTime(f.parse(value));return c;}catch(Exception e){return null;}}
 static int days(String start,String end){Calendar a=date(start),b=date(end);if(a==null||b==null)return -1;long duration=(b.getTimeInMillis()-a.getTimeInMillis())/86400000L+1;return duration>=1&&duration<=30?(int)duration:-1;}
 static int minutes(String value){if(value==null||!value.matches("\\d{2}:\\d{2}"))return -1;int h=Integer.parseInt(value.substring(0,2)),m=Integer.parseInt(value.substring(3));return h<24&&m<60?h*60+m:-1;}
 static String clock(int minutes){return String.format(Locale.US,"%02d:%02d",minutes/60,minutes%60);}
 static int gap(String type,Double aLat,Double aLon,Double bLat,Double bLon){int dwell="dining".equals(type)?60:"cafe".equals(type)?45:"lodging".equals(type)?30:90;int transit=15;if(aLat!=null&&aLon!=null&&bLat!=null&&bLon!=null){double la=Math.toRadians(bLat-aLat),lo=Math.toRadians(bLon-aLon),x=Math.pow(Math.sin(la/2),2)+Math.cos(Math.toRadians(aLat))*Math.cos(Math.toRadians(bLat))*Math.pow(Math.sin(lo/2),2);double km=6371*2*Math.asin(Math.sqrt(Math.min(1,Math.max(0,x))));if(Double.isFinite(km))transit=Math.max(10,(int)Math.round(km*2+5));}return dwell+transit;}
 static int nextTime(int previous,int current,int gap){if(previous<0||current<0||gap<0)return -1;int result=Math.max(current,previous+gap);return result<1440?result:-1;}
}
