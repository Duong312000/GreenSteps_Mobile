package com.greensteps.mobile.ui;

import android.app.DatePickerDialog;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.widget.CompoundButtonCompat;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.gson.JsonObject;
import com.greensteps.mobile.R;
import com.greensteps.mobile.data.local.TripWorkspace;
import com.greensteps.mobile.data.network.ApiClient;
import com.greensteps.mobile.domain.TripChecklist;
import com.greensteps.mobile.domain.TripGroupChecklist;
import com.greensteps.mobile.domain.TripGroupChecklist.*;
import com.greensteps.mobile.domain.TripGroupChecklist.Record;
import com.greensteps.mobile.util.InsetsHelper;
import java.util.*;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/** Explicitly opened shared preparation area. Read from server; never uploads private checklist. */
public final class TripGroupChecklistActivity extends AppCompatActivity {
    private static final String[] FILTERS={"Tất cả","Chưa xong","Đã xong","Được giao cho tôi"};
    private static final Object PENDING_LOCK=new Object();
    private TripWorkspace workspace;
    private ViewData data;
    private Pending pending;
    private boolean pendingUnreadable;
    private Call<JsonObject> running;
    private boolean active,busy;
    private String status="",accountId="";
    private LinearLayout root,info,pendingPanel;
    private MaterialButton add,refresh,review;
    private Spinner filter;
    private ListView list;
    private Rows adapter;
    private int filterIndex;
    private boolean blocked;

    @Override protected void onCreate(Bundle saved){
        super.onCreate(saved);
        workspace=TripWorkspace.open(this,getIntent());
        if(workspace==null||workspace.local||workspace.scope==null||!workspace.scope.startsWith("account:")){
            toast("Chỉ có checklist nhóm khi mở chuyến trực tuyến của tài khoản.");finish();return;
        }
        accountId=workspace.scope.substring("account:".length());
        if(saved!=null)filterIndex=Math.max(0,Math.min(3,saved.getInt("filter",0)));
        build();
    }
    @Override protected void onResume(){
        super.onResume();active=true;
        if(workspace==null)return;
        if(!current()){finish();return;}
        readPending();load();
    }
    @Override protected void onStop(){
        active=false;Call<JsonObject> old=running;running=null;if(old!=null)old.cancel();
        busy=false;
        // If a write was in flight the persisted request remains. Never silently retry.
        super.onStop();
    }
    @Override protected void onSaveInstanceState(Bundle b){super.onSaveInstanceState(b);b.putInt("filter",filterIndex);}
    private boolean current(){return workspace!=null&&!isFinishing()&&!isDestroyed()&&workspace.isCurrent(this);}
    private boolean callCurrent(Call<JsonObject> c){return active&&current()&&running==c;}
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private LinearLayout col(){LinearLayout x=new LinearLayout(this);x.setOrientation(LinearLayout.VERTICAL);return x;}
    private LinearLayout row(){LinearLayout x=new LinearLayout(this);x.setOrientation(LinearLayout.HORIZONTAL);x.setGravity(Gravity.CENTER_VERTICAL);return x;}
    private TextView text(String value,int size,int color,boolean bold){
        TextView t=new TextView(this);t.setText(value);t.setTextSize(size);t.setTextColor(getColor(color));if(bold)t.setTypeface(t.getTypeface(),android.graphics.Typeface.BOLD);return t;
    }
    private MaterialButton button(String label,boolean primary){
        MaterialButton b=primary?new MaterialButton(this):new MaterialButton(this,null,com.google.android.material.R.attr.materialButtonOutlinedStyle);
        b.setText(label);b.setAllCaps(false);b.setTextSize(13);b.setMinHeight(dp(48));b.setInsetTop(dp(3));b.setInsetBottom(dp(3));
        if(primary){b.setBackgroundTintList(ColorStateList.valueOf(getColor(R.color.gs_primary)));b.setTextColor(getColor(R.color.gs_on_primary));}
        else {b.setTextColor(getColor(R.color.gs_primary));b.setStrokeColor(ColorStateList.valueOf(getColor(R.color.gs_border_hairline)));}
        return b;
    }
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    private void build(){
        root=col();root.setBackgroundColor(getColor(R.color.gs_bg_canvas));InsetsHelper.applyTopAndBottomInsets(root);
        LinearLayout header=row();header.setPadding(dp(8),dp(3),dp(10),dp(3));header.setBackgroundColor(getColor(R.color.gs_bg_primary));
        ImageButton back=new ImageButton(this);back.setImageResource(R.drawable.ic_arrow_back);back.setImageTintList(ColorStateList.valueOf(getColor(R.color.gs_primary)));
        back.setBackgroundResource(android.R.drawable.list_selector_background);back.setContentDescription("Quay lại checklist riêng");
        header.addView(back,new LinearLayout.LayoutParams(dp(48),dp(48)));back.setOnClickListener(v->finish());
        TextView title=text("Checklist nhóm",20,R.color.gs_text_primary,true);header.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        refresh=button("Tải lại",false);header.addView(refresh);refresh.setOnClickListener(v->load());root.addView(header);

        // Keep the list in a Recycler-like ListView (recycled rows) and let the
        // header scroll with it, so large fonts / small phones don't hide items.
        list=new ListView(this);list.setPadding(dp(12),0,dp(12),dp(6));list.setClipToPadding(false);
        list.setDivider(null);list.setDividerHeight(0);
        LinearLayout listHeader=col();listHeader.setPadding(0,dp(8),0,dp(6));
        info=col();info.setBackgroundResource(R.drawable.gs_paper);info.setPadding(dp(15),dp(13),dp(15),dp(12));
        listHeader.addView(info);
        pendingPanel=col();pendingPanel.setPadding(dp(14),dp(10),dp(14),dp(6));pendingPanel.setBackgroundResource(R.drawable.gs_paper);
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(7);listHeader.addView(pendingPanel,p);
        LinearLayout filters=row();filters.setPadding(dp(3),dp(6),0,0);filters.addView(text("Hiển thị",13,R.color.gs_text_secondary,true));
        filter=new Spinner(this);ArrayAdapter<String> choices=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,FILTERS);
        choices.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);filter.setAdapter(choices);filter.setContentDescription("Bộ lọc checklist nhóm");
        filters.addView(filter,new LinearLayout.LayoutParams(0,dp(48),1));filter.setSelection(filterIndex,false);
        filter.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
            @Override public void onItemSelected(android.widget.AdapterView<?> p,View v,int position,long id){if(filterIndex!=position){filterIndex=position;renderRows();}}
            @Override public void onNothingSelected(android.widget.AdapterView<?> p){}
        });
        listHeader.addView(filters);list.addHeaderView(listHeader,null,false);
        adapter=new Rows();list.setAdapter(adapter);root.addView(list,new LinearLayout.LayoutParams(-1,0,1));

        LinearLayout footer=col();footer.setPadding(dp(12),dp(5),dp(12),dp(5));footer.setBackgroundColor(getColor(R.color.gs_bg_primary));
        add=button("+ Thêm mục chung",true);footer.addView(add,new LinearLayout.LayoutParams(-1,-2));add.setOnClickListener(v->showEditor(null,null,null));
        root.addView(footer);setContentView(root);render();
    }
    private boolean readPending(){
        synchronized(PENDING_LOCK){
            pendingUnreadable=false;Pending found=workspace.read(TripGroupChecklist.PENDING_KIND,Pending.class);
            if(found==null&&workspace.exists(TripGroupChecklist.PENDING_KIND)){pendingUnreadable=true;pending=null;return false;}
            if(found==null){pending=null;return true;}
            try{found.validate();pending=found.empty()?null:found;return true;}
            catch(RuntimeException corrupted){pendingUnreadable=true;pending=null;return false;}
        }
    }
    private boolean begin(Pending op){
        synchronized(PENDING_LOCK){
            if(!current()||!readPending()||pending!=null)return false;
            if(!workspace.write(TripGroupChecklist.PENDING_KIND,op))return false;pending=op;return true;
        }
    }
    private boolean clearPending(String expected,boolean allowCorrupt){
        synchronized(PENDING_LOCK){
            if(!current())return false;
            boolean readable=readPending();
            if(!readable&&!allowCorrupt)return false;
            if(readable&&pending!=null&&(expected==null||!expected.equals(pending.opId)))return false;
            if(readable&&pending==null&&expected!=null)return true;
            if(!workspace.write(TripGroupChecklist.PENDING_KIND,new Pending()))return false;
            pending=null;pendingUnreadable=false;return true;
        }
    }
    private void rejectPending(Pending op,String code){
        synchronized(PENDING_LOCK){
            if(!current())return;
            Pending latest=workspace.read(TripGroupChecklist.PENDING_KIND,Pending.class);
            if(latest!=null&&latest.pending&&Objects.equals(latest.opId,op.opId)){
                latest.rejection=code;
                if(workspace.write(TripGroupChecklist.PENDING_KIND,latest))pending=latest;
                else {op.rejection=code;pending=op;}
            }
        }
    }
    private void load(){
        if(!active||busy||!current())return;
        busy=true;blocked=false;data=null;status="Đang tải checklist chung…";render();
        final Call<JsonObject> call=ApiClient.get(this).groupList(workspace.id,TripGroupChecklist.KIND);running=call;
        call.enqueue(new Callback<JsonObject>(){
            @Override public void onResponse(Call<JsonObject> c,Response<JsonObject> r){
                if(!callCurrent(c))return;running=null;busy=false;
                if(r.isSuccessful()&&r.body()!=null){
                    try{data=TripGroupChecklist.list(r.body());status="Đã cập nhật từ máy chủ";blocked=false;}
                    catch(RuntimeException invalid){data=null;blocked=true;status="Máy chủ trả dữ liệu không hợp lệ. Chưa bật chỉnh sửa.";}
                }else if(r.code()==401||r.code()==403||r.code()==404){
                    data=null;blocked=true;status="Không còn quyền truy cập hoặc chuyến đi không tồn tại. Checklist riêng không bị ảnh hưởng.";
                }else {data=null;blocked=true;status="Chưa tải được checklist nhóm ("+r.code()+"). Hãy tải lại.";}
                render();
            }
            @Override public void onFailure(Call<JsonObject> c,Throwable t){
                if(!callCurrent(c))return;running=null;busy=false;data=null;blocked=true;
                status="Chưa có kết nối tới checklist nhóm. Không hiển thị bản cũ hoặc chỉnh sửa giả.";render();
            }
        });
    }
    private boolean mayEdit(){return current()&&data!=null&&!blocked&&!busy&&!pendingUnreadable&&pending==null&&TripGroupChecklist.canWrite(data.role);}
    private boolean mayRework(Pending old){return current()&&data!=null&&!blocked&&!busy&&!pendingUnreadable&&pending!=null&&old!=null
            &&old.opId.equals(pending.opId)&&pending.rejected()&&TripGroupChecklist.canWrite(data.role);}
    private boolean replaceRejected(Pending old,Pending replacement){
        synchronized(PENDING_LOCK){
            if(!current()||!readPending()||pending==null||!pending.rejected()||!Objects.equals(old.opId,pending.opId))return false;
            if(!workspace.write(TripGroupChecklist.PENDING_KIND,replacement))return false;pending=replacement;return true;
        }
    }
    private void send(Pending op,boolean first){
        if(!active||busy||!current()||data==null||blocked||!TripGroupChecklist.canWrite(data.role))return;
        if(first){if(!begin(op)){toast("Chưa lưu được yêu cầu riêng hoặc đang có yêu cầu trước. Không gửi yêu cầu mới.");readPending();render();return;}}
        else{
            if(!readPending()||pending==null||pending.rejected()||!pending.opId.equals(op.opId)){toast("Không còn yêu cầu thử lại hợp lệ.");render();return;}
            op=pending;
        }
        final Pending submitted=op;
        busy=true;status="Đang gửi yêu cầu chung…";render();
        final Call<JsonObject> call=ApiClient.get(this).groupOp(workspace.id,TripGroupChecklist.KIND,submitted.request());running=call;
        call.enqueue(new Callback<JsonObject>(){
            @Override public void onResponse(Call<JsonObject> c,Response<JsonObject> response){
                if(!callCurrent(c))return;running=null;busy=false;
                if(response.isSuccessful()&&response.body()!=null){
                    try{
                        JsonObject body=response.body();
                        if(!body.has("success")||!body.get("success").isJsonPrimitive()||!body.getAsJsonPrimitive("success").isBoolean()
                                ||!body.get("success").getAsBoolean()||!body.has("item")||!body.get("item").isJsonObject())throw new IllegalArgumentException();
                        Record item=TripGroupChecklist.record(body.getAsJsonObject("item"));
                        if(!submitted.matches(item))throw new IllegalArgumentException();
                    }catch(RuntimeException invalid){
                        status="Phản hồi chưa xác nhận được thao tác. Giữ nguyên mã yêu cầu; hãy thử lại.";render();return;
                    }
                    if(clearPending(submitted.opId,false)){toast("Máy chủ đã xác nhận thay đổi.");status="Đã xác nhận, đang tải phiên bản mới…";}
                    else {status="Máy chủ đã xác nhận nhưng chưa xóa được yêu cầu trên thiết bị. Thử lại cùng mã không tạo thêm thao tác.";toast(status);}
                    load();return;
                }
                int code=response.code();
                if(code==401||code==403||code==404){
                    data=null;blocked=true;status="Máy chủ không cho phép thao tác. Không gửi lại tự động; kiểm tra quyền và tải lại.";
                    rejectPending(submitted,"HTTP_"+code);
                }else if(code==409||code==400||code==422){
                    rejectPending(submitted,"HTTP_"+code);
                    status=code==409?"Phiên bản hoặc điều kiện đã đổi; yêu cầu không được áp dụng. Tải bản mới và xem lại đề xuất.":"Máy chủ từ chối dữ liệu. Xem lại yêu cầu trước khi soạn lại.";
                    load();return;
                }else{
                    status="Chưa biết máy chủ đã lưu hay chưa ("+code+"). Thử lại cùng mã yêu cầu, không tạo mã mới.";
                }
                render();
            }
            @Override public void onFailure(Call<JsonObject> c,Throwable error){
                if(!callCurrent(c))return;running=null;busy=false;
                status="Mất kết nối khi gửi. Yêu cầu được giữ trên máy; chưa thể nói máy chủ đã lưu.";
                render();
            }
        });
    }
    private String roleName(){
        if(data==null)return "Chưa xác minh quyền";
        switch(data.role){case "owner":return "Chủ chuyến";case "editor":return "Người chỉnh sửa";default:return "Chỉ xem";}
    }
    private void render(){
        if(info==null)return;info.removeAllViews();pendingPanel.removeAllViews();
        info.addView(text(workspace.title,19,R.color.gs_text_primary,true));
        TextView privacy=text("Mục chung · Thành viên được phép xem sẽ thấy nội dung bạn nhập. Mục riêng không tự chuyển lên đây.",13,R.color.gs_text_secondary,false);
        privacy.setPadding(0,dp(3),0,dp(6));info.addView(privacy);
        info.addView(text(roleName()+" · "+(status==null?"":status),13,blocked?R.color.gs_status_pending_text:R.color.gs_primary,true));
        if(data!=null){
            int done=0;for(Record r:data.items)if(r.payload.done())done++;
            TextView total=text(data.items.isEmpty()?"Chưa có mục chung":done+"/"+data.items.size()+" mục chung đã xong",17,R.color.gs_text_primary,true);
            total.setPadding(0,dp(11),0,dp(5));info.addView(total);
            ProgressBar progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
            progress.setMax(Math.max(1,data.items.size()));progress.setProgress(done);progress.setProgressTintList(ColorStateList.valueOf(getColor(R.color.gs_primary)));
            info.addView(progress,new LinearLayout.LayoutParams(-1,dp(8)));
            TextView reminder=text("Checklist nhóm không tạo báo thức. Nhắc hạn cá nhân ở checklist riêng.",12,R.color.gs_text_muted,false);
            reminder.setPadding(0,dp(6),0,0);info.addView(reminder);
        }
        if(pendingUnreadable||pending!=null){
            pendingPanel.setVisibility(View.VISIBLE);
            String note=pendingUnreadable?"Không đọc được yêu cầu chung đã lưu. Không tạo yêu cầu mới để tránh gửi trùng.":
                    pending.rejected()?"Yêu cầu cũ bị từ chối. Hãy tải dữ liệu mới và xem lại nội dung bạn đã gửi.":"Có một yêu cầu chưa xác định trên thiết bị. Không tự gửi lại khi có mạng.";
            pendingPanel.addView(text(note,13,R.color.gs_status_pending_text,true));
            review=button(pendingUnreadable?"Xử lý yêu cầu cũ":pending.rejected()?"Xem lại đề xuất":"Xem / thử gửi lại",false);
            review.setEnabled(!busy);review.setOnClickListener(v->reviewPending());pendingPanel.addView(review);
        }else pendingPanel.setVisibility(View.GONE);
        add.setEnabled(mayEdit());refresh.setEnabled(!busy);
        filter.setEnabled(data!=null);
        renderRows();
    }
    private void renderRows(){
        if(adapter==null)return;adapter.visible.clear();
        if(data!=null)for(Record r:data.items){
            if(filterIndex==1&&r.payload.done())continue;if(filterIndex==2&&!r.payload.done())continue;
            if(filterIndex==3&&!Objects.equals(accountId,r.payload.assigneeId))continue;adapter.visible.add(r);
        }
        adapter.notifyDataSetChanged();
    }
    private String assignment(Payload payload){
        if(payload.formerAssignee)return "Thành viên cũ không còn được phân công";
        if(payload.assigneeId==null)return "Chưa phân công";
        Member m=data==null?null:data.member(payload.assigneeId);
        return m==null||!m.assignable()?"Chưa phân công / thành viên cũ":"Phụ trách: "+m.name+(accountId.equals(m.id)?" (tôi)":"");
    }
    private String displayDate(String date){
        if(date==null||date.length()!=10||!TripChecklist.validDate(date))return "";
        return date.substring(8)+"/"+date.substring(5,7)+"/"+date.substring(0,4);
    }
    private class Rows extends BaseAdapter{
        final List<Record> visible=new ArrayList<>();
        @Override public int getCount(){return visible.size();}
        @Override public Object getItem(int pos){return visible.get(pos);}
        @Override public long getItemId(int pos){return pos;}
        @Override public View getView(int position,View recycled,ViewGroup parent){
            LinearLayout outer=recycled instanceof LinearLayout?(LinearLayout)recycled:col();outer.removeAllViews();
            Record r=visible.get(position);Payload p=r.payload;
            LinearLayout card=row();card.setBackgroundResource(R.drawable.gs_paper);card.setPadding(dp(9),dp(6),dp(8),dp(6));
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(4);lp.bottomMargin=dp(2);outer.addView(card,lp);
            CheckBox checked=new CheckBox(TripGroupChecklistActivity.this);checked.setChecked(p.done());checked.setMinHeight(dp(48));checked.setMinimumWidth(dp(48));
            CompoundButtonCompat.setButtonTintList(checked,ColorStateList.valueOf(getColor(R.color.gs_primary)));
            checked.setEnabled(mayEdit());checked.setContentDescription((p.done()?"Bỏ hoàn tất ":"Hoàn tất ")+p.title);
            checked.setOnClickListener(v->{checked.setChecked(p.done());if(mayEdit()){
                if(p.formerAssignee){showEditor(r,null,"Người phụ trách cũ không còn đủ quyền. Hãy chọn lại người phụ trách hoặc bỏ phân công trước khi lưu.");return;}
                Pending op=Pending.createOperation("update",r.id,r.revision,p.completed(p.done()?0:p.quantity).json());send(op,true);
            }});
            card.addView(checked,new LinearLayout.LayoutParams(dp(48),dp(48)));
            LinearLayout content=col();TextView title=text(p.title,15,R.color.gs_text_primary,true);content.addView(title);
            String meta=p.category+" · "+p.completedQuantity+"/"+p.quantity+(p.important?" · Cần thiết":"");
            content.addView(text(meta,12,R.color.gs_text_secondary,false));
            TextView owner=text(assignment(p)+(p.dueDate.isEmpty()?"":" · Hạn: "+displayDate(p.dueDate)),12,R.color.gs_text_muted,false);
            owner.setPadding(0,dp(2),0,0);content.addView(owner);
            if(!p.note.isBlank()){TextView note=text(p.note,12,R.color.gs_text_secondary,false);note.setMaxLines(2);note.setEllipsize(android.text.TextUtils.TruncateAt.END);content.addView(note);}
            content.setGravity(Gravity.CENTER_VERTICAL);content.setMinimumHeight(dp(48));content.setOnClickListener(v->{
                if(mayEdit())showEditor(r,null,null);else showDetails(r);
            });
            card.addView(content,new LinearLayout.LayoutParams(0,-2,1));
            MaterialButton action=button(mayEdit()?"⋮":"Xem",false);action.setContentDescription("Tùy chọn "+p.title);
            action.setOnClickListener(v->{if(mayEdit()){
                PopupMenu menu=new PopupMenu(TripGroupChecklistActivity.this,v);menu.getMenu().add(0,0,0,"Chỉnh sửa");menu.getMenu().add(0,1,0,"Xóa mục chung");
                menu.setOnMenuItemClickListener(m->{if(m.getItemId()==0)showEditor(r,null,null);else confirmDelete(r);return true;});menu.show();
            }else showDetails(r);});
            card.addView(action,new LinearLayout.LayoutParams(dp(56),dp(50)));return outer;
        }
    }
    private void showDetails(Record r){
        if(!current()||data==null||blocked)return;
        new MaterialAlertDialogBuilder(this).setTitle(r.payload.title)
                .setMessage(describe(r.payload)+"\n"+assignment(r.payload)+"\nPhiên bản "+r.revision)
                .setPositiveButton("Đóng",null).show();
    }
    private String describe(Payload p){
        return p.category+"\nĐã chuẩn bị: "+p.completedQuantity+"/"+p.quantity
                +(p.important?"\nCần thiết":"")+(p.dueDate.isEmpty()?"":"\nHạn: "+displayDate(p.dueDate))+(p.note.isBlank()?"":"\nGhi chú: "+p.note);
    }
    private void confirmDelete(Record r){confirmDelete(r,null);}
    private void confirmDelete(Record r,Pending rework){
        if(rework==null?!mayEdit():!mayRework(rework))return;
        new MaterialAlertDialogBuilder(this).setTitle("Xóa mục chung?")
                .setMessage("Mục “"+r.payload.title+"” sẽ không còn hiện cho mọi thành viên. Không ảnh hưởng checklist riêng. Phiên bản này chưa có hoàn tác xóa nhóm.")
                .setNegativeButton("Hủy",null).setPositiveButton("Xóa",(d,w)->{
                    if(rework==null?!mayEdit():!mayRework(rework))return;
                    Pending op=Pending.createOperation("delete",r.id,r.revision,new JsonObject());
                    if(rework==null)send(op,true);
                    else if(replaceRejected(rework,op))send(op,false);
                    else toast("Chưa thay thế được yêu cầu cũ; giữ nguyên đề xuất.");
                }).show();
    }
    private EditText editField(String value,String hint,int inputType){
        EditText e=new EditText(this);e.setTextSize(15);e.setHint(hint);e.setText(value==null?"":value);e.setInputType(inputType);return e;
    }
    private void addLabeled(LinearLayout panel,String title,View field){
        TextView t=text(title,13,R.color.gs_text_primary,true);t.setPadding(0,dp(10),0,0);panel.addView(t);panel.addView(field,new LinearLayout.LayoutParams(-1,-2));
    }
    private int parse(EditText input,int min,int max){
        String s=input.getText().toString().trim();
        try{if(!s.matches("[0-9]{1,4}"))throw new NumberFormatException();int n=Integer.parseInt(s);if(n<min||n>max)throw new NumberFormatException();return n;}
        catch(NumberFormatException e){input.setError("Nhập số từ "+min+" đến "+max+".");return -1;}
    }
    private void showEditor(Record original,Payload draft,String compare){showEditor(original,draft,compare,null);}
    private void showEditor(Record original,Payload draft,String compare,Pending rework){
        if(rework==null?!mayEdit():!mayRework(rework))return;Payload old=draft!=null?draft:original!=null?original.payload:null;
        ScrollView scroll=new ScrollView(this);LinearLayout panel=col();panel.setPadding(dp(20),dp(4),dp(20),dp(10));scroll.addView(panel);
        TextView disclaimer=text("Mọi thành viên có quyền xem checklist chung sẽ thấy nội dung này. Không nhập giấy tờ hay ghi chú riêng tư.",12,R.color.gs_status_pending_text,false);
        panel.addView(disclaimer);
        if(compare!=null&&!compare.isBlank()){TextView notice=text(compare,13,R.color.gs_text_secondary,false);notice.setPadding(0,dp(7),0,dp(8));panel.addView(notice);}
        EditText title=editField(old==null?"":old.title,"Việc cần chuẩn bị",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        title.setSingleLine(true);addLabeled(panel,"Tên việc",title);
        AutoCompleteTextView category=new AutoCompleteTextView(this);category.setText(old==null?"Hành lý":old.category);category.setTextSize(15);category.setSingleLine(true);
        category.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_dropdown_item_1line,TripChecklist.DEFAULT_CATEGORIES));category.setThreshold(1);
        addLabeled(panel,"Nhóm",category);
        EditText quantity=editField(String.valueOf(old==null?1:old.quantity),"1",InputType.TYPE_CLASS_NUMBER);
        addLabeled(panel,"Số lượng cần",quantity);
        EditText completed=editField(String.valueOf(old==null?0:old.completedQuantity),"0",InputType.TYPE_CLASS_NUMBER);
        addLabeled(panel,"Số đã chuẩn bị",completed);
        CheckBox important=new CheckBox(this);important.setText("Cần thiết");important.setMinHeight(dp(48));important.setChecked(old!=null&&old.important);panel.addView(important);
        List<Member> assignable=new ArrayList<>();List<String> names=new ArrayList<>();names.add("Chưa phân công");
        int selected=0;
        for(Member member:data.members)if(member.assignable()){
            assignable.add(member);names.add(member.name+(accountId.equals(member.id)?" (tôi)":""));
            if(old!=null&&Objects.equals(old.assigneeId,member.id))selected=names.size()-1;
        }
        if(old!=null&&(old.formerAssignee||(old.assigneeId!=null&&selected==0))){
            TextView warning=text("Người phụ trách trước không còn đủ quyền. Khi lưu, hãy chọn người phù hợp hoặc để chưa phân công.",12,R.color.gs_status_pending_text,false);
            panel.addView(warning);
        }
        Spinner assignee=new Spinner(this);ArrayAdapter<String> members=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,names);
        members.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);assignee.setAdapter(members);assignee.setSelection(selected);
        assignee.setMinimumHeight(dp(48));addLabeled(panel,"Người phụ trách (chủ / người chỉnh sửa)",assignee);
        final String[] due={old==null?"":old.dueDate};LinearLayout dates=row();
        MaterialButton pick=button(due[0].isEmpty()?"Chọn ngày":displayDate(due[0]),false),clear=button("Bỏ hạn",false);
        dates.addView(pick,new LinearLayout.LayoutParams(0,-2,1));dates.addView(clear);
        pick.setOnClickListener(v->{Calendar cal=SchedulePlanningTools.date(due[0]);if(cal==null)cal=Calendar.getInstance(TimeZone.getTimeZone("Asia/Ho_Chi_Minh"));
            new DatePickerDialog(this,(d,y,m,n)->{due[0]=String.format(Locale.ROOT,"%04d-%02d-%02d",y,m+1,n);pick.setText(displayDate(due[0]));},
                    cal.get(Calendar.YEAR),cal.get(Calendar.MONTH),cal.get(Calendar.DAY_OF_MONTH)).show();});
        clear.setOnClickListener(v->{due[0]="";pick.setText("Chọn ngày");});addLabeled(panel,"Hạn tùy chọn",dates);
        EditText note=editField(old==null?"":old.note,"Ghi chú chung",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE);note.setMinLines(2);
        addLabeled(panel,"Ghi chú chung (có thể xem bởi nhóm)",note);
        androidx.appcompat.app.AlertDialog dialog=new MaterialAlertDialogBuilder(this).setTitle(original==null?"Thêm mục chung":"Sửa mục chung")
                .setView(scroll).setNegativeButton("Hủy",null).setPositiveButton("Lưu chung",null).create();
        dialog.show();dialog.getButton(-1).setOnClickListener(v->{
            if(rework==null?!mayEdit():!mayRework(rework)){toast("Chưa thể lưu. Hãy kiểm tra quyền và yêu cầu đang chờ.");return;}
            int qty=parse(quantity,1,999),done=parse(completed,0,999);if(qty<0||done<0)return;
            if(done>qty){
                if(old!=null&&done==old.completedQuantity){
                    new MaterialAlertDialogBuilder(this).setTitle("Giảm số lượng đã chuẩn bị?")
                            .setMessage("Số đã chuẩn bị sẽ giảm còn "+qty+" nếu bạn đồng ý. Hãy xem lại trước khi lưu.")
                            .setNegativeButton("Hủy",null).setPositiveButton("Đồng ý",(d,w)->completed.setText(String.valueOf(qty))).show();
                }else completed.setError("Không thể lớn hơn số lượng cần.");
                return;
            }
            String assign=assignee.getSelectedItemPosition()<=0?null:assignable.get(assignee.getSelectedItemPosition()-1).id;
            Payload updated;
            try{updated=TripGroupChecklist.create(title.getText().toString(),category.getText().toString(),qty,done,important.isChecked(),due[0],note.getText().toString(),assign);}
            catch(IllegalArgumentException invalid){toast(invalid.getMessage());return;}
            if(original!=null){
                Record live=data.item(original.id);
                if(live==null||live.revision!=original.revision){toast("Mục đã thay đổi. Mở lại để sửa.");return;}
            }
            Pending op=Pending.createOperation(original==null?"create":"update",original==null?UUID.randomUUID().toString():original.id,
                    original==null?0:original.revision,updated.json());
            // Private checklist isn't exposed by this form. No hidden upload or optimistic state.
            if(!(rework==null?begin(op):replaceRejected(rework,op))){toast("Chưa lưu được yêu cầu. Giữ nguyên nội dung để thử lại.");readPending();render();return;}
            dialog.dismiss();send(op,false);
        });
    }
    private void reviewPending(){
        if(busy||!current())return;
        if(pendingUnreadable){
            new MaterialAlertDialogBuilder(this).setTitle("Yêu cầu cũ không đọc được")
                    .setMessage("Bản lưu này không đọc được. Kiểm tra checklist trên máy chủ trước khi chọn loại bỏ; thao tác cũ có thể đã được lưu.")
                    .setNegativeButton("Đóng",null).setPositiveButton("Tải lại", (d,w)->load())
                    .setNeutralButton("Loại bỏ bản cục bộ",(d,w)->confirmDiscard(null,true)).show();return;
        }
        Pending op=pending;if(op==null)return;
        Payload proposed=null;try{if(!"delete".equals(op.action))proposed=TripGroupChecklist.payload(op.payload);}catch(RuntimeException ignored){}
        String summary=proposed==null?"Yêu cầu xóa một mục chung":proposed.title+"\n"+describe(proposed);
        MaterialAlertDialogBuilder builder=new MaterialAlertDialogBuilder(this)
                .setTitle(op.rejected()?"Yêu cầu chưa được áp dụng":"Yêu cầu chưa xác định")
                .setMessage(summary+(op.rejected()?"\n\nĐề xuất được giữ lại. Soạn lại sau khi xem bản hiện tại.":"\n\nThử lại với cùng mã và phiên bản; máy chủ sẽ không tạo thêm thao tác nếu yêu cầu đã được ghi. Không gửi tự động."))
                .setNegativeButton("Đóng",null).setNeutralButton("Bỏ bản cục bộ",(d,w)->confirmDiscard(op.opId,false));
        if(!op.rejected()&&data!=null&&!blocked&&TripGroupChecklist.canWrite(data.role))builder.setPositiveButton("Thử lại cùng mã",(d,w)->send(op,false));
        else if(op.rejected()&&data!=null&&!blocked&&TripGroupChecklist.canWrite(data.role)){
            final Payload proposal=proposed;
            builder.setPositiveButton("Soạn lại",(d,w)->rework(op,proposal));
        }else builder.setPositiveButton("Tải lại",(d,w)->load());
        builder.show();
    }
    private void rework(Pending op,Payload proposal){
        if(data==null||blocked||busy||!current()||!TripGroupChecklist.canWrite(data.role))return;
        Record live=data.item(op.id);
        if("delete".equals(op.action)&&live==null){toast("Mục này không còn trong checklist chung; tải lại hoặc bỏ yêu cầu cũ.");return;}
        String compare=live!=null?"Bản hiện tại trên máy chủ (phiên bản "+live.revision+"):\n"+live.payload.title+"\n"+describe(live.payload):
                "Mục cũ không còn hoặc đây là mục chưa tạo. Nếu lưu, bạn sẽ tạo mục mới.";
        new MaterialAlertDialogBuilder(this).setTitle("Soạn lại yêu cầu?")
                .setMessage(compare+"\n\nYêu cầu cũ được giữ cho tới khi bạn xác nhận thao tác mới; không tự ghi đè.")
                .setNegativeButton("Hủy",null).setPositiveButton("Tiếp tục",(d,w)->{
                    if(!mayRework(op)){toast("Yêu cầu đã thay đổi. Hãy tải lại.");return;}
                    if("delete".equals(op.action))confirmDelete(live,op);
                    else showEditor(live,proposal,compare,op);
                }).show();
    }
    private void confirmDiscard(String expected,boolean corrupt){
        if(!current())return;
        new MaterialAlertDialogBuilder(this).setTitle("Loại bỏ bản yêu cầu trên thiết bị?")
                .setMessage("Chỉ loại bỏ bản chờ cục bộ. Nếu lần gửi trước đã được máy chủ áp dụng, việc loại bỏ không hoàn tác thay đổi. Nếu chưa xác minh được quyền hoặc kết nối, trạng thái máy chủ vẫn chưa biết; hãy tải lại khi có thể.")
                .setNegativeButton("Hủy",null).setPositiveButton("Loại bỏ",(d,w)->{
                    if(clearPending(expected,corrupt)){toast("Đã loại bỏ bản yêu cầu cục bộ.");load();}
                    else toast("Chưa loại bỏ được yêu cầu.");
                }).show();
    }
}

