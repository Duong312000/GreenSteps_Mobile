package com.greensteps.mobile.domain;

import com.google.gson.*;
import java.util.*;

/** Wire contract for explicitly shared checklist. No private storage or device alerts. */
public final class TripGroupChecklist {
    private TripGroupChecklist(){}
    public static final String KIND="checklist", PENDING_KIND="group-checklist-pending-v1";
    public static final int MAX_ACTIVE=TripChecklist.MAX_ACTIVE;
    public static final long MAX_SAFE=9007199254740991L;
    public static final class Member {
        public final String id,name,role;
        Member(String id,String name,String role){this.id=id;this.name=name;this.role=role;}
        public boolean assignable(){return canWrite(role);}
    }
    public static final class Payload {
        public final String title,category,dueDate,note,assigneeId;
        public final int quantity,completedQuantity;
        public final boolean important,formerAssignee;
        Payload(String title,String category,int quantity,int completedQuantity,boolean important,String dueDate,String note,String assigneeId,boolean formerAssignee){
            this.title=title;this.category=category;this.quantity=quantity;this.completedQuantity=completedQuantity;
            this.important=important;this.dueDate=dueDate;this.note=note;this.assigneeId=assigneeId;this.formerAssignee=formerAssignee;
        }
        public boolean done(){return quantity==completedQuantity;}
        public JsonObject json(){
            JsonObject o=new JsonObject();o.addProperty("title",title);o.addProperty("category",category);o.addProperty("quantity",quantity);
            o.addProperty("completedQuantity",completedQuantity);o.addProperty("important",important);o.addProperty("dueDate",dueDate);
            o.addProperty("note",note);if(assigneeId==null)o.add("assigneeId",JsonNull.INSTANCE);else o.addProperty("assigneeId",assigneeId);return o;
        }
        public Payload completed(int count){
            if(count<0||count>quantity)throw invalid();
            return new Payload(title,category,quantity,count,important,dueDate,note,assigneeId,false);
        }
    }
    public static final class Record {
        public final String id,authorId;public final long revision;public final boolean deleted;public final Payload payload;
        Record(String id,String authorId,long revision,Payload payload,boolean deleted){
            this.id=id;this.authorId=authorId;this.revision=revision;this.payload=payload;this.deleted=deleted;
        }
    }
    public static final class ViewData {
        public final String role;
        public final List<Member> members;
        public final List<Record> items;
        ViewData(String role,List<Member> members,List<Record> items){
            this.role=role;this.members=Collections.unmodifiableList(members);this.items=Collections.unmodifiableList(items);
        }
        public Member member(String id){if(id==null)return null;for(Member m:members)if(id.equals(m.id))return m;return null;}
        public Record item(String id){if(id==null)return null;for(Record r:items)if(id.equals(r.id))return r;return null;}
    }
    private static IllegalArgumentException invalid(){return new IllegalArgumentException("Dữ liệu checklist nhóm không hợp lệ.");}
    private static JsonElement require(JsonObject o,String key){if(o==null||!o.has(key)||o.get(key).isJsonNull())throw invalid();return o.get(key);}
    private static JsonObject object(JsonElement e){if(e==null||!e.isJsonObject())throw invalid();return e.getAsJsonObject();}
    private static JsonArray array(JsonObject o,String key){JsonElement e=require(o,key);if(!e.isJsonArray())throw invalid();return e.getAsJsonArray();}
    private static String string(JsonObject o,String key,int max,boolean optional){
        JsonElement e=o==null?null:o.get(key);if(e==null||e.isJsonNull()){if(optional)return "";throw invalid();}
        if(!e.isJsonPrimitive()||!e.getAsJsonPrimitive().isString())throw invalid();
        String s=e.getAsString();if(s.length()>max||(!optional&&s.trim().isEmpty()))throw invalid();return s;
    }
    private static boolean bool(JsonObject o,String key,boolean optional){
        JsonElement e=o==null?null:o.get(key);if(e==null||e.isJsonNull()){if(optional)return false;throw invalid();}
        if(!e.isJsonPrimitive()||!e.getAsJsonPrimitive().isBoolean())throw invalid();return e.getAsBoolean();
    }
    private static long number(JsonObject o,String key,long min,long max){
        JsonElement e=require(o,key);if(!e.isJsonPrimitive()||!e.getAsJsonPrimitive().isNumber())throw invalid();
        try{long n=e.getAsBigDecimal().longValueExact();if(n<min||n>max)throw invalid();return n;}
        catch(ArithmeticException|NumberFormatException ex){throw invalid();}
    }
    public static boolean canWrite(String role){return "owner".equals(role)||"editor".equals(role);}
    private static boolean validRole(String role){return canWrite(role)||"viewer".equals(role);}
    private static String role(JsonObject body){String role=string(body,"role",10,false);if(!validRole(role))throw invalid();return role;}
    private static final Set<String> PAYLOAD_KEYS=new HashSet<>(Arrays.asList(
            "title","category","quantity","completedQuantity","important","dueDate","note","assigneeId","formerAssignee"));
    public static Payload payload(JsonObject o){
        if(o==null||!PAYLOAD_KEYS.containsAll(o.keySet()))throw invalid();
        String title=string(o,"title",160,false),category=string(o,"category",60,false),date=string(o,"dueDate",10,true);
        String note=string(o,"note",1000,true),assignee=string(o,"assigneeId",180,true);
        int quantity=(int)number(o,"quantity",1,999),completed=(int)number(o,"completedQuantity",0,quantity);
        if(!TripChecklist.validDate(date))throw invalid();
        if(assignee.isEmpty())assignee=null;
        boolean former=bool(o,"formerAssignee",true);
        if(former&&assignee!=null)throw invalid();
        boolean important=bool(o,"important",false);
        return new Payload(title,category,quantity,completed,important,date,note,assignee,former);
    }
    public static Payload create(String title,String category,int quantity,int completed,boolean important,String due,String note,String assigneeId){
        TripChecklist.Item row=TripChecklist.create(title,category,"",due,note,quantity,completed,important);
        if(assigneeId!=null&&(assigneeId.isBlank()||assigneeId.length()>180))throw invalid();
        return new Payload(row.title,row.category,row.quantity,row.completedQuantity,row.important,row.dueDate,row.note,assigneeId,false);
    }
    public static Record record(JsonObject o){
        String id=string(o,"id",180,false),author=string(o,"authorId",180,false);
        long revision=number(o,"revision",1,MAX_SAFE);boolean removed=bool(o,"deleted",false);
        return new Record(id,author,revision,payload(object(require(o,"payload"))),removed);
    }
    public static ViewData list(JsonObject body){
        if(!bool(body,"success",false))throw invalid();String role=role(body);
        JsonArray rows=array(body,"items"),members=array(body,"members");if(rows.size()>MAX_ACTIVE||members.size()>500)throw invalid();
        Set<String> ids=new HashSet<>(),memberIds=new HashSet<>();List<Member> parsedMembers=new ArrayList<>();List<Record> records=new ArrayList<>();
        for(JsonElement element:members){
            JsonObject o=object(element);String id=string(o,"id",180,false),name=string(o,"fullname",180,true);
            if(!memberIds.add(id))throw invalid();parsedMembers.add(new Member(id,name.isBlank()?"Thành viên":name,role(o)));
        }
        for(JsonElement element:rows){Record row=record(object(element));if(row.deleted||!ids.add(row.id))throw invalid();records.add(row);}
        records.sort(Comparator.comparing((Record r)->r.payload.category).thenComparing(r->r.payload.title).thenComparing(r->r.id));
        return new ViewData(role,parsedMembers,records);
    }
    /** Only our outgoing operation, retained privately across uncertain network results. No list cache.
     *  Nothing is resent automatically. Same opId and base revision must be reused on retry. */
    public static final class Pending {
        public int schema=1;
        public boolean pending;
        public String opId,id,action,rejection="";
        public long baseRevision;
        public JsonObject payload;
        public static Pending createOperation(String action,String id,long revision,JsonObject payload){
            Pending p=new Pending();p.pending=true;p.opId=UUID.randomUUID().toString();p.id=id;p.action=action;
            p.baseRevision=revision;p.payload=payload==null?new JsonObject():payload.deepCopy();p.validate();return p;
        }
        public boolean empty(){return !pending;}
        public boolean rejected(){return pending&&rejection!=null&&!rejection.isBlank();}
        public void validate(){
            if(schema!=1)throw invalid();if(!pending)return;
            if(opId==null||!opId.matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")||
                    id==null||id.isBlank()||id.length()>180||baseRevision<0||baseRevision>MAX_SAFE||payload==null)throw invalid();
            if("create".equals(action)){if(baseRevision!=0)throw invalid();TripGroupChecklist.payload(payload);}
            else if("update".equals(action)){if(baseRevision==0)throw invalid();TripGroupChecklist.payload(payload);}
            else if("delete".equals(action)){if(baseRevision==0||payload.size()!=0)throw invalid();}
            else throw invalid();
            if(payload.has("formerAssignee"))throw invalid();
            if(rejection!=null&&rejection.length()>80)throw invalid();
        }
        public JsonObject request(){
            validate();if(!pending)throw invalid();JsonObject o=new JsonObject();o.addProperty("opId",opId);o.addProperty("id",id);
            o.addProperty("action",action);o.addProperty("baseRevision",baseRevision);o.add("payload",payload.deepCopy());return o;
        }
        public boolean matches(Record r){return r!=null&&id.equals(r.id)&&r.revision>baseRevision&&r.deleted=="delete".equals(action);}
    }
}
