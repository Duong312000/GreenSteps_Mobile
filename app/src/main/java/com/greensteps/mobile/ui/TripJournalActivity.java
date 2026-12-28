package com.greensteps.mobile.ui;

import android.app.DatePickerDialog;
import android.content.*;
import android.graphics.Bitmap;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.*;
import android.view.*;
import android.widget.*;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.bumptech.glide.Glide;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.greensteps.mobile.R;
import com.greensteps.mobile.data.local.TripHubData;
import com.greensteps.mobile.data.local.TripWorkspace;
import com.greensteps.mobile.util.InsetsHelper;
import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.*;

/** Private device-local diary; no cloud or community posting. */
public final class TripJournalActivity extends AppCompatActivity {
    private static final ExecutorService MEDIA=Executors.newSingleThreadExecutor();
    private static final Set<String> JOBS=ConcurrentHashMap.newKeySet();
    private static final Map<String,String> JOB_ERRORS=new ConcurrentHashMap<>();
    private final Handler handler=new Handler(Looper.getMainLooper());
    private TripWorkspace workspace;
    private TripJournal.State state;
    private JournalMediaStore media;
    private TripGroupJournalPanel groupPanel;
    private String jobKey;
    private LinearLayout root,content,pictures;
    private TextView status,dateButton,stopButton,moodButton;
    private EditText title,body;
    private RecyclerView recycler;
    private boolean editing,trash,loading,corrupt;
    private String filter="",exportEntryId=""; private ArrayList<String> exportMediaIds=new ArrayList<>();
    private int listPosition,listOffset;
    private final Runnable flush=()->{if(editing&&!loading)saveDraft(false);};
    private final Runnable watchJob=new Runnable(){
        @Override public void run(){
            if(isFinishing()||isDestroyed()||workspace==null)return;
            if(JOBS.contains(jobKey)){handler.postDelayed(this,350);return;}
            if(!workspace.isCurrent(TripJournalActivity.this)){finish();return;}
            loading=false;TripJournal.State fresh=workspace.read(TripJournal.KIND,TripJournal.State.class);
            if(fresh==null&&workspace.exists(TripJournal.KIND)){showStorageError();return;}
            state=TripJournal.normalize(fresh);
            String err=JOB_ERRORS.remove(jobKey);
            if(err!=null&&!err.isBlank())toast(err);else if(!state.notice.isBlank())toast(state.notice);
            if(editing&&state.draft!=null)showEditor();else showList();
        }
    };
    private final ActivityResultLauncher<String[]> picker=registerForActivityResult(new ActivityResultContracts.OpenMultipleDocuments(),this::receiveUris);
    private final ActivityResultLauncher<Void> camera=registerForActivityResult(new ActivityResultContracts.TakePicturePreview(),this::receiveCamera);
    private final ActivityResultLauncher<String> exportPicker=registerForActivityResult(new ActivityResultContracts.CreateDocument("application/zip"),this::receiveExport);

    @Override protected void onCreate(Bundle saved){
        super.onCreate(saved);
        workspace=TripWorkspace.open(this,getIntent());
        if(workspace==null){toast("Không thể mở chuyến đi này.");finish();return;}
        File directory=workspace.mediaDirectory("journal-media-v1");
        if(directory==null){toast("Không thể mở vùng lưu ảnh riêng.");finish();return;}
        media=new JournalMediaStore(this,directory);jobKey=directory.getAbsolutePath();groupPanel=new TripGroupJournalPanel(this,workspace,media);
        state=workspace.read(TripJournal.KIND,TripJournal.State.class);
        if(state==null&&workspace.exists(TripJournal.KIND)){showStorageError();return;}
        state=TripJournal.normalize(state);
        if(saved!=null){editing=saved.getBoolean("editor");trash=saved.getBoolean("trash");filter=saved.getString("filter","");listPosition=saved.getInt("position");listOffset=saved.getInt("offset");exportEntryId=saved.getString("exportId","");ArrayList<String> restored=saved.getStringArrayList("exportMedia");if(restored!=null)exportMediaIds=restored;}
        if(state.draft==null&&saved==null&&getIntent().hasExtra("stop_id")&&findStop(getIntent().getStringExtra("stop_id"))!=null){newDraft(getIntent().getStringExtra("stop_id"));editing=true;}
        getOnBackPressedDispatcher().addCallback(this,new OnBackPressedCallback(true){
            @Override public void handleOnBackPressed(){if(editing)closeEditor();else finish();}
        });
        if(JOBS.contains(jobKey)){loading=true;if(state.draft!=null)editing=true;}
        if(editing&&state.draft!=null)showEditor();else showList();
        if(loading)watch();
        else MEDIA.execute(()->{if(workspace.isCurrent(this)){TripJournal.State current=workspace.read(TripJournal.KIND,TripJournal.State.class);if(current!=null)media.sweep(TripJournal.references(TripJournal.normalize(current)),System.currentTimeMillis());}});
    }
    @Override protected void onResume(){super.onResume();if(workspace!=null&&!workspace.isCurrent(this)){finish();return;}if(loading)watch();}
    @Override protected void onPause(){if(groupPanel!=null)groupPanel.close();if(editing&&!loading&&!corrupt)saveDraft(false);super.onPause();}
    @Override protected void onSaveInstanceState(Bundle b){
        if(editing&&!loading)saveDraft(false);rememberList();
        b.putBoolean("editor",editing);b.putBoolean("trash",trash);b.putString("filter",filter);b.putInt("position",listPosition);b.putInt("offset",listOffset);b.putString("exportId",exportEntryId);b.putStringArrayList("exportMedia",exportMediaIds);super.onSaveInstanceState(b);
    }
    @Override protected void onDestroy(){if(groupPanel!=null)groupPanel.close();handler.removeCallbacksAndMessages(null);super.onDestroy();}
    private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private TextView text(String value,int size,int color,boolean bold){TextView v=new TextView(this);v.setText(value);v.setTextSize(size);v.setTextColor(getColor(color));if(bold)v.setTypeface(v.getTypeface(),Typeface.BOLD);return v;}
    private LinearLayout column(){LinearLayout v=new LinearLayout(this);v.setOrientation(LinearLayout.VERTICAL);return v;}
    private LinearLayout row(){LinearLayout v=new LinearLayout(this);v.setOrientation(LinearLayout.HORIZONTAL);v.setGravity(Gravity.CENTER_VERTICAL);return v;}
    private MaterialButton button(String name,Runnable action){MaterialButton b=new CinematicButton(this,null,com.google.android.material.R.attr.materialButtonOutlinedStyle);b.setText(name);b.setAllCaps(false);b.setMinHeight(dp(48));b.setMinWidth(dp(48));b.setTextColor(getColor(R.color.gs_primary));b.setOnClickListener(v->action.run());return b;}
    private void toast(String m){Toast.makeText(this,m,Toast.LENGTH_SHORT).show();}
    private void add(LinearLayout parent,View v,int top){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(top);parent.addView(v,lp);}
    private void surface(LinearLayout v){v.setBackgroundResource(R.drawable.gs_paper);v.setPadding(dp(14),dp(12),dp(14),dp(12));}
    private void shell(String label,Runnable back){
        root=column();root.setBackgroundColor(getColor(R.color.gs_bg_canvas));
        LinearLayout head=row();head.setPadding(dp(12),dp(5),dp(12),dp(5));head.setBackgroundColor(getColor(R.color.gs_bg_primary));
        MaterialButton go=button("‹",back);go.setContentDescription("Quay lại");head.addView(go,new LinearLayout.LayoutParams(dp(48),dp(48)));
        LinearLayout.LayoutParams h=new LinearLayout.LayoutParams(0,-2,1);h.leftMargin=dp(10);head.addView(text(label,20,R.color.gs_text_primary,true),h);root.addView(head);
        content=column();content.setPadding(dp(16),dp(10),dp(16),dp(12));root.addView(content,new LinearLayout.LayoutParams(-1,0,1));
        setContentView(root);InsetsHelper.applyTopAndBottomInsets(root);
    }
    private boolean write(TripJournal.State next){
        if(!workspace.isCurrent(this))return false;
        if(!workspace.write(TripJournal.KIND,next)){toast("Chưa lưu được. Nội dung trên màn hình vẫn được giữ.");return false;}
        state=next;return true;
    }
    private static TripJournal.State copy(TripJournal.State from){
        TripJournal.State out=new TripJournal.State();for(TripJournal.Entry e:from.entries)out.entries.add(TripJournal.copy(e));
        out.draft=TripJournal.copy(from.draft);out.pendingUris=new ArrayList<>(from.pendingUris);out.pendingOwnedUris=new ArrayList<>(from.pendingOwnedUris);out.pendingEntryId=from.pendingEntryId;out.notice=from.notice;return out;
    }
    private void showStorageError(){
        corrupt=true;editing=false;loading=false;shell("Nhật ký",this::finish);
        add(content,text("Không đọc được nhật ký trên máy.",18,R.color.gs_status_error_text,true),12);
        add(content,text("Không tạo dữ liệu mới đè lên bản cũ. Hãy mở lại ứng dụng để thử.",14,R.color.gs_text_secondary,false),8);
    }
    private void rememberList(){
        if(!editing&&recycler!=null&&recycler.getLayoutManager() instanceof LinearLayoutManager){
            LinearLayoutManager lm=(LinearLayoutManager)recycler.getLayoutManager();listPosition=lm.findFirstVisibleItemPosition();
            View v=lm.findViewByPosition(listPosition);listOffset=v==null?0:v.getTop();
        }
    }
    private void showList(){
        editing=false;recycler=null;title=null;body=null;shell(trash?"Đã xóa":"Nhật ký chuyến đi",this::finish);
        add(content,text(workspace.title,19,R.color.gs_text_primary,true),2);
        add(content,text("Riêng tư · Chỉ lưu trên thiết bị này. Không tự đăng Cộng đồng hay tự chia sẻ nhóm.",12,R.color.gs_text_muted,false),4);
        LinearLayout controls=row();
        controls.addView(button(trash?"Về nhật ký":"+ Kỷ niệm",()->{if(trash){trash=false;filter="";listPosition=0;showList();}else startNew();}),new LinearLayout.LayoutParams(0,-2,1));
        if(!trash&&groupPanel!=null)controls.addView(button("Album nhóm",groupPanel::open),new LinearLayout.LayoutParams(0,-2,1));
        if(!trash)controls.addView(button("Đã xóa",()->{trash=true;filter="";listPosition=0;showList();}));add(content,controls,10);
        if(trash)add(content,text("Các kỷ niệm đã xóa có thể khôi phục. Xóa vĩnh viễn mới dọn bản sao ảnh.",13,R.color.gs_text_secondary,false),6);
        if(!trash){
            if(state.draft!=null){
                LinearLayout draft=column();surface(draft);add(draft,text("Bản nháp đang viết",14,R.color.gs_primary,true),0);
                add(draft,text(state.draft.title.isBlank()?state.draft.date:state.draft.title,13,R.color.gs_text_primary,false),3);
                LinearLayout actions=row();actions.addView(button("Viết tiếp",this::showEditor),new LinearLayout.LayoutParams(0,-2,1));actions.addView(button("Bỏ nháp",this::discardDraft),new LinearLayout.LayoutParams(0,-2,1));add(draft,actions,3);add(content,draft,6);
            }
            add(content,button("Điểm dừng: "+filterLabel(),this::pickFilter),4);
        }
        List<TripJournal.Entry> entries=TripJournal.list(state,trash,filter);
        if(entries.isEmpty()){
            LinearLayout empty=column();surface(empty);
            add(empty,text(trash?"Chưa có kỷ niệm bị xóa":"Chưa có kỷ niệm",16,R.color.gs_text_primary,true),0);
            add(empty,text(trash?"Kỷ niệm đã xóa vẫn có thể khôi phục.":"Viết vài dòng hoặc lưu ảnh từ chuyến đi. Nhật ký hoạt động khi mất mạng.",13,R.color.gs_text_secondary,false),6);add(content,empty,10);return;
        }
        add(content,text(entries.size()+" kỷ niệm · Theo ngày trải nghiệm",12,R.color.gs_text_muted,false),8);
        recycler=new RecyclerView(this);LinearLayoutManager lm=new LinearLayoutManager(this);recycler.setLayoutManager(lm);recycler.setAdapter(new EntryAdapter(entries));content.addView(recycler,new LinearLayout.LayoutParams(-1,0,1));
        if(listPosition>=0&&listPosition<entries.size())lm.scrollToPositionWithOffset(listPosition,listOffset);
    }
    private String filterLabel(){if(filter.isEmpty())return "Tất cả";TripHubData.Stop s=findStop(filter);return s==null?"Điểm đã lưu":s.name();}
    private TripHubData.Stop findStop(String id){
        if(id==null||id.isBlank()||workspace.stops==null)return null;
        for(TripHubData.Stop s:workspace.stops)if(s!=null&&id.equals(s.id()))return s;return null;
    }
    private void pickFilter(){
        List<String> labels=new ArrayList<>(),ids=new ArrayList<>();labels.add("Tất cả");ids.add("");
        if(workspace.stops!=null)for(TripHubData.Stop s:workspace.stops)if(s!=null&&s.id()!=null&&!s.id().isBlank()){labels.add("Ngày "+s.day()+" · "+s.name());ids.add(s.id());}
        new MaterialAlertDialogBuilder(this).setTitle("Lọc theo điểm dừng").setSingleChoiceItems(labels.toArray(new String[0]),ids.indexOf(filter),(d,w)->{filter=ids.get(w);listPosition=0;listOffset=0;d.dismiss();showList();}).setNegativeButton("Đóng",null).show();
    }
    private void startNew(){
        rememberList();if(state.entries.size()>=TripJournal.MAX_ENTRIES){toast("Đã đạt giới hạn 200 kỷ niệm. Hãy dọn mục đã xóa.");return;}
        if(state.draft!=null){new MaterialAlertDialogBuilder(this).setTitle("Còn bản nháp chưa lưu").setMessage("Bạn có thể viết tiếp để không mất nội dung.").setPositiveButton("Viết tiếp",(d,w)->showEditor()).setNegativeButton("Đóng",null).show();return;}
        newDraft("");showEditor();
    }
    private void newDraft(String id){TripHubData.Stop s=findStop(id);state.draft=TripJournal.fresh(TripJournal.today(System.currentTimeMillis()),s==null?"":id,s==null?"":s.name(),System.currentTimeMillis());state.notice="";saveDraft(false);}
    private void edit(TripJournal.Entry e){
        rememberList();if(state.draft!=null&&!Objects.equals(state.draft.id,e.id)){new MaterialAlertDialogBuilder(this).setTitle("Còn bản nháp chưa lưu").setMessage("Hoàn thành hoặc bỏ bản nháp trước khi sửa kỷ niệm khác.").setPositiveButton("Viết tiếp",(d,w)->showEditor()).setNegativeButton("Đóng",null).show();return;}
        if(state.draft==null){state.draft=TripJournal.copy(e);saveDraft(false);}showEditor();
    }
    private void closeEditor(){if(loading){toast("Đang lưu ảnh, vui lòng đợi.");return;}if(!saveDraft(true))return;handler.removeCallbacks(flush);showList();}
    private void discardDraft(){
        if(loading)return;new MaterialAlertDialogBuilder(this).setTitle("Bỏ bản nháp?").setMessage("Nội dung chưa lưu sẽ bị bỏ. Kỷ niệm đã lưu và ảnh gốc không bị xóa.").setNegativeButton("Giữ lại",null).setPositiveButton("Bỏ nháp",(d,w)->{
            TripJournal.State old=state,next=copy(state);List<String> uris=new ArrayList<>(next.pendingOwnedUris);next.draft=null;next.pendingUris.clear();next.pendingOwnedUris.clear();next.pendingEntryId="";next.notice="";
            if(write(next)){release(uris);cleanup(old,next);handler.removeCallbacks(flush);showList();}
        }).show();
    }
    private void showEditor(){
        if(state.draft==null){showList();return;}
        editing=true;shell("Kỷ niệm",this::closeEditor);LinearLayout form=column();
        ScrollView scroll=new ScrollView(this);scroll.addView(form);content.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        add(form,text("Nhật ký riêng · được lưu trên thiết bị",12,R.color.gs_text_muted,false),0);
        status=text(state.notice,12,R.color.gs_status_pending_text,false);add(form,status,5);
        TripJournal.Entry e=state.draft;
        dateButton=text(dayDisplay(e.date)+"   ›",15,R.color.gs_primary,true);dateButton.setGravity(Gravity.CENTER_VERTICAL);dateButton.setMinHeight(dp(48));dateButton.setOnClickListener(v->pickDate());add(form,dateButton,3);
        stopButton=text(stopLabel()+"   ›",14,R.color.gs_primary,false);stopButton.setGravity(Gravity.CENTER_VERTICAL);stopButton.setMinHeight(dp(48));stopButton.setOnClickListener(v->pickStop());add(form,stopButton,0);
        moodButton=text("Cảm xúc: "+(e.mood.isBlank()?"Không chọn":e.mood)+"   ›",14,R.color.gs_primary,false);moodButton.setMinHeight(dp(48));moodButton.setGravity(Gravity.CENTER_VERTICAL);moodButton.setOnClickListener(v->pickMood());add(form,moodButton,0);
        title=new EditText(this);title.setTextSize(17);title.setSingleLine(true);title.setHint("Tiêu đề (tùy chọn)");title.setTextColor(getColor(R.color.gs_text_primary));title.setFilters(new InputFilter[]{new InputFilter.LengthFilter(TripJournal.MAX_TITLE)});title.setText(e.title);add(form,title,8);
        body=new EditText(this);body.setTextSize(15);body.setGravity(Gravity.TOP|Gravity.START);body.setHint("Bạn muốn ghi nhớ điều gì?");body.setTextColor(getColor(R.color.gs_text_primary));body.setMinLines(5);body.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE|android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);body.setFilters(new InputFilter[]{new InputFilter.LengthFilter(TripJournal.MAX_BODY)});body.setText(e.body);add(form,body,8);
        TextWatcher watcher=new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){}
            public void afterTextChanged(Editable a){if(!loading&&editing&&state.draft!=null){state.draft.title=title.getText().toString();state.draft.body=body.getText().toString();handler.removeCallbacks(flush);handler.postDelayed(flush,350);}}
        };title.addTextChangedListener(watcher);body.addTextChangedListener(watcher);
        pictures=column();add(form,pictures,10);renderPictures();
        LinearLayout bottom=row();MaterialButton drop=button("Bỏ nháp",this::discardDraft);bottom.addView(drop,new LinearLayout.LayoutParams(0,-2,1));MaterialButton save=button("Lưu kỷ niệm",this::commitEntry);bottom.addView(save,new LinearLayout.LayoutParams(0,-2,1));add(content,bottom,4);
        if(loading){title.setEnabled(false);body.setEnabled(false);dateButton.setEnabled(false);stopButton.setEnabled(false);moodButton.setEnabled(false);drop.setEnabled(false);save.setEnabled(false);status.setText("Đang nhập ảnh. Bản nháp chữ đã được lưu.");}
    }
    private boolean saveDraft(boolean notify){
        if(state==null||state.draft==null||loading||corrupt)return !loading&&!corrupt;
        if(!workspace.isCurrent(this))return false;
        handler.removeCallbacks(flush);
        if(editing&&title!=null&&body!=null){state.draft.title=title.getText().toString();state.draft.body=body.getText().toString();}
        boolean ok=workspace.write(TripJournal.KIND,state);
        if(!ok){if(status!=null)status.setText("Chưa lưu được bản nháp. Hãy thử lại.");if(notify)toast("Chưa lưu được, vui lòng thử lại.");}
        return ok;
    }
    private void commitEntry(){
        if(loading||!saveDraft(true))return;
        String error=TripJournal.error(state.draft);if(!error.isBlank()){toast(error);return;}
        if(!state.pendingUris.isEmpty()){toast("Hãy tiếp tục nhập ảnh đang chờ hoặc bỏ chúng trước khi lưu.");return;}
        if(TripJournal.outside(state.draft.date,workspace.startDate,workspace.endDate))new MaterialAlertDialogBuilder(this).setTitle("Ngày ngoài lịch chuyến đi").setMessage("Bạn vẫn có thể lưu kỷ niệm chuẩn bị hoặc trở về.").setNegativeButton("Sửa ngày",null).setPositiveButton("Vẫn lưu",(d,w)->commitNow()).show();
        else commitNow();
    }
    private void commitNow(){
        TripJournal.State old=state,next=copy(state);
        if(!TripJournal.commit(next,next.draft,System.currentTimeMillis())){toast("Không thể lưu. Kiểm tra giới hạn nhật ký.");return;}
        if(write(next)){cleanup(old,next);handler.removeCallbacks(flush);editing=false;toast("Đã lưu riêng trên máy.");showList();}
    }
    private String dayDisplay(String raw){if(!TripJournal.date(raw))return "Chọn ngày";return raw.substring(8,10)+"/"+raw.substring(5,7)+"/"+raw.substring(0,4);}
    private void pickDate(){
        if(loading)return;String raw=state.draft.date;if(!TripJournal.date(raw))raw=TripJournal.today(System.currentTimeMillis());
        new DatePickerDialog(this,(v,y,m,d)->{state.draft.date=String.format(Locale.ROOT,"%04d-%02d-%02d",y,m+1,d);dateButton.setText(dayDisplay(state.draft.date)+"   ›");saveDraft(false);},Integer.parseInt(raw.substring(0,4)),Integer.parseInt(raw.substring(5,7))-1,Integer.parseInt(raw.substring(8))).show();
    }
    private String stopLabel(){
        TripJournal.Entry d=state.draft;if(d.stopId.isBlank())return "Điểm dừng: Không liên kết";
        TripHubData.Stop s=findStop(d.stopId);return "Điểm dừng: "+(s==null?d.stopName+" (đã lưu)":s.name());
    }
    private void pickStop(){
        if(loading)return;List<String> labels=new ArrayList<>(),ids=new ArrayList<>(),snapshots=new ArrayList<>();
        labels.add("Không liên kết");ids.add("");snapshots.add("");
        if(workspace.stops!=null)for(TripHubData.Stop s:workspace.stops)if(s!=null&&s.id()!=null&&!s.id().isBlank()){labels.add("Ngày "+s.day()+" · "+s.name());ids.add(s.id());snapshots.add(s.name());}
        new MaterialAlertDialogBuilder(this).setTitle("Gắn với điểm dừng").setSingleChoiceItems(labels.toArray(new String[0]),ids.indexOf(state.draft.stopId),(d,w)->{state.draft.stopId=ids.get(w);state.draft.stopName=snapshots.get(w);stopButton.setText(stopLabel()+"   ›");saveDraft(false);d.dismiss();}).setNegativeButton("Đóng",null).show();
    }
    private void pickMood(){
        if(loading)return;String[] values={"","Vui vẻ","Bình yên","Hào hứng","Bất ngờ","Mệt mỏi"};String[] labels=values.clone();labels[0]="Không chọn";
        new MaterialAlertDialogBuilder(this).setTitle("Cảm xúc của bạn").setSingleChoiceItems(labels,Arrays.asList(values).indexOf(state.draft.mood),(d,w)->{state.draft.mood=values[w];moodButton.setText("Cảm xúc: "+labels[w]+"   ›");saveDraft(false);d.dismiss();}).setNegativeButton("Đóng",null).show();
    }
    private void renderPictures(){
        pictures.removeAllViews();TripJournal.Entry e=state.draft;if(e==null)return;
        add(pictures,text("Ảnh kỷ niệm · "+e.media.size()+"/"+TripJournal.MAX_IMAGES,14,R.color.gs_text_primary,true),0);
        add(pictures,text("Mỗi ảnh tối đa 24 MB đầu vào. Bản sao được tối ưu, không đổi ảnh gốc.",12,R.color.gs_text_muted,false),3);
        for(int i=0;i<e.media.size();i++){
            TripJournal.Media m=e.media.get(i);final int index=i;LinearLayout line=row();line.addView(thumb(m,76),new LinearLayout.LayoutParams(dp(76),dp(76)));
            if(!loading){
                LinearLayout actions=row();MaterialButton left=button("‹",()->movePhoto(index,-1)),right=button("›",()->movePhoto(index,1));left.setContentDescription("Di chuyển ảnh về trước");right.setContentDescription("Di chuyển ảnh về sau");
                left.setEnabled(index>0);right.setEnabled(index+1<e.media.size());actions.addView(left,new LinearLayout.LayoutParams(0,-2,1));actions.addView(right,new LinearLayout.LayoutParams(0,-2,1));actions.addView(button("Xóa",()->removePhoto(m.id)),new LinearLayout.LayoutParams(0,-2,1));
                LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.leftMargin=dp(10);line.addView(actions,lp);
            }add(pictures,line,8);
        }
        if(!state.pendingUris.isEmpty()&&!loading){
            add(pictures,text("Còn "+state.pendingUris.size()+" ảnh chờ nhập.",13,R.color.gs_status_pending_text,true),5);
            LinearLayout pending=row();pending.addView(button("Tiếp tục nhập",this::startImport),new LinearLayout.LayoutParams(0,-2,1));pending.addView(button("Bỏ ảnh chờ",this::dropPending),new LinearLayout.LayoutParams(0,-2,1));add(pictures,pending,3);
        }
        if(!loading&&e.media.size()<TripJournal.MAX_IMAGES&&state.pendingUris.isEmpty()){
            LinearLayout buttons=row();
            buttons.addView(button("+ Chọn ảnh",()->{if(saveDraft(true))try{picker.launch(new String[]{"image/*"});}catch(ActivityNotFoundException ex){toast("Thiết bị không có trình chọn ảnh.");}}),new LinearLayout.LayoutParams(0,-2,1));
            buttons.addView(button("Chụp nhanh",()->{if(saveDraft(true))try{camera.launch(null);}catch(ActivityNotFoundException ex){toast("Thiết bị không hỗ trợ chụp ảnh.");}}),new LinearLayout.LayoutParams(0,-2,1));add(pictures,buttons,6);
        }
    }
    private ImageView thumb(TripJournal.Media m,int size){
        ImageView photo=new ImageView(this);photo.setScaleType(ImageView.ScaleType.CENTER_CROP);photo.setBackgroundColor(getColor(R.color.gs_surface_subtle));photo.setContentDescription("Mở ảnh kỷ niệm");
        Glide.with(this).load(media.thumbnail(m.id)).override(dp(size),dp(size)).centerCrop().error(android.R.drawable.ic_menu_report_image).into(photo);photo.setOnClickListener(v->preview(m));return photo;
    }
    private void preview(TripJournal.Media m){
        if(!workspace.isCurrent(this))return;ImageView large=new ImageView(this);large.setAdjustViewBounds(true);large.setScaleType(ImageView.ScaleType.FIT_CENTER);large.setMinimumHeight(dp(240));
        Glide.with(this).load(media.image(m.id)).override(1200,1200).fitCenter().error(android.R.drawable.ic_menu_report_image).into(large);
        androidx.appcompat.app.AlertDialog dlg=new MaterialAlertDialogBuilder(this).setTitle("Ảnh riêng").setView(large).setMessage("Nếu ảnh không còn trên máy, hãy chọn lại từ thư viện.").setPositiveButton("Đóng",null).create();
        dlg.setOnDismissListener(d->{if(!isDestroyed())Glide.with(this).clear(large);});dlg.show();
    }
    private void movePhoto(int index,int delta){
        if(loading)return;int next=index+delta;if(next<0||next>=state.draft.media.size())return;
        Collections.swap(state.draft.media,index,next);if(!saveDraft(true)){Collections.swap(state.draft.media,index,next);return;}renderPictures();
    }
    private void removePhoto(String id){
        if(loading)return;TripJournal.State old=copy(state);state.draft.media.removeIf(m->id.equals(m.id));
        if(saveDraft(true)){cleanup(old,state);renderPictures();}else state=old;
    }
    private void cleanup(TripJournal.State old,TripJournal.State next){
        Set<String> removed=TripJournal.references(old);removed.removeAll(TripJournal.references(next));if(removed.isEmpty())return;
        MEDIA.execute(()->{TripJournal.State current=workspace.read(TripJournal.KIND,TripJournal.State.class);if(current!=null){Set<String> refs=TripJournal.references(TripJournal.normalize(current));for(String id:removed)media.discard(id,refs);}});
    }
    private void receiveUris(List<Uri> uris){
        if(uris==null||uris.isEmpty()||workspace==null||state==null||state.draft==null||!workspace.isCurrent(this)||loading)return;
        int room=TripJournal.MAX_IMAGES-state.draft.media.size();LinkedHashSet<String> accepted=new LinkedHashSet<>(),owned=new LinkedHashSet<>();
        for(Uri uri:uris){if(accepted.size()>=room)break;if(uri==null||!"content".equals(uri.getScheme()))continue;
            if(accepted.add(uri.toString())){boolean already=false;for(UriPermission p:getContentResolver().getPersistedUriPermissions())if(p.isReadPermission()&&uri.equals(p.getUri())){already=true;break;}if(!already)try{getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);owned.add(uri.toString());}catch(RuntimeException ignored){}}
        }
        if(accepted.isEmpty()){toast("Không có ảnh hợp lệ được chọn.");return;}
        if(uris.size()>room)toast("Chỉ nhập tối đa "+room+" ảnh còn lại.");
        state.pendingUris=new ArrayList<>(accepted);state.pendingOwnedUris=new ArrayList<>(owned);state.pendingEntryId=state.draft.id;state.notice="";
        if(!saveDraft(true)){release(state.pendingOwnedUris);state.pendingUris.clear();state.pendingOwnedUris.clear();state.pendingEntryId="";return;}editing=true;startImport();
    }
    private void dropPending(){
        List<String> uris=new ArrayList<>(state.pendingUris),owned=new ArrayList<>(state.pendingOwnedUris);state.pendingUris.clear();state.pendingOwnedUris.clear();state.pendingEntryId="";state.notice="";
        if(saveDraft(true)){release(owned);showEditor();}else{state.pendingUris=uris;state.pendingOwnedUris=owned;state.pendingEntryId=state.draft.id;}
    }
    private void release(List<String> uris){
        for(String raw:uris)try{getContentResolver().releasePersistableUriPermission(Uri.parse(raw),Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(RuntimeException ignored){}
    }
    private void startImport(){
        if(loading||state.draft==null||state.pendingUris.isEmpty()||!saveDraft(true))return;
        if(!JOBS.add(jobKey)){loading=true;showEditor();watch();return;}
        loading=true;showEditor();watch();
        MEDIA.execute(()->{
            int imported=0,failed=0;String error="";
            try{
                while(workspace.isCurrent(this)){
                    TripJournal.State data=workspace.read(TripJournal.KIND,TripJournal.State.class);
                    if(data==null){error="Không đọc được bản nháp ảnh.";break;}data=TripJournal.normalize(data);
                    if(data.draft==null||data.pendingUris.isEmpty())break;
                    String raw=data.pendingUris.get(0);TripJournal.Media item=null;
                    if(data.draft.media.size()<TripJournal.MAX_IMAGES){try{item=media.importUri(Uri.parse(raw));}catch(IOException|RuntimeException ex){failed++;}}else failed++;
                    if(!workspace.isCurrent(this)){if(item!=null)media.discard(item.id,TripJournal.references(data));break;}
                    boolean owned=data.pendingOwnedUris.remove(raw);data.pendingUris.remove(0);if(data.pendingUris.isEmpty())data.pendingEntryId="";
                    if(item!=null)data.draft.media.add(item);
                    data.notice=failed>0?"Một số ảnh không nhập được. Hãy chọn lại ảnh nhỏ hơn hoặc kiểm tra quyền truy cập.":"";
                    if(!workspace.write(TripJournal.KIND,data)){
                        if(item!=null)media.discard(item.id,Collections.emptySet());error="Chưa lưu được ảnh. Danh sách ảnh chờ vẫn còn.";break;
                    }
                    if(owned)release(Collections.singletonList(raw));if(item!=null)imported++;
                }
                if(error.isBlank()&&failed>0)error="Đã nhập "+imported+" ảnh, "+failed+" ảnh chưa nhập được.";
                else if(error.isBlank()&&imported>0)error="Đã lưu "+imported+" ảnh riêng trên máy.";
            }catch(RuntimeException ex){error="Không nhập được ảnh. Bản nháp vẫn được giữ.";}
            finally{if(!error.isBlank())JOB_ERRORS.put(jobKey,error);JOBS.remove(jobKey);}
        });
    }
    private void receiveCamera(Bitmap image){
        if(image==null)return;
        if(workspace==null||state==null||state.draft==null||!workspace.isCurrent(this)||state.draft.media.size()>=TripJournal.MAX_IMAGES){image.recycle();return;}
        if(!saveDraft(true)||!JOBS.add(jobKey)){image.recycle();return;}
        editing=true;loading=true;showEditor();watch();final String draftId=state.draft.id;
        MEDIA.execute(()->{
            String error="Đã lưu ảnh chụp nhanh.";TripJournal.Media item=null;
            try{
                item=media.save(image);TripJournal.State next=workspace.read(TripJournal.KIND,TripJournal.State.class);
                if(next==null||next.draft==null||!draftId.equals(next.draft.id)||!workspace.isCurrent(this)||next.draft.media.size()>=TripJournal.MAX_IMAGES)throw new IOException("Bản nháp đã thay đổi.");
                next.draft.media.add(item);if(!workspace.write(TripJournal.KIND,next))throw new IOException("Chưa lưu được ảnh.");
            }catch(IOException|RuntimeException ex){if(item!=null)media.discard(item.id,Collections.emptySet());error="Không lưu được ảnh chụp. Bản nháp vẫn còn.";}
            finally{image.recycle();JOB_ERRORS.put(jobKey,error);JOBS.remove(jobKey);}
        });
    }
    private void watch(){handler.removeCallbacks(watchJob);handler.postDelayed(watchJob,350);}
    private void entryActions(TripJournal.Entry e,View anchor){
        PopupMenu menu=new PopupMenu(this,anchor);
        if(trash){
            menu.getMenu().add("Khôi phục").setOnMenuItemClickListener(i->{mutateEntry(e,"restore");return true;});
            menu.getMenu().add("Xóa vĩnh viễn").setOnMenuItemClickListener(i->{new MaterialAlertDialogBuilder(this).setTitle("Xóa vĩnh viễn kỷ niệm?").setMessage("Bản ghi và bản sao ảnh riêng sẽ bị dọn. Ảnh gốc trong thư viện không đổi.").setPositiveButton("Xóa",(d,w)->mutateEntry(e,"purge")).setNegativeButton("Hủy",null).show();return true;});
        }else{
            menu.getMenu().add("Sửa kỷ niệm").setOnMenuItemClickListener(i->{edit(e);return true;});
            menu.getMenu().add("Xuất bản sao riêng").setOnMenuItemClickListener(i->{chooseExport(e);return true;});
            if(groupPanel!=null)menu.getMenu().add("Chia sẻ nhóm").setOnMenuItemClickListener(i->{groupPanel.share(e);return true;});
            menu.getMenu().add("Đưa vào Đã xóa").setOnMenuItemClickListener(i->{mutateEntry(e,"delete");return true;});
        }menu.show();
    }
    private void chooseExport(TripJournal.Entry e){
        ArrayList<String> chosen=new ArrayList<>();
        MaterialAlertDialogBuilder dialog=new MaterialAlertDialogBuilder(this).setTitle("Xuất bản sao riêng");
        if(e.media.isEmpty())dialog.setMessage("Xuất nội dung của kỷ niệm đã chọn thành tệp ZIP. Bạn tự chọn nơi lưu.");
        else{
            String[] labels=new String[e.media.size()];boolean[] checked=new boolean[labels.length];
            for(int i=0;i<labels.length;i++)labels[i]="Kèm ảnh "+(i+1);
            dialog.setMultiChoiceItems(labels,checked,(d,w,on)->{String id=e.media.get(w).id;if(on)chosen.add(id);else chosen.remove(id);});
        }
        dialog.setNegativeButton("Hủy",null).setPositiveButton("Chọn nơi lưu",(d,w)->{
            exportEntryId=e.id;exportMediaIds=new ArrayList<>(chosen);try{exportPicker.launch("greensteps-ky-niem-"+e.date+".zip");}catch(ActivityNotFoundException ex){toast("Thiết bị không có trình lưu tệp.");}
        }).show();
    }
    private void receiveExport(Uri target){
        String id=exportEntryId;ArrayList<String> selected=new ArrayList<>(exportMediaIds);exportEntryId="";exportMediaIds.clear();
        if(target==null||state==null||workspace==null||!workspace.isCurrent(this))return;
        TripJournal.Entry entry=TripJournal.copy(TripJournal.find(state,id));
        if(entry==null||entry.deletedAt!=0){toast("Kỷ niệm không còn khả dụng.");return;}
        // The user must explicitly select each photo. Only original normalized copies already stored here are read.
        ArrayList<String> chosen=new ArrayList<>();for(TripJournal.Media m:entry.media)if(selected.contains(m.id))chosen.add(m.id);
        MEDIA.execute(()->{
            String result;
            try{
                if(!workspace.isCurrent(this))throw new IOException("Phiên đăng nhập thay đổi.");
                for(String photo:chosen){File image=media.image(photo);if(image==null||!image.isFile())throw new IOException("Không tìm thấy ảnh đã chọn; hãy thử lại hoặc xuất riêng nội dung.");}
                if(!workspace.isCurrent(this))throw new IOException("Phiên đăng nhập thay đổi.");
                java.io.OutputStream raw=getContentResolver().openOutputStream(target,"w");
                if(raw==null)throw new IOException("Không thể mở tệp đích.");
                try(java.util.zip.ZipOutputStream out=new java.util.zip.ZipOutputStream(raw)){
                    java.util.zip.ZipEntry note=new java.util.zip.ZipEntry("ky-niem.txt");note.setTime(0);out.putNextEntry(note);
                    String text="GREENSTEPS - Kỷ niệm riêng\nNgày: "+entry.date+"\n"+entry.title+"\n"+entry.body+"\nCảm xúc: "+entry.mood+"\nĐiểm dừng: "+entry.stopName+"\n";
                    out.write(text.getBytes(java.nio.charset.StandardCharsets.UTF_8));out.closeEntry();
                    byte[] buf=new byte[32768];int index=1;
                    for(String photo:chosen){
                        if(!workspace.isCurrent(this))throw new IOException("Phiên đăng nhập thay đổi.");
                        java.util.zip.ZipEntry part=new java.util.zip.ZipEntry(String.format(Locale.ROOT,"anh-%02d.jpg",index++));part.setTime(0);out.putNextEntry(part);
                        try(java.io.InputStream in=new java.io.FileInputStream(media.image(photo))){int n;while((n=in.read(buf))!=-1){if(!workspace.isCurrent(this))throw new IOException("Phiên đăng nhập thay đổi.");out.write(buf,0,n);}}out.closeEntry();
                    }
                }
                result="Đã xuất bản sao riêng · "+chosen.size()+" ảnh đã chọn.";
            }catch(IOException|RuntimeException ex){result="Chưa xuất được đầy đủ. Tệp vừa chọn có thể chưa hoàn chỉnh; hãy thử lại.";}
            String message=result;runOnUiThread(()->{if(!isDestroyed()&&!isFinishing())toast(message);});
        });
    }
    private void mutateEntry(TripJournal.Entry e,String action){
        if(loading)return;if(state.draft!=null&&e.id.equals(state.draft.id)){toast("Hãy lưu hoặc bỏ bản nháp trước khi xóa kỷ niệm này.");return;}
        rememberList();TripJournal.State old=state,next=copy(state);boolean ok;
        switch(action){case "restore":ok=TripJournal.restore(next,e.id);break;case "purge":ok=TripJournal.purge(next,e.id);break;default:ok=TripJournal.delete(next,e.id,System.currentTimeMillis());}
        if(ok&&write(next)){cleanup(old,next);showList();toast(action.equals("delete")?"Đã chuyển vào Đã xóa, có thể khôi phục.":action.equals("restore")?"Đã khôi phục kỷ niệm.":"Đã xóa kỷ niệm trên máy.");}
    }
    private final class EntryAdapter extends RecyclerView.Adapter<EntryHolder>{
        final List<TripJournal.Entry> entries;EntryAdapter(List<TripJournal.Entry> entries){this.entries=entries;}
        @Override public int getItemCount(){return entries.size();}
        @Override public EntryHolder onCreateViewHolder(ViewGroup parent,int type){
            LinearLayout box=column();surface(box);RecyclerView.LayoutParams lp=new RecyclerView.LayoutParams(-1,-2);lp.bottomMargin=dp(9);box.setLayoutParams(lp);return new EntryHolder(box);
        }
        @Override public void onBindViewHolder(EntryHolder holder,int position){
            clear(holder.box);TripJournal.Entry e=entries.get(position);LinearLayout top=row();
            top.addView(text(dayDisplay(e.date),13,R.color.gs_primary,true),new LinearLayout.LayoutParams(0,-2,1));
            MaterialButton more=button("⋯",()->{});more.setContentDescription("Tùy chọn kỷ niệm");more.setOnClickListener(v->entryActions(e,v));top.addView(more,new LinearLayout.LayoutParams(dp(48),dp(48)));add(holder.box,top,0);
            if(!e.title.isBlank())add(holder.box,text(e.title,17,R.color.gs_text_primary,true),2);
            if(!e.stopId.isBlank()){TripHubData.Stop stop=findStop(e.stopId);add(holder.box,text("Điểm dừng: "+(stop==null?e.stopName+" (điểm đã lưu)":stop.name()),12,R.color.gs_text_secondary,false),3);}
            if(!e.mood.isBlank())add(holder.box,text(e.mood,12,R.color.gs_primary,false),3);
            if(!e.body.isBlank()){TextView body=text(e.body,14,R.color.gs_text_primary,false);body.setMaxLines(8);body.setEllipsize(android.text.TextUtils.TruncateAt.END);add(holder.box,body,6);}
            if(!e.media.isEmpty()){HorizontalScrollView band=new HorizontalScrollView(TripJournalActivity.this);band.setHorizontalScrollBarEnabled(false);LinearLayout photos=row();
                for(TripJournal.Media m:e.media){LinearLayout.LayoutParams pic=new LinearLayout.LayoutParams(dp(92),dp(92));pic.rightMargin=dp(7);photos.addView(thumb(m,92),pic);}band.addView(photos);add(holder.box,band,8);}
            if(!trash){holder.box.setOnClickListener(v->edit(e));holder.box.setContentDescription("Mở kỷ niệm ngày "+dayDisplay(e.date));}else{holder.box.setOnClickListener(null);holder.box.setContentDescription(null);}
        }
        @Override public void onViewRecycled(EntryHolder holder){clear(holder.box);super.onViewRecycled(holder);}
        private void clear(LinearLayout box){clearImages(box);box.removeAllViews();}
        private void clearImages(View view){if(view instanceof ImageView){if(!isDestroyed())Glide.with(TripJournalActivity.this).clear(view);}else if(view instanceof ViewGroup){ViewGroup group=(ViewGroup)view;for(int i=0;i<group.getChildCount();i++)clearImages(group.getChildAt(i));}}
    }
    private static final class EntryHolder extends RecyclerView.ViewHolder{
        final LinearLayout box;EntryHolder(LinearLayout box){super(box);this.box=box;}
    }
}
