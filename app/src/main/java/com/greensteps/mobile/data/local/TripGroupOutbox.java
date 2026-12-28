package com.greensteps.mobile.data.local;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.Set;

/** One explicitly chosen pending mutation per account/trip/group tool.
 *  A failure never creates a new opId or claims the server committed the mutation. */
public final class TripGroupOutbox {
    private TripGroupOutbox(){}
    private static final Object LOCK=new Object();
    private static final Set<String> KINDS=java.util.Collections.unmodifiableSet(new java.util.HashSet<>(java.util.Arrays.asList("checklist","expense","journal")));
    public static final class State {
        public JsonObject operation;
        public boolean unreadable;
        public int version=1;
        State(){}
        State(JsonObject operation,boolean unreadable){this.operation=operation;this.unreadable=unreadable;}
    }
    private static String storage(String kind){return "group_outbox_"+kind+"_v1";}
    private static boolean allowed(TripWorkspace ws,String kind){return ws!=null&&!ws.local&&KINDS.contains(java.util.Objects.requireNonNull(kind));}
    private static String opId(JsonObject o){
        if(o==null)return null;JsonElement e=o.get("opId");
        if(e==null||!e.isJsonPrimitive()||!e.getAsJsonPrimitive().isString())return null;
        String id=e.getAsString();return id.matches("[A-Za-z0-9_-]{16,128}")?id:null;
    }
    public static State read(TripWorkspace ws,String kind){
        if(!allowed(ws,kind))return new State(null,true);
        synchronized(LOCK){
            State state=ws.read(storage(kind),State.class);
            if(state==null)return new State(null,ws.exists(storage(kind)));
            if(state.version!=1||state.unreadable||state.operation!=null&&opId(state.operation)==null)return new State(null,true);
            return new State(state.operation==null?null:state.operation.deepCopy(),false);
        }
    }
    public static boolean stage(TripWorkspace ws,String kind,JsonObject operation){
        if(!allowed(ws,kind)||opId(operation)==null)return false;
        synchronized(LOCK){
            State old=read(ws,kind);
            if(old.unreadable)return false;
            if(old.operation!=null)return old.operation.equals(operation);
            return ws.write(storage(kind),new State(operation.deepCopy(),false));
        }
    }
    public static boolean clear(TripWorkspace ws,String kind,String acknowledgedOpId){
        if(!allowed(ws,kind)||acknowledgedOpId==null)return false;
        synchronized(LOCK){
            State old=read(ws,kind);
            if(old.unreadable)return false;
            if(old.operation==null)return true;
            if(!acknowledgedOpId.equals(opId(old.operation)))return false;
            return ws.write(storage(kind),new State(null,false));
        }
    }
}