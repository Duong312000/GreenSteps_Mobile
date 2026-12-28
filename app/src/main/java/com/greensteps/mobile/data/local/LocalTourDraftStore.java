package com.greensteps.mobile.data.local;

import android.content.Context;
import android.content.SharedPreferences;
import com.google.gson.Gson;
import com.greensteps.mobile.data.model.FullApiModels;
import com.greensteps.mobile.data.model.ItineraryModels;
import com.greensteps.mobile.data.model.TourDetail;

/** Private, device-local itinerary drafts; no account required. */
public final class LocalTourDraftStore {
    private static final Object DRAFT_LOCK=new Object();
    private final SharedPreferences prefs;
    private final Context context;
    private final Gson gson = new Gson();

    public LocalTourDraftStore(Context context) {
        this.context=context.getApplicationContext();
        prefs = context.getSharedPreferences("greensteps_local_tour_drafts", Context.MODE_PRIVATE);
    }

    public FullApiModels.SaveItineraryRequest load(String id) {
        if (id == null) return null;
        synchronized(DRAFT_LOCK){
        if(!privateAllowed(id))return null;
        String json = prefs.getString("draft:" + id, null);
        if (json == null) return null;
        try {
            FullApiModels.SaveItineraryRequest draft=gson.fromJson(json,FullApiModels.SaveItineraryRequest.class);
            if(TripStopIdentity.ensure(draft)&&!prefs.edit().putString("draft:"+id,gson.toJson(draft)).commit())return gson.fromJson(json,FullApiModels.SaveItineraryRequest.class);
            return draft;
        }
        catch (RuntimeException error) { return null; }
        }
    }

    /** Widget reads only an explicitly chosen active guest draft, without stop-ID repair or writes. */
    public FullApiModels.SaveItineraryRequest loadWidgetGuest(String id){
        if(id==null||!id.matches("[A-Za-z0-9_-]{1,180}"))return null;
        synchronized(DRAFT_LOCK){
            if(new SessionManager(context).isLoggedIn()||!privateAllowed(id)||privateOwner(id)!=null||isArchived(id)||prefs.getBoolean("synced:"+id,false)||prefs.contains("checkout_sync_owner:"+id)||prefs.contains("checkout_sync_id:"+id))return null;
            String json=prefs.getString("draft:"+id,null);
            if(json==null||json.length()>2*1024*1024)return null;
            try{FullApiModels.SaveItineraryRequest draft=gson.fromJson(json,FullApiModels.SaveItineraryRequest.class);return draft!=null&&id.equals(draft.id)?draft:null;}
            catch(RuntimeException e){return null;}
        }
    }

    public java.util.List<ItineraryModels.ItineraryItem> listWidgetGuest(){
        java.util.List<ItineraryModels.ItineraryItem> result=new java.util.ArrayList<>();
        if(new SessionManager(context).isLoggedIn())return result;
        java.util.List<String> ids=new java.util.ArrayList<>();for(String key:prefs.getAll().keySet())if(key.startsWith("draft:"))ids.add(key.substring(6));
        ids.sort((a,b)->Long.compare(prefs.getLong("updated:"+b,0),prefs.getLong("updated:"+a,0)));
        for(String id:ids){var draft=loadWidgetGuest(id);if(draft==null)continue;var item=new ItineraryModels.ItineraryItem();item.id=id;item.title=draft.name;item.localOnly=true;result.add(item);if(result.size()>=100)break;}
        return result;
    }
    /** Opaque snapshot consent. The source's raw content, owner and session must
     * still match inside the write lock when the user confirms. */
    public static final class ClonePreview {
        private final String sourceId,hash,owner,session;
        private boolean consumed;
        private String createdId;
        public final String sourceTitle,copyTitle,startDate,endDate;
        public final int days,stops;
        public final boolean hasDates,accountPrivate;
        private ClonePreview(String id,String hash,String owner,String session,FullApiModels.SaveItineraryRequest source,com.greensteps.mobile.domain.LocalItineraryClone.Result result){
            sourceId=id;this.hash=hash;this.owner=owner;this.session=session;
            sourceTitle=source.name;copyTitle=result.draft.name;startDate=source.startDate;endDate=source.endDate;
            days=result.draft.days;stops=result.stopCount;hasDates=result.hasDates;accountPrivate=owner!=null;
        }
    }
    private static final int MAX_CLONE_JSON=2*1024*1024;
    private static String cloneHash(String value){
        try{
            byte[] hash=java.security.MessageDigest.getInstance("SHA-256").digest(value.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            StringBuilder out=new StringBuilder();for(byte b:hash)out.append(String.format(java.util.Locale.ROOT,"%02x",b&255));return out.toString();
        }catch(java.security.NoSuchAlgorithmException e){throw new IllegalStateException(e);}
    }
    private String cloneSession(){
        SessionManager session=new SessionManager(context);
        if(!session.isLoggedIn())return cloneHash("guest:"+session.widgetGuestEpoch());
        String account=session.getUserId(),token=session.getToken();
        if(account==null||account.trim().isEmpty()||token==null||token.trim().isEmpty())return null;
        return cloneHash("account:"+account+"\n"+token+"\n"+session.widgetGuestEpoch());
    }
    private boolean cloneSourceAllowed(String id){
        if(id==null||!id.matches("[A-Za-z0-9_-]{1,180}")||id.startsWith("gi_")||id.startsWith("iti_gi_")
            ||!privateAllowed(id)||prefs.getBoolean("synced:"+id,false)||isArchived(id)
            ||prefs.contains("checkout_sync_id:"+id)||prefs.contains("checkout_sync_owner:"+id))return false;
        String owner=privateOwner(id);return owner==null||!owner.trim().isEmpty();
    }
    public ClonePreview previewLocalClone(String sourceId){
        synchronized(DRAFT_LOCK){
            if(!cloneSourceAllowed(sourceId))return null;
            String raw=prefs.getString("draft:"+sourceId,null),session=cloneSession(),owner=privateOwner(sourceId);
            if(raw==null||raw.length()>MAX_CLONE_JSON||session==null)return null;
            try{
                FullApiModels.SaveItineraryRequest source=gson.fromJson(raw,FullApiModels.SaveItineraryRequest.class);
                if(source==null||!sourceId.equals(source.id))return null;
                // No load()/stop-ID repair of the original. Preview is read-only.
                var result=com.greensteps.mobile.domain.LocalItineraryClone.create(source,"iti_"+java.util.UUID.randomUUID(),true);
                if(gson.toJson(result.draft).length()>MAX_CLONE_JSON||!cloneSourceAllowed(sourceId)||!java.util.Objects.equals(session,cloneSession()))return null;
                return new ClonePreview(sourceId,cloneHash(raw),owner,session,source,result);
            }catch(RuntimeException e){return null;}
        }
    }
    public FullApiModels.SaveItineraryRequest cloneFromPreview(ClonePreview preview,boolean keepDates){
        if(preview==null)return null;
        FullApiModels.SaveItineraryRequest copy;
        synchronized(DRAFT_LOCK){
            if(preview.consumed||!cloneSourceAllowed(preview.sourceId)||!java.util.Objects.equals(preview.session,cloneSession())||!java.util.Objects.equals(preview.owner,privateOwner(preview.sourceId)))return null;
            String raw=prefs.getString("draft:"+preview.sourceId,null);
            if(raw==null||raw.length()>MAX_CLONE_JSON||!preview.hash.equals(cloneHash(raw)))return null;
            try{
                FullApiModels.SaveItineraryRequest source=gson.fromJson(raw,FullApiModels.SaveItineraryRequest.class);
                if(source==null||!preview.sourceId.equals(source.id))return null;
                String id;do{id="iti_"+java.util.UUID.randomUUID();}while(prefs.contains("draft:"+id)||prefs.contains("private_owner:"+id)||prefs.contains("synced:"+id)||prefs.contains("archived:"+id));
                copy=com.greensteps.mobile.domain.LocalItineraryClone.create(source,id,keepDates).draft;
                String json=gson.toJson(copy);
                if(json.length()>MAX_CLONE_JSON||!cloneSourceAllowed(preview.sourceId)||!java.util.Objects.equals(preview.session,cloneSession())||!java.util.Objects.equals(preview.owner,privateOwner(preview.sourceId))
                    ||!raw.equals(prefs.getString("draft:"+preview.sourceId,null)))return null;
                SharedPreferences.Editor editor=prefs.edit().putString("draft:"+id,json).putLong("updated:"+id,System.currentTimeMillis());
                // Same scope in the SAME atomic write. Never create an unowned copy
                // of an account-private draft, even if the session changes next.
                if(preview.owner!=null)editor.putString("private_owner:"+id,preview.owner);
                if(!editor.commit())return null;preview.consumed=true;preview.createdId=id;
            }catch(RuntimeException e){return null;}
        }
        // No reminder refresh, source tour association, side-tool records, or
        // booking/account/cloud linkage is copied. Notify only the existing list/widget.
        try{com.greensteps.mobile.widget.TripWidgetProvider.changed(context);}catch(RuntimeException ignored){}
        return copy;
    }
    /** Used only to avoid reopening another account's copy after an async UI completion. */
    public boolean canOpenClone(ClonePreview preview,String copyId){
        synchronized(DRAFT_LOCK){return preview!=null&&preview.consumed&&copyId!=null&&copyId.equals(preview.createdId)&&java.util.Objects.equals(preview.session,cloneSession())
            &&java.util.Objects.equals(preview.owner,privateOwner(copyId))&&cloneSourceAllowed(copyId)&&prefs.contains("draft:"+copyId);}
    }
    public FullApiModels.SaveItineraryRequest forTour(String tourId) {
        if (tourId == null) return null;
        String id=prefs.getString("tour:"+tourId,null);return isArchived(id)?null:load(id);
    }

    public FullApiModels.SaveItineraryRequest create(String tourId, TourDetail tour) {
        FullApiModels.SaveItineraryRequest request = tour.editableCopy("iti_" + java.util.UUID.randomUUID());
        TripStopIdentity.ensure(request);
        if (!prefs.edit().putString("draft:" + request.id, gson.toJson(request))
                .putString("tour:" + tourId, request.id).putLong("updated:" + request.id,System.currentTimeMillis()).commit()) return null;
        return request;
    }

    public boolean save(FullApiModels.SaveItineraryRequest request){return saveInternal(request,null);}
    /** A cloud-derived offline recovery copy belongs to the authenticated account, never a guest. */
    public boolean saveForAccount(FullApiModels.SaveItineraryRequest request,String owner){
        var session=new SessionManager(context);
        if(owner==null||owner.isBlank()||!session.isLoggedIn()||!owner.equals(session.getUserId()))return false;
        return saveInternal(request,owner);
    }
    public String privateOwner(String id){return id==null?null:prefs.getString("private_owner:"+id,null);}
    private boolean ownershipAllows(String id,String account){
        return id!=null&&com.greensteps.mobile.domain.LocalDraftOwnership.allows(
            prefs.getString("private_owner:"+id,null),prefs.getString("checkout_sync_owner:"+id,null),account);
    }
    private boolean privateAllowed(String id){
        var session=new SessionManager(context);
        return ownershipAllows(id,session.isLoggedIn()?session.getUserId():null);
    }
    private boolean saveInternal(FullApiModels.SaveItineraryRequest request,String owner){
        if(request==null||request.id==null||request.id.isBlank())return false;
        boolean saved;
        synchronized(DRAFT_LOCK){
            if(!privateAllowed(request.id)||prefs.getBoolean("synced:"+request.id,false)||prefs.contains("checkout_sync_owner:"+request.id)||prefs.contains("checkout_sync_id:"+request.id))return false;
            String prior=prefs.getString("private_owner:"+request.id,null);if(prior!=null&&owner!=null&&!prior.equals(owner))return false;
            TripStopIdentity.ensure(request);
            var editor=prefs.edit().putString("draft:"+request.id,gson.toJson(request)).putLong("updated:"+request.id,System.currentTimeMillis());
            if(owner!=null)editor.putString("private_owner:"+request.id,owner);
            saved=editor.commit();
        }
        if(saved){com.greensteps.mobile.util.TripReminders.refreshLocalDraft(context,request);com.greensteps.mobile.widget.TripWidgetProvider.changed(context);}
        return saved;
    }

    public String sourceTourFor(String id) {
        if (id == null) return null;
        for (var entry : prefs.getAll().entrySet())
            if (entry.getKey().startsWith("tour:") && id.equals(entry.getValue())) return entry.getKey().substring(5);
        return null;
    }
    public void detachTour(String tourId, String id) {
        boolean committed;
        synchronized(DRAFT_LOCK){
            var editor = prefs.edit().putBoolean("synced:" + id,true);
            String source = tourId != null ? tourId : sourceTourFor(id);
            if (source != null && id.equals(prefs.getString("tour:" + source,null))) editor.remove("tour:" + source);
            committed=editor.commit();
        }
        if(committed){com.greensteps.mobile.util.TripReminders.cancelLocalTrip(context,id);com.greensteps.mobile.widget.TripWidgetProvider.changed(context);}
    }
    public boolean markCheckoutSynced(String localId,String serverId,String accountId){
        boolean linked;
        synchronized(DRAFT_LOCK){
            var session=new SessionManager(context);
            if(localId==null||serverId==null||accountId==null||accountId.isBlank()||!session.isLoggedIn()||!accountId.equals(session.getUserId())||!privateAllowed(localId)||!prefs.contains("draft:"+localId))return false;
            String prior=prefs.getString("checkout_sync_owner:"+localId,null);
            String privateOwner=prefs.getString("private_owner:"+localId,null);
            if(prior!=null&&(!prior.equals(accountId)||!serverId.equals(prefs.getString("checkout_sync_id:"+localId,null))))return false;
            if(prior==null&&prefs.contains("checkout_sync_id:"+localId))return false;
            if(!com.greensteps.mobile.domain.LocalDraftOwnership.allows(privateOwner,prior,accountId))return false;
            for(var row:prefs.getAll().entrySet()){
                if(!row.getKey().startsWith("checkout_sync_id:")||!serverId.equals(row.getValue()))continue;
                String oldLocal=row.getKey().substring("checkout_sync_id:".length());
                if(!oldLocal.equals(localId)&&accountId.equals(prefs.getString("checkout_sync_owner:"+oldLocal,null)))return false;
            }
            String source=sourceTourFor(localId);
            var editor=prefs.edit().putBoolean("synced:"+localId,true).putString("checkout_sync_id:"+localId,serverId).putString("checkout_sync_owner:"+localId,accountId)
                .putString("private_owner:"+localId,accountId);
            // Record true guest provenance only at the FIRST authorized link.
            // No retroactive inference and no copying/migration of private tools.
            if(com.greensteps.mobile.domain.LocalDraftOwnership.firstGuestLink(privateOwner,prior))editor.putBoolean("checkout_sync_was_guest:"+localId,true);
            if(source!=null&&localId.equals(prefs.getString("tour:"+source,null)))editor.remove("tour:"+source);
            linked=editor.commit();
        }
        if(linked){com.greensteps.mobile.util.TripReminders.cancelLocalTrip(context,localId);com.greensteps.mobile.widget.TripWidgetProvider.changed(context);}
        return linked;
    }

    public String checkoutSyncedId(String localId,String accountId){
        return localId!=null&&accountId!=null&&!accountId.isBlank()&&privateAllowed(localId)&&ownershipAllows(localId,accountId)&&accountId.equals(prefs.getString("checkout_sync_owner:"+localId,null))?prefs.getString("checkout_sync_id:"+localId,null):null;
    }
    /** An explicitly linked local draft remains device-local; its tools resolve to exactly the linked owner. */
    public String workspaceLocalId(String cloudId,String accountId){
        if(cloudId==null||accountId==null||accountId.isBlank())return null;
        String found=null;
        for(var row:prefs.getAll().entrySet()){
            if(!row.getKey().startsWith("checkout_sync_id:")||!cloudId.equals(row.getValue()))continue;
            String id=row.getKey().substring("checkout_sync_id:".length());
            if(!accountId.equals(prefs.getString("checkout_sync_owner:"+id,null))||!prefs.contains("draft:"+id)||!privateAllowed(id)||!ownershipAllows(id,accountId))continue;
            if(found!=null&&!found.equals(id))return null; // ambiguous aliases must not be merged
            found=id;
        }
        return found;
    }
    /** Exact first-guest-link provenance; never infer legacy or account-private links. */
    boolean provenFormerGuestLink(String localId,String cloudId,String accountId){
        synchronized(DRAFT_LOCK){
            var session=new SessionManager(context);
            if(localId==null||cloudId==null||accountId==null||accountId.trim().isEmpty()||!session.isLoggedIn()||!accountId.equals(session.getUserId()))return false;
            return prefs.contains("draft:"+localId)&&prefs.getBoolean("synced:"+localId,false)&&prefs.getBoolean("checkout_sync_was_guest:"+localId,false)
                &&accountId.equals(prefs.getString("private_owner:"+localId,null))
                &&accountId.equals(prefs.getString("checkout_sync_owner:"+localId,null))
                &&cloudId.equals(prefs.getString("checkout_sync_id:"+localId,null))
                &&localId.equals(workspaceLocalId(cloudId,accountId));
        }
    }
    public boolean workspaceAccessible(String localId,String accountId){
        return localId!=null&&prefs.contains("draft:"+localId)&&privateAllowed(localId)&&ownershipAllows(localId,accountId)&&!prefs.getBoolean("synced:"+localId,false)&&!prefs.contains("checkout_sync_owner:"+localId)&&!prefs.contains("checkout_sync_id:"+localId);
    }
    public boolean delete(String id) {
        boolean deleted;
        synchronized(DRAFT_LOCK){
            if(id==null||!privateAllowed(id))return false;
            var editor = prefs.edit().remove("draft:" + id).remove("updated:" + id).remove("synced:" + id).remove("checkout_sync_id:"+id).remove("checkout_sync_owner:"+id).remove("checkout_sync_was_guest:"+id).remove("archived:"+id).remove("private_owner:"+id);
            String source = sourceTourFor(id);
            if (source != null) editor.remove("tour:" + source);
            deleted=editor.commit();
        }
        if(deleted){com.greensteps.mobile.util.TripReminders.cancelLocalTrip(context,id);com.greensteps.mobile.widget.TripWidgetProvider.changed(context);}
        return deleted;
    }
    public boolean isArchived(String id){return id!=null&&prefs.getBoolean("archived:"+id,false);}
    public boolean setArchived(String id,boolean archived){
        boolean ok;
        synchronized(DRAFT_LOCK){
            if(id==null||!privateAllowed(id)||!prefs.contains("draft:"+id)||prefs.getBoolean("synced:"+id,false))return false;
            ok=prefs.edit().putBoolean("archived:"+id,archived).commit();
        }
        if(ok&&archived)com.greensteps.mobile.util.TripReminders.cancelLocalTrip(context,id);
        if(ok)com.greensteps.mobile.widget.TripWidgetProvider.changed(context);
        return ok;
    }
    public java.util.List<ItineraryModels.ItineraryItem> listArchived(){return list(true);}
    public java.util.List<ItineraryModels.ItineraryItem> list(){return list(false);}
    private java.util.List<ItineraryModels.ItineraryItem> list(boolean archived) {
        java.util.List<ItineraryModels.ItineraryItem> result = new java.util.ArrayList<>();
        for (String key : prefs.getAll().keySet()) {
            if (!key.startsWith("draft:")) continue;
            String id = key.substring(6);
            if (prefs.getBoolean("synced:" + id,false)||prefs.contains("checkout_sync_owner:"+id)||prefs.contains("checkout_sync_id:"+id)||isArchived(id)!=archived) continue;
            var draft = load(id);
            if (draft == null) continue;
            var item = new ItineraryModels.ItineraryItem();
            item.id = id; item.title = draft.name; item.destination = draft.destination; item.imageUrl = draft.imageUrl;
            item.days = String.valueOf(draft.days); item.status = "draft";
            item.cost = new com.google.gson.JsonPrimitive(draft.totalCost); item.localOnly = true;
            result.add(item);
        }
        result.sort((a,b) -> Long.compare(prefs.getLong("updated:" + b.id,0),prefs.getLong("updated:" + a.id,0)));
        return result;
    }
    public FullApiModels.SaveItineraryRequest createManual(String name, String destination, int days, ItineraryModels.Plan plan) {
        java.util.List<java.util.List<java.util.Map<String,Object>>> data = new java.util.ArrayList<>();
        for (int d=0; d<days; d++) {
            java.util.List<java.util.Map<String,Object>> rows = new java.util.ArrayList<>();
            if (plan != null && plan.days != null && d < plan.days.size() && plan.days.get(d) != null) {
                for (var stop : plan.days.get(d)) {
                    if (stop == null) continue;
                    java.util.Map<String,Object> row = new java.util.LinkedHashMap<>();
                    row.put("title",stop.name); row.put("name",stop.name); row.put("time",stop.time);
                    row.put("serviceId",stop.serviceId); row.put("type",stop.type); row.put("verified",stop.verified);
                    row.put("day",d+1); rows.add(row);
                }
            }
            data.add(rows);
        }
        var request = new FullApiModels.SaveItineraryRequest("iti_" + java.util.UUID.randomUUID(),name,destination,days,0,0,data);
        if (plan != null) { request.startDate = plan.startDate; request.endDate = plan.endDate; }
        return save(request) ? request : null;
    }
}
