package com.greensteps.mobile.domain;

import java.util.*;

/** User-entered personal records only: never represent an official booking or an entitlement. */
public final class TripExternalBooking {
    public static final int MAX_RECORDS=25, VERSION=1;
    public static final String[] CATEGORIES={"flight","train","bus","lodging","activity","other"};
    private TripExternalBooking(){}
    public static final class State {
        public int version;
        public List<Record> records;
        public State(){}
    }
    public static final class Record {
        public String id,category,title,provider,date,time,address,reference,notes;
        public long createdAt,updatedAt;
        public Record(){}
    }
    public static State empty(){State s=new State();s.version=VERSION;s.records=new ArrayList<>();return s;}
    private static String clean(String s,int limit,boolean multiline){
        if(s==null)return "";
        String value=s.trim();
        if(value.length()>limit)throw new IllegalArgumentException("FIELD_LIMIT");
        for(int i=0;i<value.length();){
            int cp=value.codePointAt(i);i+=Character.charCount(cp);
            if(Character.getType(cp)==Character.FORMAT||Character.isISOControl(cp)&&(!multiline||cp!='\n'&&cp!='\t'))throw new IllegalArgumentException("INVALID_TEXT");
        }
        return value;
    }
    // Explicit Gregorian validation keeps the feature compatible with Android API 24/25
    // without requiring java.time or core library desugaring.
    private static boolean validDate(String value){
        if(!value.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}"))return false;
        int year=Integer.parseInt(value.substring(0,4)),month=Integer.parseInt(value.substring(5,7)),day=Integer.parseInt(value.substring(8,10));
        if(year<1900||month<1||month>12||day<1)return false;
        boolean leap=year%4==0&&(year%100!=0||year%400==0);
        int[] lengths={31,leap?29:28,31,30,31,30,31,31,30,31,30,31};
        return day<=lengths[month-1];
    }
    private static boolean validTime(String value){
        if(!value.matches("[0-9]{2}:[0-9]{2}"))return false;
        return Integer.parseInt(value.substring(0,2))<=23&&Integer.parseInt(value.substring(3,5))<=59;
    }
    public static Record validate(Record raw){
        if(raw==null)throw new IllegalArgumentException("INVALID_RECORD");
        Record r=new Record();r.id=raw.id;r.createdAt=raw.createdAt;r.updatedAt=raw.updatedAt;
        r.category=clean(raw.category,16,false);if(!Arrays.asList(CATEGORIES).contains(r.category))throw new IllegalArgumentException("INVALID_CATEGORY");
        r.title=clean(raw.title,120,false);if(r.title.isEmpty())throw new IllegalArgumentException("TITLE_REQUIRED");
        r.provider=clean(raw.provider,120,false);
        r.address=clean(raw.address,240,false);r.reference=clean(raw.reference,80,false);r.notes=clean(raw.notes,500,true);
        r.date=clean(raw.date,10,false);r.time=clean(raw.time,5,false);
        if(!r.date.isEmpty()&&!validDate(r.date))throw new IllegalArgumentException("INVALID_DATE");
        if(!r.time.isEmpty()&&!validTime(r.time))throw new IllegalArgumentException("INVALID_TIME");
        return r;
    }
    public static State normalize(State state){
        if(state==null||state.version!=VERSION||state.records==null||state.records.size()>MAX_RECORDS)throw new IllegalArgumentException("INVALID_STORAGE");
        State out=empty();Set<String> ids=new HashSet<>();
        for(Record existing:state.records){
            Record r=validate(existing);
            try{if(r.id==null||!UUID.fromString(r.id).toString().equals(r.id)||!ids.add(r.id)||r.createdAt<=0||r.updatedAt<r.createdAt)throw new IllegalArgumentException("INVALID_STORAGE");}
            catch(IllegalArgumentException e){throw new IllegalArgumentException("INVALID_STORAGE");}
            out.records.add(r);
        }
        return out;
    }
    public static Record newRecord(Record input,long now){
        if(now<=0)throw new IllegalArgumentException("INVALID_CLOCK");Record r=validate(input);r.id=UUID.randomUUID().toString();r.createdAt=now;r.updatedAt=now;return r;
    }
    public static Record edit(Record input,Record previous,long expected,long now){
        if(previous==null||previous.updatedAt!=expected||now<=0||previous.updatedAt==Long.MAX_VALUE)throw new IllegalArgumentException("STALE_RECORD");
        Record r=validate(input);r.id=previous.id;r.createdAt=previous.createdAt;r.updatedAt=Math.max(now,previous.updatedAt+1);return r;
    }
    /** Never expose even a suffix or the reference length in default UI. */
    public static String maskedReference(Record r){return r.reference==null||r.reference.isEmpty()?"Không nhập mã":"••••••";}
}
