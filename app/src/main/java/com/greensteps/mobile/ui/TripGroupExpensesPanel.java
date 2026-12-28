package com.greensteps.mobile.ui;

import android.text.InputType;
import android.view.View;
import android.widget.*;
import androidx.appcompat.app.AlertDialog;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.greensteps.mobile.data.local.TripWorkspace;
import com.greensteps.mobile.data.local.TripGroupOutbox;
import com.greensteps.mobile.data.local.SessionManager;
import com.greensteps.mobile.data.network.ApiClient;
import com.greensteps.mobile.domain.TripExpenseLedger;
import com.google.gson.*;
import java.util.*;
import retrofit2.*;

/** Explicit shared ledger; never reads or uploads the private ledger or receipts. */
final class TripGroupExpensesPanel {
    private final TripExpensesActivity activity;
    private final TripWorkspace trip;
    private final String actor;
    private AlertDialog dialog;
    private LinearLayout body;
    private JsonArray members=new JsonArray(),items=new JsonArray();
    private String role="",message="";
    private boolean busy,loaded,outboxUnreadable;
    private JsonObject pending;
    TripGroupExpensesPanel(TripExpensesActivity activity,TripWorkspace trip){
        this.activity=activity;this.trip=trip;actor=new SessionManager(activity).getUserId();
    }
    private boolean current(){return !activity.isFinishing()&&!activity.isDestroyed()&&trip.isCurrent(activity)&&actor.equals(new SessionManager(activity).getUserId())&&dialog!=null&&dialog.isShowing();}
    void show(){
        if(trip.local)return;
        loadOutbox();
        ScrollView scroll=new ScrollView(activity);body=new LinearLayout(activity);body.setOrientation(LinearLayout.VERTICAL);body.setPadding(dp(18),dp(8),dp(18),dp(12));scroll.addView(body);
        dialog=new MaterialAlertDialogBuilder(activity).setTitle("Sổ chi chung trực tuyến").setView(scroll).setNegativeButton("Đóng",null).create();
        dialog.setOnDismissListener(d->{members=new JsonArray();items=new JsonArray();});dialog.setCancelable(false);dialog.show();dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener(v->{if(busy){message="Đang gửi hoặc tải, vui lòng chờ.";render();return;}if(pending!=null)new MaterialAlertDialogBuilder(activity).setTitle("Chưa xác định kết quả").setMessage("Bạn có thể đóng bảng. Khi mở lại, thử gửi lại cùng mã hoặc kiểm tra sổ trước khi tạo thêm khoản.").setNegativeButton("Ở lại",null).setPositiveButton("Đóng",(d,w)->dialog.dismiss()).show();else dialog.dismiss();});refresh();
    }
    private int dp(int n){return Math.round(n*activity.getResources().getDisplayMetrics().density);}
    private void text(LinearLayout l,String s){TextView t=new TextView(activity);t.setText(s);t.setPadding(0,dp(5),0,dp(5));l.addView(t);}
    private void button(LinearLayout l,String s,Runnable r,boolean enabled){Button b=new Button(activity);b.setText(s);b.setAllCaps(false);b.setEnabled(enabled);b.setOnClickListener(v->r.run());l.addView(b);}
    private void line(String s){text(body,s);}
    private static String str(JsonObject o,String k){try{return o.get(k).getAsString();}catch(Exception e){return "";}}
    private static long num(JsonObject o,String k){try{return o.get(k).getAsLong();}catch(Exception e){return 0;}}
    private static JsonArray arr(JsonObject o,String k){try{JsonArray a=o.getAsJsonArray(k);return a==null?new JsonArray():a;}catch(Exception e){return new JsonArray();}}
    private static String money(long n){return java.text.NumberFormat.getIntegerInstance(new Locale("vi","VN")).format(n)+" đ";}
    private String name(String id){for(JsonElement elem:members){JsonObject m=elem.getAsJsonObject();if(id.equals(str(m,"id")))return str(m,"fullname");}return "Thành viên cũ";}
    private boolean edit(){return "owner".equals(role)||"editor".equals(role);}
        private void loadOutbox(){
        TripGroupOutbox.State state=TripGroupOutbox.read(trip,"expense");
        pending=state.operation;outboxUnreadable=state.unreadable;
    }
    private boolean clearPending(){
        if(pending==null)return true;
        if(!TripGroupOutbox.clear(trip,"expense",str(pending,"opId"))){message="Không thể xóa thao tác chờ trên thiết bị. Thử lại cùng mã.";return false;}
        pending=null;return true;
    }
    private void discard(){
        new MaterialAlertDialogBuilder(activity).setTitle("Bỏ thao tác chờ trên thiết bị?").setMessage("Máy chủ có thể đã lưu thao tác này. Bỏ bản gửi chờ không hoàn tác dữ liệu trên máy chủ. Hãy kiểm tra sổ trước khi tạo khoản mới.").setNegativeButton("Giữ lại",null).setPositiveButton("Bỏ bản chờ",(d,w)->{if(clearPending())refresh();else render();}).show();
    }
    private void render(){
        if(!current())return;
        body.removeAllViews();line("Chỉ thành viên chuyến đi có quyền mới xem được. Sổ riêng, hóa đơn ảnh và ghi chú riêng không được tải lên. Đây là ghi nhận giữa thành viên, không chuyển tiền.");
        if(!message.isEmpty())line(message);
        if(outboxUnreadable){line("Không đọc được thao tác chờ. Tạm khóa tạo khoản mới để tránh gửi trùng.");button(body,"Đọc lại",()->{loadOutbox();refresh();},!busy);return;}
        if(pending!=null){button(body,"Thử gửi lại cùng mã thao tác",()->post(pending),!busy);button(body,"Kiểm tra lại dữ liệu máy chủ",this::refresh,!busy);button(body,"Bỏ bản chờ trên thiết bị",this::discard,!busy);if(loaded)line("Nếu thao tác cũ đã được lưu, không tạo khoản mới trùng. Thử lại dùng chính mã cũ.");}
        button(body,"Làm mới",this::refresh,!busy);
        if(!loaded||busy)return;
        if(pending==null&&edit()){button(body,"+ Khoản chi chung",()->expense(null),true);button(body,"Ghi nhận đã trả tiền cho thành viên",this::settlement,true);}
        Map<String,Long> net=new LinkedHashMap<>();long total=0;boolean locked=false;Map<String,Long> refunds=new HashMap<>();
        for(JsonElement e:items){JsonObject r=e.getAsJsonObject(),p=r.getAsJsonObject("payload");if("expense".equals(str(p,"type"))){long amount=num(p,"amount");total+=amount;add(net,str(p,"payerId"),amount);for(JsonElement s:arr(p,"shares"))add(net,str(s.getAsJsonObject(),"memberId"),-num(s.getAsJsonObject(),"amount"));}else if("refund".equals(str(p,"type"))){long amount=num(p,"amount");total-=amount;add(refunds,str(p,"expenseId"),amount);add(net,str(p,"payerId"),-amount);for(JsonElement s:arr(p,"shares"))add(net,str(s.getAsJsonObject(),"memberId"),num(s.getAsJsonObject(),"amount"));}else if("confirmed".equals(str(p,"status"))){locked=true;add(net,str(p,"fromId"),num(p,"amount"));add(net,str(p,"toId"),-num(p,"amount"));}}
        line("Tổng thực chi chung: "+money(total));for(Map.Entry<String,Long> entry:net.entrySet())line(name(entry.getKey())+": "+(entry.getValue()<0?"cần trả "+money(-entry.getValue()):entry.getValue()>0?"cần nhận "+money(entry.getValue()):"đã cân bằng"));
        if(locked)line("Đã có khoản hoàn trả xác nhận: sổ cũ khóa sửa/xóa để bảo toàn đối soát.");
        for(JsonElement e:items){JsonObject r=e.getAsJsonObject(),p=r.getAsJsonObject("payload");if("expense".equals(str(p,"type"))){line(str(p,"title")+" • "+money(num(p,"amount"))+" • "+str(p,"date")+"\nNgười trả: "+name(str(p,"payerId")));for(JsonElement s:arr(p,"shares")){JsonObject x=s.getAsJsonObject();line("   "+name(str(x,"memberId"))+" • "+money(num(x,"amount")));}long returned=refunds.getOrDefault(str(r,"id"),0L);if(returned>0)line("Đã hoàn: "+money(returned)+" • Chi ròng: "+money(num(p,"amount")-returned));if(pending==null&&edit()&&actor.equals(str(r,"authorId"))&&returned<num(p,"amount"))button(body,"Ghi khoản hoàn tiền đã nhận",()->refund(r,returned),true);if(pending==null&&!locked&&returned==0&&edit()&&actor.equals(str(r,"authorId"))){button(body,"Sửa khoản chi",()->expense(r),true);button(body,"Xóa khoản chi",()->new MaterialAlertDialogBuilder(activity).setTitle("Xóa khoản chi chung?").setMessage("Thay đổi sẽ hiện trên sổ của cả nhóm.").setNegativeButton("Hủy",null).setPositiveButton("Xóa",(d,w)->submit("delete",r,new JsonObject())).show(),true);}}
        else if("refund".equals(str(p,"type"))){String title="Khoản chi";for(JsonElement x:items){JsonObject q=x.getAsJsonObject();if(str(q,"id").equals(str(p,"expenseId")))title=str(q.getAsJsonObject("payload"),"title");}line("Hoàn tiền đã ghi nhận: "+title+" • "+money(num(p,"amount"))+" • "+str(p,"date"));line("Phân bổ giảm chi theo phần còn lại; không chuyển tiền. Bản ghi lịch sử không sửa/xóa.");}
        else if("settlement".equals(str(p,"type"))){String status=str(p,"status");line(name(str(p,"fromId"))+" → "+name(str(p,"toId"))+" • "+money(num(p,"amount"))+" • "+("confirmed".equals(status)?"Đã xác nhận":"rejected".equals(status)?"Đã từ chối":"Chờ xác nhận"));if(pending==null&&"pending".equals(status)&&actor.equals(str(p,"toId"))){button(body,"Xác nhận đã nhận tiền",()->new MaterialAlertDialogBuilder(activity).setTitle("Bạn đã thực sự nhận tiền?").setMessage("Chỉ xác nhận sau khi kiểm tra khoản tiền thực nhận bên ngoài ứng dụng.").setNegativeButton("Hủy",null).setPositiveButton("Đã nhận",(d,w)->submit("confirm",r,new JsonObject())).show(),true);button(body,"Từ chối",()->submit("reject",r,new JsonObject()),true);}}}
        if(items.size()==0)line("Chưa có khoản chi chung.");
    }
    private static void add(Map<String,Long> net,String id,long n){net.put(id,net.getOrDefault(id,0L)+n);}
    private void refresh(){
        if(busy||!current())return;busy=true;loaded=false;members=new JsonArray();items=new JsonArray();message="Đang tải dữ liệu nhóm…";render();
        ApiClient.get(activity).groupList(trip.id,"expense").enqueue(new Callback<JsonObject>(){
            public void onResponse(Call<JsonObject> c,Response<JsonObject> r){if(!current())return;busy=false;if(r.isSuccessful()&&r.body()!=null){JsonObject x=r.body();role=str(x,"role");members=arr(x,"members");items=arr(x,"items");loaded=true;message="Dữ liệu vừa tải từ máy chủ.";}else{message=(r.code()==403||r.code()==401)?"Bạn không còn quyền truy cập sổ chung.":"Không tải được sổ chung. Thử lại.";}render();}
            public void onFailure(Call<JsonObject> c,Throwable t){if(!current())return;busy=false;message="Không có kết nối. Sổ riêng vẫn dùng bình thường.";render();}
        });
    }
    private void submit(String action,JsonObject r,JsonObject payload){
        if(!current()||busy||pending!=null||outboxUnreadable)return;JsonObject op=new JsonObject();op.addProperty("opId",UUID.randomUUID().toString());op.addProperty("id",r==null?UUID.randomUUID().toString():str(r,"id"));op.addProperty("baseRevision",r==null?0:num(r,"revision"));op.addProperty("action",action);op.add("payload",payload);if(!TripGroupOutbox.stage(trip,"expense",op)){loadOutbox();message="Chưa lưu được thao tác chờ trên máy. Không gửi lên máy chủ.";render();return;}pending=op;post(op);
    }
    private void post(JsonObject op){
        if(!current()||busy||outboxUnreadable||pending==null||!str(pending,"opId").equals(str(op,"opId")))return;busy=true;message="Đang gửi…";render();
        ApiClient.get(activity).groupOp(trip.id,"expense",op).enqueue(new Callback<JsonObject>(){
            public void onResponse(Call<JsonObject> c,Response<JsonObject> r){if(!current())return;busy=false;if(r.isSuccessful()&&r.body()!=null&&"true".equals(str(r.body(),"success"))){if(clearPending())refresh();else render();return;}if(r.code()==403||r.code()==409||r.code()==400||r.code()==401){if(r.code()==400)clearPending();loaded=false;members=new JsonArray();items=new JsonArray();message=(r.code()==403||r.code()==401)?"Bạn không còn quyền thực hiện.":r.code()==409?"Dữ liệu đã đổi hoặc khoản chi đang khóa. Làm mới trước khi thử lại.":"Nội dung không hợp lệ. Làm mới để xem lại.";render();}else{message="Chưa xác định kết quả. Thử gửi lại cùng mã, không tạo bản ghi trùng.";render();}}
            public void onFailure(Call<JsonObject> c,Throwable t){if(!current())return;busy=false;message="Mất kết nối, chưa xác định kết quả. Thử lại cùng mã hoặc kiểm tra trên máy chủ.";render();}
        });
    }
    private LinearLayout form(){LinearLayout l=new LinearLayout(activity);l.setOrientation(LinearLayout.VERTICAL);l.setPadding(dp(18),dp(6),dp(18),dp(6));return l;}
    private EditText input(LinearLayout l,String hint,String set,int type){EditText x=new EditText(activity);x.setHint(hint);x.setText(set);x.setInputType(type);l.addView(x);return x;}
    private Spinner people(LinearLayout l,List<String> ids,String selected){Spinner x=new Spinner(activity);List<String> names=new ArrayList<>();for(String id:ids)names.add(name(id));x.setAdapter(new ArrayAdapter<>(activity,android.R.layout.simple_spinner_dropdown_item,names));x.setSelection(Math.max(0,ids.indexOf(selected)));l.addView(x);return x;}
    private List<String> people(){List<String> ids=new ArrayList<>();for(JsonElement e:members)ids.add(str(e.getAsJsonObject(),"id"));return ids;}
    private ScrollView wrap(LinearLayout l){ScrollView s=new ScrollView(activity);s.addView(l);return s;}
    private long readAmount(EditText x){try{String raw=x.getText().toString().trim();if(!raw.matches("[0-9]{1,13}"))return -1;long n=Long.parseLong(raw);return n>0&&n<=1000000000000L?n:-1;}catch(Exception e){return -1;}}
    private void expense(JsonObject r){
        if(!current()||!edit()||busy)return;JsonObject old=r==null?new JsonObject():r.getAsJsonObject("payload");List<String> ids=people();if(ids.isEmpty())return;
        LinearLayout l=form();EditText title=input(l,"Tên khoản chi",str(old,"title"),InputType.TYPE_CLASS_TEXT);EditText amount=input(l,"Đồng (VND)",r==null?"":Long.toString(num(old,"amount")),InputType.TYPE_CLASS_NUMBER);EditText date=input(l,"Ngày yyyy-MM-dd",r==null?TripExpenseLedger.today():str(old,"date"),InputType.TYPE_CLASS_TEXT);
        text(l,"Người trả");Spinner payer=people(l,ids,r==null?actor:str(old,"payerId"));text(l,"Chọn người chịu chi phí. Chia đều hoặc số tiền cố định.");
        Spinner split=new Spinner(activity);split.setAdapter(new ArrayAdapter<>(activity,android.R.layout.simple_spinner_dropdown_item,Arrays.asList("Chia đều","Số tiền cố định","Theo tỷ lệ")));split.setSelection(r==null?0:1);l.addView(split);
        Map<String,Long> previous=new HashMap<>();for(JsonElement e:arr(old,"shares")){JsonObject s=e.getAsJsonObject();previous.put(str(s,"memberId"),num(s,"amount"));}
        List<CheckBox> selected=new ArrayList<>();List<EditText> shareInputs=new ArrayList<>();for(String id:ids){CheckBox box=new CheckBox(activity);box.setText(name(id));box.setChecked(r==null||previous.containsKey(id));l.addView(box);selected.add(box);EditText value=input(l,"Số tiền của "+name(id),Long.toString(previous.getOrDefault(id,0L)),InputType.TYPE_CLASS_NUMBER);value.setVisibility(split.getSelectedItemPosition()!=0?View.VISIBLE:View.GONE);shareInputs.add(value);}
        split.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onItemSelected(AdapterView<?> a,View v,int position,long id){for(EditText x:shareInputs){x.setVisibility(position==0?View.GONE:View.VISIBLE);x.setHint(position==2?"Tỷ trọng (ví dụ 2)":"Số tiền VND");}}public void onNothingSelected(AdapterView<?> a){}});
        AlertDialog d=new MaterialAlertDialogBuilder(activity).setTitle("Khoản chi sẽ chia sẻ với nhóm").setView(wrap(l)).setNegativeButton("Hủy",null).setPositiveButton("Ghi sổ chung",null).create();
        d.setOnShowListener(v->d.getButton(-1).setOnClickListener(btn->{long n=readAmount(amount);String t=title.getText().toString().trim(),day=date.getText().toString().trim();if(n<0||t.isEmpty()||t.length()>120||!TripExpenseLedger.validDate(day)){amount.setError("Kiểm tra tên, số tiền, ngày");return;}List<String> chosen=new ArrayList<>();for(int i=0;i<ids.size();i++)if(selected.get(i).isChecked())chosen.add(ids.get(i));if(chosen.isEmpty()){amount.setError("Chọn người chia tiền");return;}Map<String,Long> weights=new TreeMap<>();for(String id:chosen){long a=1;if(split.getSelectedItemPosition()!=0){String raw=shareInputs.get(ids.indexOf(id)).getText().toString().trim();try{a=Long.parseLong(raw);}catch(Exception ex){a=-1;}if(a<0||a>1000000000000L){amount.setError("Giá trị chia không hợp lệ");return;}}weights.put(id,a);}JsonArray shares=new JsonArray();try{TripExpenseLedger.Split method=split.getSelectedItemPosition()==0?TripExpenseLedger.Split.EQUAL:split.getSelectedItemPosition()==1?TripExpenseLedger.Split.FIXED:TripExpenseLedger.Split.WEIGHT;for(TripExpenseLedger.Share share:TripExpenseLedger.allocate(n,weights,method)){JsonObject q=new JsonObject();q.addProperty("memberId",share.person);q.addProperty("amount",share.amount);shares.add(q);}}catch(RuntimeException ex){amount.setError(ex.getMessage());return;}JsonObject p=new JsonObject();p.addProperty("type","expense");p.addProperty("title",t);p.addProperty("amount",n);p.addProperty("date",day);p.addProperty("payerId",ids.get(payer.getSelectedItemPosition()));p.add("shares",shares);d.dismiss();submit(r==null?"create":"update",r,p);}));d.show();
    }
    private void refund(JsonObject r,long returned){
        if(!current()||busy||pending!=null||!edit()||!actor.equals(str(r,"authorId")))return;
        JsonObject original=r.getAsJsonObject("payload");long max=num(original,"amount")-returned;
        LinearLayout l=form();
        text(l,"Chỉ ghi tiền đã thực sự được hoàn ngoài ứng dụng. Phần chia của từng người giảm theo số tiền còn lại. Không hoàn tiền ngân hàng hoặc đơn đặt.");
        text(l,"Tối đa: "+money(max));EditText amount=input(l,"Số tiền hoàn (VND)","",InputType.TYPE_CLASS_NUMBER);EditText day=input(l,"Ngày yyyy-MM-dd",TripExpenseLedger.today(),InputType.TYPE_CLASS_TEXT);
        AlertDialog d=new MaterialAlertDialogBuilder(activity).setTitle("Ghi khoản hoàn tiền chung").setView(l).setNegativeButton("Hủy",null).setPositiveButton("Ghi hoàn tiền",null).create();
        d.setOnShowListener(v->d.getButton(-1).setOnClickListener(b->{long n=readAmount(amount);String date=day.getText().toString().trim();if(n<=0||n>max||!TripExpenseLedger.validDate(date)){amount.setError("Kiểm tra ngày và số tiền còn được hoàn");return;}JsonObject p=new JsonObject();p.addProperty("type","refund");p.addProperty("expenseId",str(r,"id"));p.addProperty("date",date);p.addProperty("amount",n);d.dismiss();submit("create",null,p);}));d.show();
    }
    private void settlement(){
        if(!current()||!edit())return;List<String> ids=people();ids.remove(actor);if(ids.isEmpty()){line("Chưa có thành viên khác.");return;}LinearLayout l=form();text(l,"Chỉ ghi nhận tiền bạn đã thực sự trả ngoài ứng dụng. Người nhận phải xác nhận.");Spinner to=people(l,ids,"");EditText amount=input(l,"Số tiền đã trả (VND)","",InputType.TYPE_CLASS_NUMBER);AlertDialog d=new MaterialAlertDialogBuilder(activity).setTitle("Ghi hoàn trả cho thành viên").setView(l).setNegativeButton("Hủy",null).setPositiveButton("Gửi yêu cầu xác nhận",null).create();d.setOnShowListener(v->d.getButton(-1).setOnClickListener(b->{long n=readAmount(amount);if(n<0){amount.setError("Số tiền không hợp lệ");return;}JsonObject p=new JsonObject();p.addProperty("type","settlement");p.addProperty("fromId",actor);p.addProperty("toId",ids.get(to.getSelectedItemPosition()));p.addProperty("amount",n);d.dismiss();submit("create",null,p);}));d.show();
    }
}