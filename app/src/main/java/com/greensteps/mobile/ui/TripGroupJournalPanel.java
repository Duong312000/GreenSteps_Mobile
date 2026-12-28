package com.greensteps.mobile.ui;

import android.graphics.Bitmap;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.text.InputFilter;
import android.view.View;
import android.widget.*;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.gson.*;
import com.greensteps.mobile.R;
import com.greensteps.mobile.data.local.SessionManager;
import com.greensteps.mobile.data.local.TripWorkspace;
import com.greensteps.mobile.data.local.TripGroupOutbox;
import com.greensteps.mobile.data.network.ApiClient;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;
import retrofit2.*;

/** Group album is authenticated live data, separate from the device-local private journal.
 * Only author-selected publication copies enter the network; no automatic retries, no disk cache of group album. */
final class TripGroupJournalPanel {
    private static final String KIND="journal";
    private static final ExecutorService WORKER=Executors.newSingleThreadExecutor();
    private final AppCompatActivity host;
    private final TripWorkspace workspace;
    private final JournalMediaStore media;
    private AlertDialog dialog;
    private Call<JsonObject> call;
    private int generation;
    private String role="";
    private Map<String,String> names=new HashMap<>();
    TripGroupJournalPanel(AppCompatActivity host,TripWorkspace workspace,JournalMediaStore media){this.host=host;this.workspace=workspace;this.media=media;}
    private String actor(){SessionManager s=new SessionManager(host);return s.isLoggedIn()?s.getUserId():"";}
    private boolean available(){return !workspace.local&&!actor().isBlank()&&workspace.isCurrent(host);}
    private boolean eligible(){if(!available()){toast("Hãy lưu chuyến đi vào tài khoản để mở album nhóm.");return false;}return true;}
    private boolean valid(int ticket){return ticket==generation&&!host.isFinishing()&&!host.isDestroyed()&&available();}
    private boolean editor(){return "editor".equals(role)||"owner".equals(role);}
    private int dp(float x){return Math.round(x*host.getResources().getDisplayMetrics().density);}
    private void toast(String s){if(!host.isFinishing()&&!host.isDestroyed())Toast.makeText(host,s,Toast.LENGTH_LONG).show();}
    private TextView text(String v,int size,boolean bold){
        TextView t=new TextView(host);t.setText(v);t.setTextSize(size);t.setTextColor(host.getColor(R.color.gs_text_primary));if(bold)t.setTypeface(t.getTypeface(),Typeface.BOLD);return t;
    }
    private MaterialButton button(String label,Runnable work){MaterialButton b=new MaterialButton(host,null,com.google.android.material.R.attr.materialButtonOutlinedStyle);b.setText(label);b.setAllCaps(false);b.setMinHeight(dp(48));b.setTextColor(host.getColor(R.color.gs_primary));b.setOnClickListener(v->work.run());return b;}
    private LinearLayout col(){LinearLayout l=new LinearLayout(host);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private void add(LinearLayout l,View v,int margin){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(margin);l.addView(v,p);}
    private LinearLayout page(){LinearLayout l=col();l.setPadding(dp(16),dp(10),dp(16),dp(12));return l;}
    private ScrollView scroll(LinearLayout l){ScrollView s=new ScrollView(host);s.addView(l);return s;}
    private void show(AlertDialog next){if(dialog!=null)dialog.dismiss();dialog=next;next.setOnCancelListener(d->close());next.show();}
    private void dismiss(){if(dialog!=null){AlertDialog old=dialog;dialog=null;old.dismiss();}}
    void close(){generation++;if(call!=null){call.cancel();call=null;}dismiss();role="";names.clear();}
    private int begin(){generation++;if(call!=null){call.cancel();call=null;}dismiss();return generation;}
    private void loading(String label){show(new MaterialAlertDialogBuilder(host).setTitle("Album nhóm").setMessage(label).setNegativeButton("Đóng",(d,w)->close()).create());}
    private static String str(JsonObject o,String key){try{JsonElement v=o.get(key);return v!=null&&v.isJsonPrimitive()&&v.getAsJsonPrimitive().isString()?v.getAsString():"";}catch(RuntimeException e){return "";}}
    private static long number(JsonObject o,String key,long fallback){try{JsonElement v=o.get(key);return v!=null&&v.isJsonPrimitive()&&v.getAsJsonPrimitive().isNumber()?v.getAsLong():fallback;}catch(RuntimeException e){return fallback;}}
    private static JsonObject obj(JsonObject o,String key){JsonElement e=o.get(key);return e!=null&&e.isJsonObject()?e.getAsJsonObject():new JsonObject();}
    private static JsonArray arr(JsonObject o,String key){JsonElement e=o.get(key);return e!=null&&e.isJsonArray()?e.getAsJsonArray():new JsonArray();}
    private static boolean trueValue(JsonObject o,String key){try{return o.has(key)&&o.get(key).isJsonPrimitive()&&o.get(key).getAsJsonPrimitive().isBoolean()&&o.get(key).getAsBoolean();}catch(RuntimeException e){return false;}}
    private static String excerpt(String text,int limit){return text.length()<=limit?text:text.substring(0,limit)+"…";}
    private void request(Call<JsonObject> request,String label,Consumer<JsonObject> success,Consumer<Integer> failure){
        int ticket=begin();loading(label);call=request;
        request.enqueue(new Callback<JsonObject>(){
            @Override public void onResponse(Call<JsonObject> c,Response<JsonObject> response){
                if(!valid(ticket))return;call=null;dismiss();
                JsonObject result=response.body();
                if(response.isSuccessful()&&result!=null&&trueValue(result,"success"))success.accept(result);else failure.accept(response.code());
            }
            @Override public void onFailure(Call<JsonObject> c,Throwable error){if(!valid(ticket))return;call=null;dismiss();failure.accept(0);}
        });
    }
    private void fetchList(Consumer<JsonObject> result){
        request(ApiClient.get(host).groupList(workspace.id,KIND),"Đang lấy album mới nhất…",r->{
            role=str(r,"role");names=new HashMap<>();
            for(JsonElement e:arr(r,"members"))if(e.isJsonObject()){JsonObject member=e.getAsJsonObject();String id=str(member,"id"),name=str(member,"fullname");if(name.isBlank())name=str(member,"username");if(!id.isBlank())names.put(id,name.isBlank()?"Thành viên":name);}
            result.accept(r);
        },code->{role="";names.clear();toast(code==401||code==403||code==404?"Không có quyền xem album nhóm.":"Không lấy được album nhóm. Kiểm tra mạng và thử lại.");});
    }
    void open(){if(eligible())fetchList(this::showAlbum);}
    private TripGroupOutbox.State pending(){return TripGroupOutbox.read(workspace,KIND);}
    private boolean pendingBlocked(){
        TripGroupOutbox.State p=pending();boolean bad=p.unreadable||p.operation!=null;
        if(bad){toast("Còn một yêu cầu chia sẻ chưa xác nhận. Mở album để kiểm tra.");open();}return bad;
    }
    private void showAlbum(JsonObject result){
        LinearLayout layout=page();
        add(layout,text("Album chuyến đi chung",17,true),0);
        add(layout,text("Chỉ các kỷ niệm được chủ ảnh chọn chia sẻ. Thành viên hiện tại xem được; nhật ký riêng không tự xuất hiện ở đây.",12,false),4);
        add(layout,text(editor()?"Bạn có quyền đăng, chỉnh sửa và thu hồi kỷ niệm của chính mình.":"Bạn đang có quyền xem album.",13,false),6);
        TripGroupOutbox.State p=pending();boolean corrupt=p.unreadable;
        if(p.operation!=null||corrupt){
            add(layout,text("Có yêu cầu trước chưa nhận xác nhận. Tải lại album hoặc thử lại cùng yêu cầu để không tạo bản trùng.",13,true),12);
            if(p.operation!=null&&editor())add(layout,button("Thử lại yêu cầu đã chờ",()->send(p.operation)),4);
            if(p.operation!=null)add(layout,button("Bỏ yêu cầu đang chờ",()->new MaterialAlertDialogBuilder(host).setTitle("Bỏ bản chờ?").setMessage("Nếu yêu cầu trước đã đến máy chủ, kỷ niệm có thể vẫn còn trong album. Kiểm tra danh sách để thu hồi nếu cần. Không gửi thêm yêu cầu khi bỏ bản chờ.").setNegativeButton("Hủy",null).setPositiveButton("Bỏ",(d,w)->{if(TripGroupOutbox.clear(workspace,KIND,str(p.operation,"opId")))open();else toast("Chưa bỏ được bản chờ.");}).show()),4);
        }
        List<JsonObject> posts=new ArrayList<>();for(JsonElement e:arr(result,"items"))if(e.isJsonObject()&&!trueValue(e.getAsJsonObject(),"deleted"))posts.add(e.getAsJsonObject());
        posts.sort(Comparator.comparing((JsonObject o)->str(obj(o,"payload"),"date")).reversed());
        if(posts.isEmpty())add(layout,text("Chưa có kỷ niệm chung. Mở một kỷ niệm riêng và chọn Chia sẻ nhóm để đăng.",14,false),16);
        for(JsonObject item:posts){
            JsonObject pld=obj(item,"payload");String id=str(item,"id");
            if(id.isBlank())continue;
            LinearLayout card=col();card.setBackgroundResource(R.drawable.gs_paper);card.setPadding(dp(12),dp(10),dp(12),dp(8));
            add(card,text(str(pld,"date")+" · "+name(item)+(actor().equals(str(item,"authorId"))?" (bạn)":""),12,false),0);
            String title=str(pld,"title");if(!title.isBlank())add(card,text(title,16,true),4);
            String body=str(pld,"body");if(!body.isBlank()){TextView v=text(excerpt(body,180),14,false);v.setMaxLines(3);add(card,v,4);}
            String stop=str(pld,"stopName");if(!stop.isBlank())add(card,text(stop,12,false),2);
            add(card,text(number(pld,"imageCount",0)+" ảnh được chia sẻ",12,false),3);add(card,button("Xem kỷ niệm",()->detail(id)),4);add(layout,card,10);
        }
        show(new MaterialAlertDialogBuilder(host).setTitle("Album nhóm").setView(scroll(layout)).setNeutralButton("Làm mới",(d,w)->open()).setNegativeButton("Về nhật ký",(d,w)->close()).create());
    }
    private String name(JsonObject item){String id=str(item,"authorId");return names.getOrDefault(id,"Thành viên");}
    void share(TripJournal.Entry privateEntry){
        if(!eligible()||privateEntry==null||privateEntry.deletedAt>0||pendingBlocked())return;
        TripJournal.Entry entry=TripJournal.copy(privateEntry);
        fetchList(result->{if(!editor()){toast("Bạn chỉ có quyền xem album nhóm.");open();return;}choose(entry);});
    }
    private void choose(TripJournal.Entry e){
        ArrayList<String> labels=new ArrayList<>(),keys=new ArrayList<>();
        selectField(labels,keys,"title","Tiêu đề",e.title);selectField(labels,keys,"body","Nội dung",e.body);selectField(labels,keys,"mood","Cảm xúc",e.mood);selectField(labels,keys,"stopName","Điểm đến",e.stopName);
        for(int i=0;i<e.media.size();i++){labels.add("Ảnh "+(i+1));keys.add("image:"+e.media.get(i).id);}
        if(labels.isEmpty()){toast("Kỷ niệm không có nội dung để chia sẻ.");return;}
        boolean[] checked=new boolean[labels.size()]; // No field or image preselected.
        AlertDialog pick=new MaterialAlertDialogBuilder(host).setTitle("Chọn các phần được chia sẻ").setMultiChoiceItems(labels.toArray(new String[0]),checked,(d,i,on)->checked[i]=on)
            .setNegativeButton("Hủy",(d,w)->close()).setPositiveButton("Xem lại",null).create();
        show(pick);pick.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            JsonObject p=new JsonObject();p.addProperty("date",e.date);ArrayList<String> photos=new ArrayList<>();int chosen=0;
            for(int i=0;i<keys.size();i++)if(checked[i]){chosen++;String k=keys.get(i);
                if(k.startsWith("image:"))photos.add(k.substring(6));else switch(k){case "title":p.addProperty(k,e.title);break;case "body":p.addProperty(k,e.body);break;case "mood":p.addProperty(k,e.mood);break;case "stopName":p.addProperty(k,e.stopName);break;}
            }
            if(chosen==0){toast("Hãy chọn ít nhất một phần nội dung hoặc một ảnh.");return;}
            if(photos.size()>3){toast("Chỉ chia sẻ tối đa 3 ảnh mỗi kỷ niệm.");return;}
            confirmShare(p,photos);
        });
    }
    private void selectField(List<String> labels,List<String> keys,String key,String label,String value){if(value!=null&&!value.isBlank()){labels.add(label+": "+excerpt(value,90));keys.add(key);}}
    private void confirmShare(JsonObject p,ArrayList<String> chosen){
        String summary="Ngày "+str(p,"date")+" sẽ được chia sẻ.";
        for(String k:new String[]{"title","body","mood","stopName"})if(p.has(k))summary+="\n\n"+str(p,k);
        summary+="\n\n"+chosen.size()+" ảnh đã chọn. Mọi thành viên hiện tại của chuyến đi có thể xem. Ảnh riêng chưa chọn và nhật ký gốc không được tải lên. Thu hồi ngăn truy cập thêm trong app, không xóa bản sao người khác đã lưu.";
        show(new MaterialAlertDialogBuilder(host).setTitle("Xác nhận chia sẻ với nhóm").setMessage(summary).setNegativeButton("Hủy",(d,w)->close()).setPositiveButton("Chia sẻ nhóm",(d,w)->prepare(p,chosen)).create());
    }
    private void prepare(JsonObject selected,ArrayList<String> photos){
        if(!available()||!editor()||pendingBlocked())return;
        int ticket=begin();loading("Đang tối ưu ảnh đã chọn; ảnh gốc không thay đổi…");
        WORKER.execute(()->{
            JsonArray images=new JsonArray();String error=null;
            try{
                for(String id:photos){if(!workspace.isCurrent(host))throw new IOException("Phiên đăng nhập thay đổi.");images.add(GroupJournalMedia.prepare(media.image(id)));}
            }catch(IOException|RuntimeException ex){error=ex instanceof IOException?ex.getMessage():"Không thể chuẩn bị ảnh.";}
            final String problem=error;
            host.runOnUiThread(()->{
                if(!valid(ticket))return;dismiss();
                if(problem!=null){toast(problem+" Chưa chia sẻ kỷ niệm.");return;}
                selected.add("images",images);stageAndSend("create",UUID.randomUUID().toString(),0,selected);
            });
        });
    }
    private void stageAndSend(String action,String id,long revision,JsonObject payload){
        if(!available()||!editor()||pendingBlocked())return;
        JsonObject op=new JsonObject();op.addProperty("opId",UUID.randomUUID().toString());op.addProperty("id",id);op.addProperty("baseRevision",revision);op.addProperty("action",action);op.add("payload",payload);
        if(!TripGroupOutbox.stage(workspace,KIND,op)){toast("Không lưu được yêu cầu trên máy. Chưa gửi lên nhóm.");return;}
        send(op);
    }
    private void send(JsonObject operation){
        if(!available()||!editor()){toast("Bạn không còn quyền chỉnh sửa album.");return;}
        TripGroupOutbox.State saved=pending();if(saved.unreadable||saved.operation==null||!saved.operation.equals(operation)){toast("Bản chờ không khớp; chưa gửi.");return;}
        String opId=str(operation,"opId"),action=str(operation,"action");
        request(ApiClient.get(host).groupOp(workspace.id,KIND,operation.deepCopy()),"Đang lưu thay đổi đã xác nhận…",result->{
            boolean cleared=TripGroupOutbox.clear(workspace,KIND,opId);
            toast((action.equals("delete")?"Đã thu hồi kỷ niệm nhóm.":"Đã lưu bản chia sẻ nhóm.")+(cleared?"":" Bản chờ còn trên máy; thử lại cùng mã không tạo bản trùng."));
            open();
        },code->{
            if(code==400||code==403||code==404||code==409||code==413){
                TripGroupOutbox.clear(workspace,KIND,opId);
                toast(code==409?"Kỷ niệm đã thay đổi hoặc album đạt giới hạn. Tải lại để chọn lại.":code==403||code==404?"Bạn không có quyền sửa kỷ niệm này.":"Nội dung hoặc ảnh không hợp lệ; chưa lưu vào nhóm.");
                open();
            }else{toast("Chưa nhận được xác nhận. Yêu cầu được giữ trên máy; hãy thử lại từ album, không gửi bản mới.");}
        });
    }
    private void detail(String id){
        if(!eligible())return;request(ApiClient.get(host).groupDetail(workspace.id,KIND,id),"Đang mở kỷ niệm và ảnh…",r->{
            JsonObject item=obj(r,"item");
            if(!id.equals(str(item,"id"))||trueValue(item,"deleted")){toast("Kỷ niệm không còn trong album.");open();return;}
            decode(item);
        },code->{toast(code==403||code==404?"Không còn quyền mở kỷ niệm này.":"Không tải được kỷ niệm.");open();});
    }
    private void decode(JsonObject item){
        JsonArray raw=arr(obj(item,"payload"),"images");
        if(raw.size()>3){toast("Dữ liệu ảnh không hợp lệ.");open();return;}
        int ticket=begin();loading("Đang mở ảnh được chia sẻ…");
        WORKER.execute(()->{
            ArrayList<Bitmap> bitmaps=new ArrayList<>();boolean failed=false;
            for(JsonElement e:raw)try{if(!e.isJsonPrimitive()||!e.getAsJsonPrimitive().isString())throw new IOException();bitmaps.add(GroupJournalMedia.decode(e.getAsString()));}catch(IOException|RuntimeException err){failed=true;}
            final boolean incomplete=failed;
            host.runOnUiThread(()->{
                if(!valid(ticket)){for(Bitmap b:bitmaps)b.recycle();return;}
                dismiss();showDetail(item,bitmaps,incomplete);
            });
        });
    }
    private void showDetail(JsonObject item,ArrayList<Bitmap> bitmaps,boolean incomplete){
        JsonObject p=obj(item,"payload");LinearLayout layout=page();
        add(layout,text(str(p,"date")+" · "+name(item),13,false),0);
        if(!str(p,"title").isBlank())add(layout,text(str(p,"title"),20,true),6);
        if(!str(p,"body").isBlank())add(layout,text(str(p,"body"),16,false),8);
        if(!str(p,"mood").isBlank())add(layout,text("Cảm xúc: "+str(p,"mood"),13,false),4);
        if(!str(p,"stopName").isBlank())add(layout,text("Điểm đến: "+str(p,"stopName"),13,false),4);
        ArrayList<ImageView> displayed=new ArrayList<>();
        for(Bitmap bitmap:bitmaps){
            ImageView image=new ImageView(host);image.setAdjustViewBounds(true);image.setScaleType(ImageView.ScaleType.FIT_CENTER);image.setContentDescription("Ảnh kỷ niệm được chia sẻ");image.setImageBitmap(bitmap);displayed.add(image);add(layout,image,8);
        }
        if(incomplete)add(layout,text("Một số ảnh không mở được. Thử tải lại từ album.",13,false),8);
        add(layout,text("Bản chia sẻ nhóm · không phải nhật ký gốc. Dữ liệu album không được lưu ngoại tuyến.",12,false),10);
        boolean own=actor().equals(str(item,"authorId"));
        if(own&&editor()){
            add(layout,button("Sửa bản chia sẻ",()->{if(!pendingBlocked())edit(item);}),10);
            add(layout,button("Thu hồi kỷ niệm nhóm",()->{if(!pendingBlocked())revoke(item);}),4);
        }
        AlertDialog detail=new MaterialAlertDialogBuilder(host).setTitle("Kỷ niệm nhóm").setView(scroll(layout)).setNegativeButton("Về album",(d,w)->open()).create();
        detail.setOnDismissListener(d->{for(ImageView image:displayed)image.setImageDrawable(null);for(Bitmap b:bitmaps)if(!b.isRecycled())b.recycle();});
        show(detail);
    }
    private EditText input(String hint,String initial,int limit,boolean multiline){
        EditText e=new EditText(host);e.setHint(hint);e.setText(initial);e.setTextColor(host.getColor(R.color.gs_text_primary));e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(limit)});
        if(multiline){e.setMinLines(3);e.setGravity(android.view.Gravity.TOP|android.view.Gravity.START);e.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);}else e.setSingleLine(true);
        return e;
    }
    private void edit(JsonObject item){
        if(!editor()||!actor().equals(str(item,"authorId")))return;
        JsonObject old=obj(item,"payload");
        LinearLayout layout=page();add(layout,text("Chỉ thay đổi bản chia sẻ nhóm, không thay đổi nhật ký riêng trên thiết bị.",13,false),0);
        EditText date=input("Ngày yyyy-MM-dd",str(old,"date"),10,false),title=input("Tiêu đề",str(old,"title"),100,false),body=input("Nội dung",str(old,"body"),4000,true),mood=input("Cảm xúc",str(old,"mood"),50,false),stop=input("Điểm đến",str(old,"stopName"),180,false);
        add(layout,text("Ngày yyyy-MM-dd",13,true),6);add(layout,date,0);add(layout,title,4);add(layout,body,4);add(layout,mood,4);add(layout,stop,4);
        JsonArray oldImages=arr(old,"images");ArrayList<CheckBox> boxes=new ArrayList<>();
        if(oldImages.size()>0)add(layout,text("Bỏ tích ảnh nếu không muốn tiếp tục chia sẻ. Không thêm ảnh từ nhật ký riêng khi sửa.",13,false),8);
        for(int i=0;i<oldImages.size()&&i<3;i++){CheckBox c=new CheckBox(host);c.setText("Giữ ảnh "+(i+1));c.setChecked(true);boxes.add(c);add(layout,c,0);}
        AlertDialog editorDialog=new MaterialAlertDialogBuilder(host).setTitle("Sửa bản đã chia sẻ").setView(scroll(layout)).setNegativeButton("Hủy",(d,w)->open()).setPositiveButton("Xác nhận",null).create();
        show(editorDialog);editorDialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String d=date.getText().toString().trim(),t=title.getText().toString().trim(),b=body.getText().toString().trim(),m=mood.getText().toString().trim(),s=stop.getText().toString().trim();
            if(!TripJournal.date(d)){toast("Ngày không hợp lệ.");return;}
            JsonArray images=new JsonArray();for(int i=0;i<boxes.size();i++)if(boxes.get(i).isChecked())images.add(oldImages.get(i));
            if(t.isEmpty()&&b.isEmpty()&&m.isEmpty()&&s.isEmpty()&&images.size()==0){toast("Cần nội dung hoặc ảnh; nếu muốn xóa hãy dùng Thu hồi.");return;}
            JsonObject p=new JsonObject();p.addProperty("date",d);p.addProperty("title",t);p.addProperty("body",b);p.addProperty("mood",m);p.addProperty("stopName",s);p.add("images",images);
            show(new MaterialAlertDialogBuilder(host).setTitle("Lưu bản chia sẻ mới?").setMessage("Thành viên hiện tại sẽ thấy nội dung vừa sửa và "+images.size()+" ảnh được giữ. Nhật ký riêng không thay đổi.").setNegativeButton("Hủy",(di,w)->open()).setPositiveButton("Lưu nhóm",(di,w)->stageAndSend("update",str(item,"id"),number(item,"revision",-1),p)).create());
        });
    }
    private void revoke(JsonObject item){
        if(!editor()||!actor().equals(str(item,"authorId")))return;
        show(new MaterialAlertDialogBuilder(host).setTitle("Thu hồi kỷ niệm này?").setMessage("Nội dung và ảnh chia sẻ sẽ không còn xem được trong album nhóm. Bản riêng trên máy không bị xóa. Không thể thu hồi các bản sao người khác đã lưu trước đó.").setNegativeButton("Hủy",(d,w)->open()).setPositiveButton("Thu hồi",(d,w)->stageAndSend("delete",str(item,"id"),number(item,"revision",-1),new JsonObject())).create());
    }
}
