package com.greensteps.mobile.domain;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.text.ParsePosition;
import java.text.SimpleDateFormat;
import java.util.*;

/** Portable RFC 5545 snapshot; no Android permissions, booking fields, or invented durations. */
public final class TripCalendar {
    private TripCalendar(){}
    public record Stop(int day,String time,String name,String address,String id){}
    public record Event(String uid,long start,String title,String location){}
    public record Preview(List<Event> events,int skipped){}
    private static final TimeZone VI=TimeZone.getTimeZone("Asia/Ho_Chi_Minh");
    private static final TimeZone UTC=TimeZone.getTimeZone("UTC");
    private static Long date(String raw){
        if(raw==null)return null;
        String value=raw.trim();
        // Backend date-only values may serialize as midnight UTC. Do not interpret arbitrary time ranges.
        if(value.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}T00:00:00(?:\\.0{1,3})?Z"))value=value.substring(0,10);
        String pattern=value.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}")?"yyyy-MM-dd":value.matches("[0-9]{2}/[0-9]{2}/[0-9]{4}")?"dd/MM/yyyy":null;
        if(pattern==null)return null;
        SimpleDateFormat f=new SimpleDateFormat(pattern,Locale.ROOT);f.setLenient(false);f.setTimeZone(VI);
        ParsePosition p=new ParsePosition(0);Date d=f.parse(value,p);
        return d!=null&&p.getIndex()==value.length()?d.getTime():null;
    }
    private static int minutes(String raw){
        if(raw==null||!raw.trim().matches("[0-9]{1,2}:[0-9]{2}"))return -1;
        String[] a=raw.trim().split(":");int h=Integer.parseInt(a[0]),m=Integer.parseInt(a[1]);
        return h<24&&m<60?h*60+m:-1;
    }
    private static String clean(String text,int max){
        if(text==null)return "";
        String s=text.replaceAll("[\\p{Cc}\\p{Cf}]"," ").replaceAll("\\s+"," ").trim();
        if(s.length()>max){int end=max;if(Character.isHighSurrogate(s.charAt(end-1)))end--;s=s.substring(0,end);}
        return s;
    }
    private static String hash(String... values){
        try{
            MessageDigest d=MessageDigest.getInstance("SHA-256");
            for(String s:values){byte[] b=(s==null?"":s).getBytes(StandardCharsets.UTF_8);
                d.update(java.nio.ByteBuffer.allocate(4).putInt(b.length).array());d.update(b);}
            final char[] hex="0123456789abcdef".toCharArray();StringBuilder out=new StringBuilder(64);for(byte b:d.digest()){out.append(hex[(b&255)>>>4]).append(hex[b&15]);}
            return out.toString();
        }catch(java.security.NoSuchAlgorithmException e){throw new IllegalStateException(e);}
    }
    public static Preview preview(String namespace,String tripTitle,String startDate,String endDate,int days,List<Stop> stops){
        Objects.requireNonNull(namespace);Objects.requireNonNull(stops);
        if(stops.size()>1000)throw new IllegalArgumentException("Too many stops");
        Long start=date(startDate),end=date(endDate);
        boolean dateOk=start!=null&&(endDate==null||com.greensteps.mobile.util.CompatText.isBlank(endDate)||end!=null&&end>=start);
        List<Event> events=new ArrayList<>();Map<String,Integer> occurrence=new HashMap<>();
        String trip=clean(tripTitle,180);
        for(Stop s:stops){
            if(!dateOk||s==null||s.day()<1||s.day()>days||s.day()>366)continue;
            int time=minutes(s.time());String name=clean(s.name(),180);
            if(time<0||name.isEmpty())continue;
            Calendar c=Calendar.getInstance(VI,Locale.ROOT);c.setTimeInMillis(start);c.add(Calendar.DATE,s.day()-1);
            if(end!=null&&c.getTimeInMillis()>end)continue;
            c.set(Calendar.HOUR_OF_DAY,time/60);c.set(Calendar.MINUTE,time%60);
            String loc=clean(s.address(),500);
            String identity=s.id()!=null&&!com.greensteps.mobile.util.CompatText.isBlank(s.id())?"id:"+s.id():"fallback:"+hash(String.valueOf(s.day()),s.time(),name,loc);
            int n=occurrence.merge(identity,1,Integer::sum);
            String uid=hash(namespace,identity,String.valueOf(n))+"@greensteps.local";
            events.add(new Event(uid,c.getTimeInMillis(),trip.isEmpty()?name:trip+" — "+name,loc));
        }
        events.sort(Comparator.comparingLong(Event::start));
        return new Preview(Collections.unmodifiableList(events),stops.size()-events.size());
    }
    private static String stamp(long value){SimpleDateFormat f=new SimpleDateFormat("yyyyMMdd'T'HHmmss'Z'",Locale.ROOT);f.setTimeZone(UTC);return f.format(new Date(value));}
    private static String escape(String s){return s.replace("\\","\\\\").replace(";","\\;").replace(",","\\,").replace("\r\n","\\n").replace("\r","\\n").replace("\n","\\n");}
    // 75 octets per content line including the space on folded continuation; never cut UTF-8 code points.
    static void line(StringBuilder out,String value){
        int n=0;
        for(int i=0;i<value.length();){
            int cp=value.codePointAt(i),len=cp<=0x7f?1:cp<=0x7ff?2:cp<=0xffff?3:4;
            if(n+len>75){out.append("\r\n ");n=1;}
            out.appendCodePoint(cp);n+=len;i+=Character.charCount(cp);
        }
        out.append("\r\n");
    }
    public static byte[] encode(Preview preview,long createdAt){
        if(preview==null||preview.events().isEmpty())throw new IllegalArgumentException("No dated events");
        StringBuilder out=new StringBuilder();
        line(out,"BEGIN:VCALENDAR");line(out,"VERSION:2.0");line(out,"PRODID:-//GreenSteps//Trip calendar snapshot//EN");line(out,"CALSCALE:GREGORIAN");
        for(Event e:preview.events()){
            line(out,"BEGIN:VEVENT");line(out,"UID:"+e.uid());line(out,"DTSTAMP:"+stamp(createdAt));line(out,"DTSTART:"+stamp(e.start()));
            line(out,"SUMMARY:"+escape(e.title()));
            if(!e.location().isEmpty())line(out,"LOCATION:"+escape(e.location()));
            line(out,"END:VEVENT");
        }
        line(out,"END:VCALENDAR");return out.toString().getBytes(StandardCharsets.UTF_8);
    }
}