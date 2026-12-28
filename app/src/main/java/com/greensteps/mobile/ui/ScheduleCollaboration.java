package com.greensteps.mobile.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import com.greensteps.mobile.data.model.FullApiModels;
import com.greensteps.mobile.data.network.ApiClient;
import com.google.gson.Gson;
import java.util.*;
import java.util.function.*;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Authorization is supplied by the server; foreground polling is not live presence.
 * Clients must use the observed revision, never a guessed current revision.
 */
final class ScheduleCollaboration {
    private ScheduleCollaboration(){}
    private static final Gson GSON = new Gson();
    static final String WEB_ORIGIN="https://greensteps-livid.vercel.app";
    static String inviteLink(String id,String sender){
        if(id==null||id.isBlank())throw new IllegalArgumentException("Missing trip");
        return Uri.parse(WEB_ORIGIN).buildUpon().appendPath("schedule").appendPath(id)
                .appendQueryParameter("join","1").appendQueryParameter("collab","1")
                .appendQueryParameter("senderName",sender==null?"":sender).build().toString();
    }
    static boolean mayEdit(FullApiModels.ItineraryDetailResponse detail,String userId){
        return isOwner(detail,userId)||(detail!=null&&detail.revision!=null&&userId!=null&&!userId.isBlank()&&"editor".equals(detail.collaborationRole));
    }
    static boolean isOwner(FullApiModels.ItineraryDetailResponse detail,String userId){
        return detail!=null&&detail.userId!=null&&userId!=null&&!userId.isBlank()&&detail.userId.equals(userId);
    }
    static String roleLabel(String role){
        return "owner".equals(role)?"Ch\u1ee7 chuy\u1ebfn đi":"editor".equals(role)?"Quy\u1ec1n s\u1eeda":"Quy\u1ec1n xem";
    }
    static String rosterText(FullApiModels.ItineraryDetailResponse detail,String current){
        StringBuilder text=new StringBuilder();
        if(detail!=null&&detail.collaborators!=null) for(var member:detail.collaborators){
            if(member==null)continue;
            text.append(member.displayName());
            if(Objects.equals(member.id,current))text.append(" (Bạn)");
            text.append(" • ").append(roleLabel(Objects.equals(member.id,detail.userId)?"owner":member.role)).append('\n');
        }
        if(text.length()==0)text.append("Chưa có danh sách thành viên được xác nhận.");
        text.append("\nĐồng bộ khi mở và có mạng; danh sách không thể hiện trạng thái đang hoạt động.");
        return text.toString();
    }
    static final class OwnerMutation {
        String kind,userId,label,opId;
        Long targetRevision,baseRevision;
        OwnerMutation(){}
        OwnerMutation(String kind,String userId,String label,Long targetRevision,Long baseRevision){
            this.kind=kind;this.userId=userId;this.label=label;this.targetRevision=targetRevision;this.baseRevision=baseRevision;this.opId=UUID.randomUUID().toString();
        }
        Map<String,Object> body(){
            Map<String,Object> out=new LinkedHashMap<>();out.put("baseRevision",baseRevision);out.put("opId",opId);
            if("transfer".equals(kind))out.put("userId",userId);else out.put("targetRevision",targetRevision);return out;
        }
        boolean valid(){return opId!=null&&baseRevision!=null&&("transfer".equals(kind)&&userId!=null||"restore".equals(kind)&&targetRevision!=null);}
    }
    static void showMembers(Activity host,FullApiModels.ItineraryDetailResponse detail,String current,Runnable invite,Runnable refresh){
        showMembers(host,detail,current,invite,refresh,null);
    }
    static void showMembers(Activity host,FullApiModels.ItineraryDetailResponse detail,String current,Runnable invite,Runnable refresh,Consumer<OwnerMutation> mutation){
        if(detail==null||detail.id==null)return;
        final String id=detail.id;
        boolean owner=isOwner(detail,current),mayMutate=owner&&mutation!=null&&detail.revision!=null&&"draft".equals(detail.status);
        var builder=new AlertDialog.Builder(host).setTitle("Thành viên chuyến đi")
            .setMessage(rosterText(detail,current)).setNegativeButton("Đóng",null)
            .setNeutralButton("Lịch sử",(d,w)->showHistory(host,id,mayMutate?mutation:null,detail.collaborators));
        if(owner&&invite!=null)builder.setPositiveButton("Quản lý",(d,w)->{
            List<String> options=new ArrayList<>(Arrays.asList("Tạo lời mời","Đổi quyền hoặc xoá thành viên","Xem lời mời đã tạo"));
            if(mayMutate)options.add("Chuyển quyền chủ chuyến đi");
            new AlertDialog.Builder(host).setTitle("Quản lý thành viên").setItems(options.toArray(new String[0]),(x,k)->{
                if(k==0)invite.run();else if(k==1)manageMembers(host,id,current,refresh);else if(k==2)manageInvites(host,id);else selectTransfer(host,id,current,mutation);
            }).show();
        });
        builder.show();
    }
    private static void selectTransfer(Activity host,String id,String current,Consumer<OwnerMutation> mutation){
        ApiClient.get(host).listTripMembers(id).enqueue(read(host,body->{
            if(!body.success||!"owner".equals(body.collaborationRole)||body.revision==null||body.members==null){message(host,"Không thể xác minh quyền chủ chuyến đi.");return;}
            List<FullApiModels.Collaborator> rows=new ArrayList<>();List<String> labels=new ArrayList<>();
            for(var member:body.members)if(member!=null&&member.id!=null&&!Objects.equals(member.id,current)&&("editor".equals(member.role)||"viewer".equals(member.role))){rows.add(member);labels.add(member.displayName()+" • "+roleLabel(member.role));}
            if(rows.isEmpty()){message(host,"Cần có thành viên đã tham gia để chuyển quyền.");return;}
            new AlertDialog.Builder(host).setTitle("Chọn chủ chuyến đi mới").setItems(labels.toArray(new String[0]),(d,i)->{
                var member=rows.get(i);mutation.accept(new OwnerMutation("transfer",member.id,member.displayName(),null,body.revision));
            }).setNegativeButton("Hủy",null).show();
        }));
    }
    private static boolean alive(Activity host){return !host.isFinishing()&&!host.isDestroyed();}
    private static void message(Activity host,String value){if(alive(host)) android.widget.Toast.makeText(host,value,android.widget.Toast.LENGTH_LONG).show();}
    private static <T> Callback<T> read(Activity host,Consumer<T> ok){
        return new Callback<>(){
            public void onResponse(Call<T> c,Response<T> r){
                if(!alive(host))return;
                if(r.isSuccessful()&&r.body()!=null)ok.accept(r.body());else message(host,"Không tải được thông tin hoặc bạn không còn quyền.");
            }
            public void onFailure(Call<T> c,Throwable t){message(host,"Không có kết nối. Vui lòng thử lại.");}
        };
    }
    private static void manageMembers(Activity host,String id,String current,Runnable refresh){
        ApiClient.get(host).listTripMembers(id).enqueue(read(host,body->{
            if(!body.success||!"owner".equals(body.collaborationRole)||body.members==null){message(host,"Bạn không có quyền quản lý thành viên.");return;}
            List<FullApiModels.Collaborator> rows=new ArrayList<>();List<String> labels=new ArrayList<>();
            for(var member:body.members){
                if(member==null||member.id==null||"owner".equals(member.role)||current.equals(member.id))continue;
                rows.add(member);labels.add(member.displayName()+" · "+roleLabel(member.role));
            }
            if(rows.isEmpty()){message(host,"Chưa có thành viên để quản lý.");return;}
            new AlertDialog.Builder(host).setTitle("Thành viên").setItems(labels.toArray(new String[0]),(d,i)->{
                var member=rows.get(i);
                new AlertDialog.Builder(host).setTitle(member.displayName()).setItems(new String[]{"Cho phép sửa","Chỉ xem","Thu hồi quyền"},(x,k)->{
                    String action=k==2?"Thu hồi quyền":k==0?"Cho phép sửa":"Chỉ xem";
                    new AlertDialog.Builder(host).setTitle(action+"?").setMessage("Thay đổi quyền của "+member.displayName()).setNegativeButton("Hủy",null)
                        .setPositiveButton("Xác nhận",(a,b)->{
                            var req=k==2?ApiClient.get(host).removeTripMember(id,member.id):ApiClient.get(host).updateTripMemberRole(id,member.id,Map.of("role",k==0?"editor":"viewer"));
                            req.enqueue(read(host,result->{if(result.success){message(host,"Đã cập nhật quyền.");if(refresh!=null)refresh.run();}else message(host,"Chưa cập nhật được quyền.");}));
                        }).show();
                }).show();
            }).setNegativeButton("Đóng",null).show();
        }));
    }
    private static void manageInvites(Activity host,String id){
        ApiClient.get(host).listTripInvites(id).enqueue(read(host,body->{
            if(!body.success||body.invites==null){message(host,"Không tải được lời mời.");return;}
            List<FullApiModels.TripInvite> active=new ArrayList<>();List<String> labels=new ArrayList<>();
            for(var invite:body.invites){if(invite!=null&&invite.inviteId!=null&&invite.consumedAt==null&&invite.revokedAt==null){active.add(invite);labels.add(invite.email+" · "+roleLabel(invite.role)+"\nHạn: "+invite.expiresAt);}}
            if(active.isEmpty()){message(host,"Không có lời mời chưa sử dụng.");return;}
            new AlertDialog.Builder(host).setTitle("Lời mời chưa sử dụng").setItems(labels.toArray(new String[0]),(d,i)->new AlertDialog.Builder(host).setTitle("Thu hồi lời mời?")
                .setMessage(active.get(i).email).setNegativeButton("Hủy",null).setPositiveButton("Thu hồi",(x,k)->ApiClient.get(host).revokeTripInvite(id,active.get(i).inviteId).enqueue(read(host,result->message(host,result.success?"Đã thu hồi.":"Chưa thu hồi được.")))).show()).show();
        }));
    }
    private static void showHistory(Activity host,String id,Consumer<OwnerMutation> mutation,List<FullApiModels.Collaborator> roster){
        ApiClient.get(host).tripHistory(id).enqueue(read(host,body->{
            List<FullApiModels.TripOperationSummary> rows=new ArrayList<>();List<String> labels=new ArrayList<>();
            String actor="không rõ";if(body.operations!=null&&body.revision!=null)for(var op:body.operations)if(op!=null&&Objects.equals(op.revision,body.revision)&&op.actorId!=null)actor=op.actorId;if(roster!=null)for(var member:roster)if(member!=null&&Objects.equals(member.id,actor)){actor=member.displayName();break;}final String lastActor=actor;
            if(body.operations!=null)for(var op:body.operations){if(op!=null){rows.add(op);labels.add("#"+op.revision+" • "+op.at+"\n"+op.summary+(mutation!=null&&body.revision!=null&&op.revision!=null&&op.revision==body.revision-1&&Boolean.TRUE.equals(op.canRestore)?"\nHoàn tác thay đổi gần nhất":""));}}
            if(rows.isEmpty()){message(host,"Chưa có bản ghi lịch sử.");return;}
            new AlertDialog.Builder(host).setTitle("Lịch sử đã lưu").setItems(labels.toArray(new String[0]),(d,i)->{
                var row=rows.get(i);
                if(mutation!=null&&Boolean.TRUE.equals(row.canRestore)&&body.revision!=null&&row.revision!=null&&row.revision==body.revision-1){mutation.accept(new OwnerMutation("restore",null,"#"+row.revision+" (thay đổi cuối bởi "+lastActor+")",row.revision,body.revision));}
                else message(host,"Bản ghi này không hỗ trợ khôi phục.");
            }).setNegativeButton("Đóng",null).show();
        }));
    }
    static void showMembers(Activity host,FullApiModels.ItineraryDetailResponse detail,String current,Runnable invite){
        var builder=new AlertDialog.Builder(host).setTitle("Thành viên chuyến đi").setMessage(rosterText(detail,current)).setNegativeButton("Đóng",null);
        if(isOwner(detail,current)&&invite!=null)builder.setPositiveButton("Mời bạn",(d,w)->invite.run());
        builder.show();
    }

    static String fingerprint(FullApiModels.ItineraryDetailResponse d){
        if(d==null)return "";
        Map<String,Object> state=new LinkedHashMap<>();
        state.put("epoch",d.collaborationEpoch);state.put("revision",d.revision);state.put("role",d.collaborationRole);state.put("id",d.id);state.put("name",d.getDisplayTitle());state.put("destination",d.destination);
        state.put("days",d.days);state.put("status",d.status);state.put("start",d.startDate);state.put("end",d.endDate);
        state.put("cost",d.totalCost);state.put("carbon",d.totalCarbon);state.put("cover",d.imageUrl);
        state.put("activities",d.daysData!=null?d.daysData:d.activities);state.put("owner",d.userId);state.put("members",d.collaborators);
        return GSON.toJson(state);
    }

    static final class Poller {
        private static final long ACTIVE_MS=4500, IDLE_MS=20000, MAX_BACKOFF=60000;
        private final Activity host;
        private final Supplier<String> tripId,localRevision;
        private final BooleanSupplier safeToRefresh;
        private final Consumer<FullApiModels.ItineraryDetailResponse> update;
        private Runnable forbidden=()->{};
        private final Handler handler=new Handler(Looper.getMainLooper());
        private Call<?> pending;
        private boolean active,legacy,shared;
        private int failures;
        private String serverSeen="",serverSeenId="",seenRole,seenStatus,inviteTripId;
        private Long seenRevision,seenEpoch;
        Poller(Activity host,Supplier<String> tripId,Supplier<String> localRevision,
               BooleanSupplier safeToRefresh,Consumer<FullApiModels.ItineraryDetailResponse> update){
            this.host=host;this.tripId=tripId;this.localRevision=localRevision;this.safeToRefresh=safeToRefresh;this.update=update;
        }
        void onForbidden(Runnable action){forbidden=action;}
        void seen(FullApiModels.ItineraryDetailResponse detail){
            if(detail==null)return;
            if(!Objects.equals(serverSeenId,detail.id)){legacy=false;failures=0;}
            serverSeen=fingerprint(detail);serverSeenId=detail.id;
            seenRevision=detail.revision;seenEpoch=detail.collaborationEpoch;seenRole=detail.collaborationRole;seenStatus=detail.status;
            shared="editor".equals(seenRole)||"viewer".equals(seenRole)||Objects.equals(inviteTripId,detail.id);
            if(detail.collaborators!=null)for(var member:detail.collaborators)
                if(member!=null&&!"owner".equals(member.role)){shared=true;break;}
        }
        void inviteCreated(String id){inviteTripId=id;shared=true;if(active&&pending==null)schedule(ACTIVE_MS);}
        void start(){if(active)return;active=true;failures=0;schedule(1500);}
        void stop(){active=false;handler.removeCallbacks(tick);if(pending!=null){pending.cancel();pending=null;}}
        private long interval(){return legacy||!shared?IDLE_MS:ACTIVE_MS;}
        private void schedule(long delay){handler.removeCallbacks(tick);if(active)handler.postDelayed(tick,delay);}
        private void healthy(){failures=0;schedule(interval());}
        private void retry(){failures=Math.min(4,failures+1);schedule(Math.min(MAX_BACKOFF,Math.max(10000,interval()*(1L<<failures))));}
        private boolean relevant(String id,String version){
            return active&&!host.isFinishing()&&!host.isDestroyed()&&safeToRefresh.getAsBoolean()&&Objects.equals(id,tripId.get())&&Objects.equals(version,localRevision.get());
        }
        private void deny(){stop();forbidden.run();}
        private static Long number(com.google.gson.JsonObject row,String key){
            try{return row.has(key)&&!row.get(key).isJsonNull()?row.get(key).getAsLong():null;}catch(RuntimeException e){return null;}
        }
        private static String field(com.google.gson.JsonObject row,String field){
            try{return row.has(field)&&!row.get(field).isJsonNull()?row.get(field).getAsString():null;}catch(RuntimeException e){return null;}
        }
        private final Runnable tick=this::pollOnce;
        private void pollOnce(){
            if(!active||host.isFinishing()||host.isDestroyed())return;
            if(pending!=null||!safeToRefresh.getAsBoolean()){schedule(ACTIVE_MS);return;}
            String id=tripId.get();if(id==null||id.isBlank()){schedule(IDLE_MS);return;}
            if(!Objects.equals(serverSeenId,id)){legacy=false;seenRevision=null;seenEpoch=null;}
            String version=localRevision.get();
            if(legacy){detail(id,version);return;}
            Call<com.google.gson.JsonObject> probe=ApiClient.get(host).tripRevision(id);pending=probe;
            probe.enqueue(new Callback<>(){
                public void onResponse(Call<com.google.gson.JsonObject> c,Response<com.google.gson.JsonObject> r){
                    if(pending!=c)return;pending=null;
                    if(!relevant(id,version)){schedule(ACTIVE_MS);return;}
                    if(r.code()==401||r.code()==403){deny();return;}
                    // Old servers do not expose the endpoint; verify access via the actual detail.
                    if(r.code()==404||r.code()==405||r.code()==501){legacy=true;detail(id,version);return;}
                    if(!r.isSuccessful()||r.body()==null){retry();return;}
                    var row=r.body();Long revision=number(row,"revision"),epoch=number(row,"epoch");String memberRole=field(row,"role"),status=field(row,"status");
                    if(revision==null||epoch==null||memberRole==null){legacy=true;detail(id,version);return;}
                    if(!Objects.equals(serverSeenId,id)||!Objects.equals(seenRevision,revision)||!Objects.equals(seenEpoch,epoch)||!Objects.equals(seenRole,memberRole)||(status!=null&&!Objects.equals(seenStatus,status))){
                        detail(id,version);return;
                    }
                    healthy();
                }
                public void onFailure(Call<com.google.gson.JsonObject> c,Throwable e){if(pending==c){pending=null;retry();}}
            });
        }
        private void detail(String id,String version){
            Call<FullApiModels.ItineraryDetailResponse> call=ApiClient.get(host).getItineraryDetail(id);pending=call;
            call.enqueue(new Callback<>(){
                public void onResponse(Call<FullApiModels.ItineraryDetailResponse> c,Response<FullApiModels.ItineraryDetailResponse> r){
                    if(pending!=c)return;pending=null;
                    if(!relevant(id,version)){schedule(ACTIVE_MS);return;}
                    if(r.code()==401||r.code()==403||r.code()==404){deny();return;}
                    if(!r.isSuccessful()){retry();return;}
                    var body=r.body();if(body==null||body.userId==null||!Objects.equals(body.id,id)){retry();return;}
                    String fresh=fingerprint(body);
                    if(!Objects.equals(serverSeenId,id)||!Objects.equals(serverSeen,fresh))update.accept(body);
                    seen(body);healthy();
                }
                public void onFailure(Call<FullApiModels.ItineraryDetailResponse> c,Throwable e){if(pending==c){pending=null;retry();}}
            });
        }
    }
}