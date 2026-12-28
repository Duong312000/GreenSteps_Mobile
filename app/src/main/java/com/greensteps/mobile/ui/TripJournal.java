package com.greensteps.mobile.ui;

import java.text.ParsePosition;
import java.text.SimpleDateFormat;
import java.util.*;

/** Pure rules for a private, device-local journal. Photos are referenced by opaque local IDs. */
final class TripJournal {
    static final int MAX_ENTRIES=200, MAX_IMAGES=6, MAX_TITLE=100, MAX_BODY=4000;
    static final TimeZone VN=TimeZone.getTimeZone("Asia/Ho_Chi_Minh");
    static final String KIND="private_journal_v1";
    static class Media {
        String id;
        long size;
        Media(){}
        Media(String id,long size){this.id=id;this.size=size;}
    }
    static class Entry {
        String id, date, title="", body="", stopId="", stopName="", mood="";
        long createdAt, editedAt, deletedAt;
        List<Media> media=new ArrayList<>();
        Entry(){}
    }
    static class State {
        List<Entry> entries=new ArrayList<>();
        Entry draft;
        List<String> pendingUris=new ArrayList<>(), pendingOwnedUris=new ArrayList<>();
        String pendingEntryId="", notice="";
    }

    static boolean id(String value){try{return value!=null&&UUID.fromString(value).toString().equals(value);}catch(RuntimeException e){return false;}}
    static String text(String s){return s==null?"":s;}
    static boolean date(String value){
        if(value==null||!value.matches("\\d{4}-\\d{2}-\\d{2}")||value.startsWith("0000"))return false;
        SimpleDateFormat f=new SimpleDateFormat("yyyy-MM-dd",Locale.ROOT);f.setTimeZone(VN);f.setLenient(false);
        ParsePosition p=new ParsePosition(0);return f.parse(value,p)!=null&&p.getIndex()==value.length();
    }
    static String today(long now){SimpleDateFormat f=new SimpleDateFormat("yyyy-MM-dd",Locale.ROOT);f.setTimeZone(VN);return f.format(new Date(now));}
    static Entry fresh(String day,String stop,String stopName,long now){
        Entry e=new Entry();e.id=UUID.randomUUID().toString();e.date=date(day)?day:today(now);e.stopId=text(stop);e.stopName=text(stopName);e.createdAt=now;return e;
    }
    static Entry copy(Entry e){
        if(e==null)return null;
        Entry n=new Entry();n.id=e.id;n.date=e.date;n.title=text(e.title);n.body=text(e.body);n.stopId=text(e.stopId);n.stopName=text(e.stopName);n.mood=text(e.mood);
        n.createdAt=e.createdAt;n.editedAt=e.editedAt;n.deletedAt=e.deletedAt;
        if(e.media!=null)for(Media m:e.media)if(m!=null&&id(m.id))n.media.add(new Media(m.id,m.size));return n;
    }
    static State normalize(State s){
        if(s==null)s=new State();
        if(s.entries==null)s.entries=new ArrayList<>();
        LinkedHashMap<String,Entry> unique=new LinkedHashMap<>();
        for(Entry e:s.entries)if(e!=null&&id(e.id)&&!unique.containsKey(e.id)){Entry n=copy(e);unique.put(n.id,n);}
        s.entries=new ArrayList<>(unique.values());
        if(s.draft!=null){if(!id(s.draft.id))s.draft=null;else s.draft=copy(s.draft);}
        if(s.pendingUris==null)s.pendingUris=new ArrayList<>(); if(s.pendingOwnedUris==null)s.pendingOwnedUris=new ArrayList<>();
        if(s.draft==null||!Objects.equals(s.draft.id,s.pendingEntryId)){
            s.pendingUris.clear();s.pendingOwnedUris.clear();s.pendingEntryId="";
        }
        s.notice=text(s.notice);
        return s;
    }
    static String error(Entry e){
        if(e==null||!id(e.id))return "Bản nháp không hợp lệ.";
        if(!date(e.date))return "Ngày trải nghiệm không hợp lệ.";
        if(text(e.title).length()>MAX_TITLE)return "Tiêu đề quá dài.";
        if(text(e.body).length()>MAX_BODY)return "Nội dung quá dài.";
        if(e.media==null||e.media.size()>MAX_IMAGES)return "Số ảnh vượt giới hạn.";
        Set<String> ids=new HashSet<>();for(Media m:e.media)if(m==null||!id(m.id)||m.size<0||!ids.add(m.id))return "Ảnh đính kèm không hợp lệ.";
        if(text(e.title).trim().isEmpty()&&text(e.body).trim().isEmpty()&&e.media.isEmpty())return "Hãy ghi nội dung hoặc thêm một ảnh.";
        return "";
    }
    static Entry find(State s,String id){for(Entry e:s.entries)if(Objects.equals(e.id,id))return e;return null;}
    static boolean commit(State s,Entry draft,long now){
        if(!error(draft).isEmpty())return false;
        Entry old=find(s,draft.id);
        if(old!=null&&old.deletedAt>0)return false;
        if(old==null&&s.entries.size()>=MAX_ENTRIES)return false;
        Entry saved=copy(draft);saved.title=saved.title.trim();saved.body=saved.body.trim();saved.editedAt=now;
        if(old==null)s.entries.add(saved);else s.entries.set(s.entries.indexOf(old),saved);
        s.draft=null;s.pendingUris.clear();s.pendingOwnedUris.clear();s.pendingEntryId="";s.notice="";return true;
    }
    static boolean delete(State s,String id,long now){Entry e=find(s,id);if(e==null||e.deletedAt!=0)return false;e.deletedAt=Math.max(1,now);return true;}
    static boolean restore(State s,String id){Entry e=find(s,id);if(e==null||e.deletedAt==0)return false;e.deletedAt=0;return true;}
    static boolean purge(State s,String id){Entry e=find(s,id);return e!=null&&e.deletedAt!=0&&s.entries.remove(e);}
    static List<Entry> list(State s,boolean trash,String stopId){
        List<Entry> list=new ArrayList<>();for(Entry e:s.entries)if((e.deletedAt>0)==trash&&(text(stopId).isEmpty()||Objects.equals(stopId,e.stopId)))list.add(e);
        list.sort(Comparator.comparing((Entry e)->text(e.date)).thenComparingLong(e->e.createdAt).reversed());return list;
    }
    static Set<String> references(State s){Set<String> ids=new HashSet<>();for(Entry e:s.entries)add(ids,e);add(ids,s.draft);return ids;}
    private static void add(Set<String> ids,Entry e){if(e!=null&&e.media!=null)for(Media m:e.media)if(m!=null&&id(m.id))ids.add(m.id);}
    static boolean outside(String day,String start,String end){return date(day)&&((date(start)&&day.compareTo(start)<0)||(date(end)&&day.compareTo(end)>0));}
}