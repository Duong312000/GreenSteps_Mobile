package com.greensteps.mobile.ui;

import android.app.DatePickerDialog;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.os.Parcelable;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.widget.CompoundButtonCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;
import com.google.gson.Gson;
import com.greensteps.mobile.R;
import com.greensteps.mobile.data.local.LocalTourDraftStore;
import com.greensteps.mobile.data.local.TripWorkspace;
import com.greensteps.mobile.data.local.TripHubCache;
import com.greensteps.mobile.data.local.TripHubData;
import com.greensteps.mobile.domain.TripChecklist;
import com.greensteps.mobile.domain.TripChecklistAssets;
import com.greensteps.mobile.domain.TripChecklist.*;
import com.greensteps.mobile.domain.TripChecklist.Filter;
import com.greensteps.mobile.util.InsetsHelper;
import com.greensteps.mobile.util.TripReminders;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.function.Consumer;

/** Preparation tools for exactly one validated trip/device scope. No shared or server writes. */
public final class TripChecklistActivity extends AppCompatActivity {
    private static final String KIND=TripChecklist.STORAGE_KIND;
    private static final int CHECKLIST_NOTIFICATION_REQUEST=39258;
    private int pendingReminderChoice=-1;
    private static final Object LOCK=new Object();
    private static final String[] FILTERS={"Tất cả","Chưa xong","Đã xong","Của tôi","Người phụ trách khác"};
    private static final TimeZone VN=TimeZone.getTimeZone("Asia/Ho_Chi_Minh");
    private TripWorkspace workspace;
    private State state;
    private Filter filter=Filter.ALL;
    private LinearLayout root,footer;
    private RecyclerView recycler;
    private ChecklistAdapter adapter;
    private MaterialButton addButton,templateButton;
    private String failure;
    private Parcelable savedListPosition;
    private Snackbar undoBar;
    private boolean changingFilter, loadingTemplates;

    @Override protected void onCreate(Bundle saved){
        super.onCreate(saved);
        workspace=TripWorkspace.open(this,getIntent());
        if(workspace==null){toast("Không còn truy cập được chuyến đi này.");finish();return;}
        if(saved!=null){try{filter=Filter.valueOf(saved.getString("filter","ALL"));}catch(Exception ignored){}
            savedListPosition=saved.getParcelable("list-position");pendingReminderChoice=saved.getInt("pendingReminderChoice",-1);}
        build();
    }
    @Override protected void onResume(){
        super.onResume();if(workspace!=null&&root!=null)load();
    }
    @Override protected void onSaveInstanceState(Bundle out){
        super.onSaveInstanceState(out);out.putString("filter",filter.name());out.putInt("pendingReminderChoice",pendingReminderChoice);
        if(recycler!=null&&recycler.getLayoutManager()!=null)
            out.putParcelable("list-position",recycler.getLayoutManager().onSaveInstanceState());
    }
    private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private LinearLayout column(){LinearLayout v=new LinearLayout(this);v.setOrientation(LinearLayout.VERTICAL);return v;}
    private LinearLayout row(){LinearLayout v=new LinearLayout(this);v.setOrientation(LinearLayout.HORIZONTAL);v.setGravity(Gravity.CENTER_VERTICAL);return v;}
    private TextView label(String value,float size,int color,boolean bold){
        TextView t=new TextView(this);t.setText(value);t.setTextSize(size);t.setTextColor(getColor(color));
        if(bold)t.setTypeface(t.getTypeface(),android.graphics.Typeface.BOLD);return t;
    }
    private MaterialButton button(String text,boolean primary){
        MaterialButton b=primary?new CinematicButton(this):new CinematicButton(this,null,com.google.android.material.R.attr.materialButtonOutlinedStyle);
        b.setText(text);b.setAllCaps(false);b.setMinHeight(dp(48));b.setMinimumHeight(dp(48));
        b.setInsetTop(dp(3));b.setInsetBottom(dp(3));b.setTextSize(13);
        if(primary){b.setBackgroundTintList(ColorStateList.valueOf(getColor(R.color.gs_primary)));b.setTextColor(getColor(R.color.gs_on_primary));}
        else {b.setTextColor(getColor(R.color.gs_primary));b.setStrokeColor(ColorStateList.valueOf(getColor(R.color.gs_border_hairline)));}
        return b;
    }
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    private void build(){
        root=column();root.setBackgroundColor(getColor(R.color.gs_bg_canvas));
        InsetsHelper.applyTopAndBottomInsets(root);
        LinearLayout toolbar=row();toolbar.setBackgroundColor(getColor(R.color.gs_bg_primary));toolbar.setPadding(dp(8),dp(4),dp(12),dp(4));
        ImageButton back=new ImageButton(this);back.setImageResource(R.drawable.ic_arrow_back);back.setImageTintList(ColorStateList.valueOf(getColor(R.color.gs_primary)));
        back.setContentDescription("Quay lại");back.setBackgroundResource(android.R.drawable.list_selector_background);
        toolbar.addView(back,new LinearLayout.LayoutParams(dp(48),dp(48)));back.setOnClickListener(v->finish());
        TextView title=label("Chuẩn bị chuyến đi",19,R.color.gs_text_primary,true);
        toolbar.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        MaterialButton actions=button("⋮",false);actions.setContentDescription("Thêm lựa chọn checklist");
        toolbar.addView(actions,new LinearLayout.LayoutParams(dp(52),dp(52)));actions.setOnClickListener(this::mainMenu);
        root.addView(toolbar,new LinearLayout.LayoutParams(-1,-2));
        recycler=new RecyclerView(this);recycler.setClipToPadding(false);recycler.setPadding(dp(14),dp(8),dp(14),dp(12));
        recycler.setLayoutManager(new LinearLayoutManager(this));adapter=new ChecklistAdapter();recycler.setAdapter(adapter);
        root.addView(recycler,new LinearLayout.LayoutParams(-1,0,1));
        footer=row();footer.setBackgroundColor(getColor(R.color.gs_bg_primary));footer.setPadding(dp(12),dp(5),dp(12),dp(5));
        templateButton=button("Gợi ý hành lý",false);addButton=button("+ Thêm mục",true);
        if(getResources().getConfiguration().fontScale>1.2f){footer.setOrientation(LinearLayout.VERTICAL);
            footer.addView(templateButton,new LinearLayout.LayoutParams(-1,-2));footer.addView(addButton,new LinearLayout.LayoutParams(-1,-2));}
        else {LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.rightMargin=dp(6);footer.addView(templateButton,lp);footer.addView(addButton,new LinearLayout.LayoutParams(0,-2,1));}
        templateButton.setOnClickListener(v->showTemplates());addButton.setOnClickListener(v->showEditor(null));
        root.addView(footer,new LinearLayout.LayoutParams(-1,-2));setContentView(root);
    }

    private void load(){
        if(!workspace.isCurrent(this)){toast("Tài khoản đã thay đổi. Hãy mở chuyến đi lại.");finish();return;}
        synchronized(LOCK){
            failure=null;
            State loaded=workspace.read(KIND,State.class);
            if(loaded==null&&workspace.exists(KIND)){state=null;failure="Không đọc được dữ liệu chuẩn bị đã lưu. Thử tải lại; không tạo danh sách thay thế.";render(false);return;}
            try{
                loaded=loaded==null?new State():loaded;TripChecklist.validate(loaded);
                if(workspace.local&&!loaded.legacyMigrated){
                    // Old key lacked account scope, so import only device-local drafts.
                    String old=getSharedPreferences("greensteps_trip_notebook",MODE_PRIVATE)
                            .getString("notes:"+workspace.id,null);
                    LegacyNotebook legacy=null;
                    if(old!=null&&!old.trim().isEmpty()){
                        legacy=new Gson().fromJson(old,LegacyNotebook.class);
                        if(legacy==null)throw new IllegalArgumentException("Không đọc được sổ tay cũ. Bản gốc vẫn còn nguyên.");
                    }
                    State migrated=TripChecklist.migrate(loaded,legacy);migrated.revision=loaded.revision+1;
                    if(!workspace.write(KIND,migrated))throw new IllegalStateException("Chưa lưu được dữ liệu chuyển từ sổ tay. Bản gốc vẫn giữ nguyên.");
                    loaded=migrated;
                }
                state=loaded;
            }catch(RuntimeException e){state=null;failure=message(e,"Không đọc được checklist. Dữ liệu cũ chưa bị sửa.");}
        }
        if(state!=null&&!TripReminders.refreshChecklist(this,workspace.local,reminderScope(),workspace.id,state))toast("Chưa cập nhật được nhắc hạn.");
        render(false);
    }
    private static String message(Throwable e,String fallback){
        // Never display parser stack traces or raw data.
        return e instanceof IllegalArgumentException && e.getClass()==IllegalArgumentException.class
                &&e.getMessage()!=null&&!e.getMessage().isBlank()?e.getMessage():fallback;
    }
    /** Serialize read/revision-check/write across activity instances; never overwrite stale storage. */
    private boolean change(Consumer<State> operation,String notice,boolean undo){
        return saveReplacement(operation,notice,undo);
    }
    private boolean saveReplacement(Consumer<State> operation,String notice,boolean undo){
        if(state==null||isFinishing())return false;
        if(!workspace.isCurrent(this)){toast("Tài khoản đã thay đổi. Không lưu thay đổi.");finish();return false;}
        State previous,newState;
        synchronized(LOCK){
            State current=workspace.read(KIND,State.class);
            if(current==null&&workspace.exists(KIND)){toast("Không đọc được bản lưu. Chưa lưu thay đổi.");return false;}
            if(current==null)current=new State();
            if(current.revision!=state.revision){
                try{TripChecklist.validate(current);state=current;render(false);}catch(RuntimeException ex){state=null;failure="Bản lưu không hợp lệ.";render(false);}
                toast("Danh sách vừa thay đổi. Hãy thử thao tác lại.");return false;
            }
            previous=state.copy();newState=state.copy();
            try{operation.accept(newState);TripChecklist.validate(newState);}
            catch(RuntimeException ex){toast(message(ex,"Không thể cập nhật mục này."));return false;}
            newState.revision=state.revision+1;
            if(!workspace.isCurrent(this)||!workspace.write(KIND,newState)){toast("Chưa lưu được. Dữ liệu trước vẫn được giữ.");return false;}
            state=newState;
        }
        if(!TripReminders.refreshChecklist(this,workspace.local,reminderScope(),workspace.id,state))toast("Đã lưu checklist, chưa cập nhật được nhắc hạn.");
        if(undoBar!=null)undoBar.dismiss();render(false);
        if(notice!=null&&!notice.isEmpty()){
            if(undo){
                final long expect=state.revision;
                undoBar=Snackbar.make(root,notice,Snackbar.LENGTH_LONG).setAnchorView(footer).setAction("Hoàn tác",v->{
                    if(state==null||state.revision!=expect){toast("Danh sách đã đổi nên không thể hoàn tác thao tác này.");return;}
                    change(next->{State snapshot=previous.copy();next.items=snapshot.items;next.note=snapshot.note;next.legacyMigrated=snapshot.legacyMigrated;},"Đã hoàn tác",false);
                });
                undoBar.show();
            } else toast(notice);
        }
        return true;
    }
    private String today(){SimpleDateFormat f=new SimpleDateFormat("yyyy-MM-dd",Locale.ROOT);f.setTimeZone(VN);return f.format(new Date());}
    private static String shownDate(String d){
        if(d==null||d.length()!=10||!TripChecklist.validDate(d))return d==null?"":d;
        return d.substring(8,10)+"/"+d.substring(5,7)+"/"+d.substring(0,4);
    }
    private int tripDays(){
        try{
            if(workspace.startDate==null||workspace.endDate==null||workspace.startDate.length()<10||workspace.endDate.length()<10)return Math.max(1,workspace.days);
            String a=workspace.startDate.substring(0,10),b=workspace.endDate.substring(0,10);
            Calendar start=SchedulePlanningTools.date(a),end=SchedulePlanningTools.date(b);
            if(start==null||end==null)return Math.max(1,workspace.days);
            return (int)Math.max(1,Math.min(30,(end.getTimeInMillis()-start.getTimeInMillis())/86400000L+1));
        }catch(RuntimeException e){return 1;}
    }
    private String dateHint(){
        String a=workspace.startDate,b=workspace.endDate;
        if(a!=null&&a.length()>=10&&TripChecklist.validDate(a.substring(0,10))){
            String start=shownDate(a.substring(0,10));
            if(b!=null&&b.length()>=10&&TripChecklist.validDate(b.substring(0,10)))return start+" – "+shownDate(b.substring(0,10));
            return "Từ "+start;
        }
        return "Chưa xác định ngày đi";
    }

    private static final class Line {
        static final int HEADER=0,GROUP=1,ITEM=2,EMPTY=3;
        final int type;final String value;final Item item;
        Line(int type,String value,Item item){this.type=type;this.value=value;this.item=item;}
    }
    private void render(boolean top){
        if(adapter==null)return;
        Parcelable position=top?null:savedListPosition!=null?savedListPosition:recycler.getLayoutManager().onSaveInstanceState();
        savedListPosition=null;
        adapter.lines.clear();adapter.lines.add(new Line(Line.HEADER,null,null));
        if(state!=null){
            Map<String,List<Item>> grouped=new LinkedHashMap<>();
            for(Item i:state.items)if(TripChecklist.visible(i,filter))
                grouped.computeIfAbsent(i.category,k->new ArrayList<>()).add(i.copy());
            for(Map.Entry<String,List<Item>> entry:grouped.entrySet()){
                adapter.lines.add(new Line(Line.GROUP,entry.getKey(),null));
                for(Item i:entry.getValue())adapter.lines.add(new Line(Line.ITEM,null,i));
            }
            if(grouped.isEmpty())adapter.lines.add(new Line(Line.EMPTY,TripChecklist.activeCount(state)==0?
                    "Chưa có danh sách. Thêm việc của bạn hoặc xem gợi ý hành lý để chọn những mục phù hợp.":
                    "Không có mục phù hợp với bộ lọc này.",null));
        }
        adapter.notifyDataSetChanged();
        addButton.setEnabled(state!=null);templateButton.setEnabled(state!=null&&!loadingTemplates);
        if(top)recycler.scrollToPosition(0);
        else if(position!=null)recycler.getLayoutManager().onRestoreInstanceState(position);
    }
    private class ChecklistAdapter extends RecyclerView.Adapter<ChecklistAdapter.Holder>{
        final List<Line> lines=new ArrayList<>();
        class Holder extends RecyclerView.ViewHolder{
            final LinearLayout box;Holder(LinearLayout box){super(box);this.box=box;}
        }
        @Override public int getItemCount(){return lines.size();}
        @Override public int getItemViewType(int position){return lines.get(position).type;}
        @Override public Holder onCreateViewHolder(ViewGroup parent,int viewType){
            LinearLayout box=column();box.setLayoutParams(new RecyclerView.LayoutParams(-1,-2));return new Holder(box);
        }
        @Override public void onBindViewHolder(Holder holder,int position){
            LinearLayout box=holder.box;box.removeAllViews();box.setPadding(0,0,0,0);box.setBackground(null);
            Line line=lines.get(position);
            switch(line.type){
                case Line.HEADER:bindHeader(box);break;
                case Line.GROUP:bindGroup(box,line.value);break;
                case Line.ITEM:bindItem(box,line.item);break;
                case Line.EMPTY:
                    TextView empty=label(line.value,15,R.color.gs_text_muted,false);
                    empty.setPadding(dp(12),dp(35),dp(12),dp(28));empty.setGravity(Gravity.CENTER);box.addView(empty);break;
            }
        }
    }
    private void bindHeader(LinearLayout box){
        box.setBackgroundResource(R.drawable.gs_paper);box.setPadding(dp(16),dp(16),dp(16),dp(12));
        TextView trip=label(workspace.title==null||workspace.title.isBlank()?"Chuyến đi":workspace.title,20,R.color.gs_text_primary,true);box.addView(trip);
        TextView sub=label((workspace.destination==null||workspace.destination.isBlank()?"":workspace.destination+" · ")+dateHint(),13,R.color.gs_text_muted,false);
        sub.setPadding(0,dp(4),0,dp(6));box.addView(sub);
        TextView local=label("Danh sách riêng · Lưu trên thiết bị, không đồng bộ nhóm",12,R.color.gs_primary,false);box.addView(local);
        if(!workspace.local){
            MaterialButton shared=button("Mở checklist nhóm",false);shared.setContentDescription("Mở checklist chung trực tuyến, không chuyển mục riêng");
            shared.setOnClickListener(v->{if(workspace.isCurrent(this))startActivity(TripWorkspace.intent(this,TripGroupChecklistActivity.class,workspace.id,false));
                else {toast("Quyền truy cập đã thay đổi. Hãy mở chuyến lại.");finish();}});
            box.addView(shared,new LinearLayout.LayoutParams(-1,-2));
            TextView sharedHint=label("Hai danh sách tách biệt; không tự tải checklist riêng lên nhóm.",12,R.color.gs_text_muted,false);box.addView(sharedHint);
        }
        if(state==null){
            TextView err=label(failure==null?"Không đọc được checklist.":failure,14,R.color.gs_status_error_text,false);err.setPadding(0,dp(12),0,0);box.addView(err);
            MaterialButton retry=button("Thử tải lại",false);box.addView(retry);retry.setOnClickListener(v->load());return;
        }
        Summary summary=TripChecklist.summary(state,today());
        TextView progress=label(summary.items==0?"Chưa có mục chuẩn bị":summary.done+"/"+summary.items+" mục đã hoàn tất",17,R.color.gs_text_primary,true);
        progress.setPadding(0,dp(14),0,dp(6));box.addView(progress);
        ProgressBar bar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        bar.setMax(Math.max(1,summary.items));bar.setProgress(summary.done);bar.setProgressTintList(ColorStateList.valueOf(getColor(R.color.gs_primary)));
        bar.setContentDescription(summary.done+" trên "+summary.items+" mục chuẩn bị");box.addView(bar,new LinearLayout.LayoutParams(-1,dp(8)));
        TextView qty=label("Đã chuẩn bị "+summary.completed+"/"+summary.quantity+" đơn vị"
                +(summary.overdue>0?" · "+summary.overdue+" mục quá hạn":""),13,summary.overdue>0?R.color.gs_status_pending_text:R.color.gs_text_secondary,false);
        qty.setPadding(0,dp(6),0,dp(8));box.addView(qty);
        int choice=TripReminders.checklistChoice(this,workspace.local,reminderScope(),workspace.id);
        LinearLayout reminder=row();
        TextView dueLabel=label(choice<0?"Nhắc hạn: chưa bật":reminderLabel(choice)+(TripReminders.canNotify(this)?" · Giờ Việt Nam":" · Thông báo đang tắt"),12,R.color.gs_text_muted,false);
        reminder.addView(dueLabel,new LinearLayout.LayoutParams(0,-2,1));
        MaterialButton reminderAction=button("Nhắc hạn",false);reminder.addView(reminderAction,new LinearLayout.LayoutParams(-2,dp(48)));
        reminderAction.setOnClickListener(v->showReminderSettings());box.addView(reminder);
        LinearLayout filters=row();filters.addView(label("Hiển thị",13,R.color.gs_text_secondary,true));
        Spinner spinner=new Spinner(this);ArrayAdapter<String> spinnerAdapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,FILTERS);
        spinnerAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);spinner.setAdapter(spinnerAdapter);
        spinner.setMinimumHeight(dp(48));spinner.setContentDescription("Bộ lọc chuẩn bị");
        filters.addView(spinner,new LinearLayout.LayoutParams(0,dp(48),1));spinner.setSelection(filter.ordinal(),false);
        spinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
            @Override public void onItemSelected(android.widget.AdapterView<?> parent,View view,int p,long id){
                if(!changingFilter&&p!=filter.ordinal()){filter=Filter.values()[p];changingFilter=true;recycler.post(()->{changingFilter=false;render(true);});}
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> parent){}
        });
        box.addView(filters);
    }
    private void bindGroup(LinearLayout box,String group){
        LinearLayout header=row();header.setPadding(dp(5),dp(12),0,dp(3));
        TextView title=label(group,16,R.color.gs_primary,true);header.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        MaterialButton more=button("⋮",false);more.setContentDescription("Tùy chọn nhóm "+group);header.addView(more,new LinearLayout.LayoutParams(dp(48),dp(48)));
        more.setOnClickListener(v->groupMenu(v,group));box.addView(header);
    }
    private void bindItem(LinearLayout box,Item item){
        LinearLayout card=column();card.setBackgroundResource(R.drawable.gs_paper);card.setPadding(dp(10),dp(7),dp(8),dp(7));
        LinearLayout.LayoutParams cardLp=new LinearLayout.LayoutParams(-1,-2);cardLp.bottomMargin=dp(5);box.addView(card,cardLp);
        LinearLayout line=row();
        CheckBox check=new CheckBox(this);check.setChecked(item.done());check.setMinimumWidth(dp(48));check.setMinimumHeight(dp(48));
        check.setContentDescription((item.done()?"Bỏ hoàn tất ":"Đánh dấu hoàn tất ")+(item.title==null?"mục":item.title));
        CompoundButtonCompat.setButtonTintList(check,ColorStateList.valueOf(getColor(R.color.gs_primary)));
        line.addView(check,new LinearLayout.LayoutParams(dp(48),dp(48)));
        check.setOnClickListener(v->{if(!change(s->TripChecklist.toggle(s,item.id),item.done()?"Đã bỏ hoàn tất":"Đã đánh dấu hoàn tất",true))check.setChecked(item.done());});
        LinearLayout texts=column();TextView name=label(item.title==null||item.title.trim().isEmpty()?"Mục sổ tay chưa có tên":item.title,15,R.color.gs_text_primary,true);
        if(item.done())name.setPaintFlags(name.getPaintFlags()|android.graphics.Paint.STRIKE_THRU_TEXT_FLAG);
        texts.addView(name);
        List<String> tags=new ArrayList<>();
        if(item.important)tags.add("Cần thiết");
        if(item.assignee!=null&&!item.assignee.isBlank())tags.add("Phụ trách: "+item.assignee);
        if(item.dueDate!=null&&!item.dueDate.isBlank())tags.add((TripChecklist.overdue(item,today())?"Quá hạn: ":"Hạn: ")+shownDate(item.dueDate));
        if(!tags.isEmpty()){
            TextView meta=label(String.join(" · ",tags),12,TripChecklist.overdue(item,today())?R.color.gs_status_pending_text:R.color.gs_text_muted,false);
            meta.setPadding(0,dp(3),0,dp(2));texts.addView(meta);
        }
        if(item.note!=null&&!item.note.isBlank()){
            TextView note=label(item.note,12,R.color.gs_text_secondary,false);note.setMaxLines(2);note.setEllipsize(android.text.TextUtils.TruncateAt.END);texts.addView(note);
        }
        texts.setMinimumHeight(dp(48));texts.setGravity(Gravity.CENTER_VERTICAL);texts.setOnClickListener(v->showEditor(item.id));
        texts.setContentDescription("Chỉnh sửa "+item.title);texts.setFocusable(true);
        line.addView(texts,new LinearLayout.LayoutParams(0,-2,1));
        MaterialButton more=button("⋮",false);more.setContentDescription("Tùy chọn "+item.title);
        line.addView(more,new LinearLayout.LayoutParams(dp(48),dp(48)));more.setOnClickListener(v->itemMenu(v,item.id));
        card.addView(line);
        if(item.quantity>1){
            LinearLayout counter=row();counter.setPadding(dp(48),0,0,0);
            TextView count=label("Đã chuẩn bị "+item.completedQuantity+"/"+item.quantity,13,R.color.gs_text_secondary,false);
            counter.addView(count,new LinearLayout.LayoutParams(0,-2,1));
            MaterialButton minus=button("−",false),plus=button("+",false);minus.setContentDescription("Giảm số đã chuẩn bị");plus.setContentDescription("Tăng số đã chuẩn bị");
            minus.setEnabled(item.completedQuantity>0);plus.setEnabled(item.completedQuantity<item.quantity);
            counter.addView(minus,new LinearLayout.LayoutParams(dp(52),dp(48)));counter.addView(plus,new LinearLayout.LayoutParams(dp(52),dp(48)));
            minus.setOnClickListener(v->adjust(item.id,-1));plus.setOnClickListener(v->adjust(item.id,1));card.addView(counter);
        }
    }
    private void adjust(String id,int delta){
        change(s->{Item live=TripChecklist.find(s,id);if(live==null||!live.active())throw new IllegalArgumentException("Mục không còn tồn tại.");
            TripChecklist.setCompleted(s,id,live.completedQuantity+delta);},"Đã cập nhật số lượng",true);
    }
    private static EditText field(AppCompatActivity host,String value,String hint,int inputType){
        EditText text=new EditText(host);text.setHint(hint);text.setText(value==null?"":value);text.setTextSize(15);text.setInputType(inputType);return text;
    }
    private void addLabeled(LinearLayout panel,String title,View field){
        TextView t=label(title,13,R.color.gs_text_primary,true);t.setPadding(0,dp(12),0,0);panel.addView(t);
        panel.addView(field,new LinearLayout.LayoutParams(-1,-2));
    }
    private LinearLayout panel(ScrollView scroll){
        LinearLayout p=column();p.setPadding(dp(20),dp(3),dp(20),dp(12));scroll.addView(p);return p;
    }
    private int parseCount(EditText input,String error,int min,int max){
        String s=input.getText().toString().trim();
        try{if(!s.matches("[0-9]{1,4}"))throw new NumberFormatException();int n=Integer.parseInt(s);if(n<min||n>max)throw new NumberFormatException();return n;}
        catch(NumberFormatException e){input.setError(error);return -1;}
    }
    private void showEditor(String id){showEditor(id,null);}
    private void showEditor(String id,String defaultCategory){
        if(state==null)return;
        final long openedRevision=state.revision;Item original=id==null?null:TripChecklist.find(state,id);
        if(id!=null&&(original==null||!original.active())){toast("Mục này không còn tồn tại.");return;}
        final Item old=original==null?null:original.copy();
        ScrollView scroll=new ScrollView(this);LinearLayout p=panel(scroll);
        EditText name=field(this,old==null?"":old.title,"Ví dụ: áo khoác",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        name.setSingleLine(true);addLabeled(p,"Tên việc cần chuẩn bị",name);
        AutoCompleteTextView category=new AutoCompleteTextView(this);category.setText(old==null?(defaultCategory==null?"Hành lý":defaultCategory):old.category);category.setTextSize(15);
        category.setSingleLine(true);category.setHint("Chọn hoặc nhập nhóm mới");
        ArrayAdapter<String> categories=new ArrayAdapter<>(this,android.R.layout.simple_dropdown_item_1line,TripChecklist.categories(state));
        category.setAdapter(categories);category.setThreshold(0);category.setOnFocusChangeListener((v,has)->{if(has)category.showDropDown();});
        addLabeled(p,"Nhóm",category);MaterialButton chooseCategory=button("Chọn nhóm có sẵn",false);
        chooseCategory.setOnClickListener(v->{List<String> options=TripChecklist.categories(state);new MaterialAlertDialogBuilder(this).setTitle("Nhóm chuẩn bị")
                .setItems(options.toArray(new String[0]),(d,w)->category.setText(options.get(w))).setNegativeButton("Hủy",null).show();});
        p.addView(chooseCategory);
        EditText qty=field(this,String.valueOf(old==null?1:old.quantity),"1",InputType.TYPE_CLASS_NUMBER);
        addLabeled(p,"Số lượng cần chuẩn bị (1–999)",qty);
        EditText done=field(this,String.valueOf(old==null?0:old.completedQuantity),"0",InputType.TYPE_CLASS_NUMBER);
        addLabeled(p,"Số lượng đã chuẩn bị",done);
        EditText assignee=field(this,old==null?"":old.assignee,"Để trống: của tôi",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_WORDS);assignee.setSingleLine(true);
        addLabeled(p,"Người phụ trách (nhãn riêng trên máy)",assignee);
        TextView assignmentNote=label("Không cấp quyền hay gửi thông báo tới người được nhập tên.",12,R.color.gs_text_muted,false);p.addView(assignmentNote);
        final String[] due={old==null?"":TripChecklist.clean(old.dueDate)};
        LinearLayout dates=row();MaterialButton dateButton=button(due[0].isBlank()?"Chọn ngày":shownDate(due[0]),false);
        dates.addView(dateButton,new LinearLayout.LayoutParams(0,-2,1));MaterialButton clear=button("Bỏ hạn",false);dates.addView(clear);
        dateButton.setOnClickListener(v->{Calendar c=SchedulePlanningTools.date(due[0]);if(c==null)c=Calendar.getInstance(VN);
            new DatePickerDialog(this,(dialog,y,m,d)->{due[0]=String.format(Locale.ROOT,"%04d-%02d-%02d",y,m+1,d);dateButton.setText(shownDate(due[0]));},
                    c.get(Calendar.YEAR),c.get(Calendar.MONTH),c.get(Calendar.DAY_OF_MONTH)).show();});
        clear.setOnClickListener(v->{due[0]="";dateButton.setText("Chọn ngày");});addLabeled(p,"Hạn tùy chọn",dates);
        CheckBox important=new CheckBox(this);important.setText("Mục cần thiết");important.setMinHeight(dp(48));important.setChecked(old!=null&&old.important);p.addView(important);
        EditText note=field(this,old==null?"":old.note,"Ghi chú riêng, tùy chọn",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        note.setMinLines(2);addLabeled(p,"Ghi chú",note);
        androidx.appcompat.app.AlertDialog dialog=new MaterialAlertDialogBuilder(this).setTitle(old==null?"Thêm mục chuẩn bị":"Chỉnh sửa mục chuẩn bị")
                .setView(scroll).setNegativeButton("Hủy",null).setPositiveButton("Lưu",null).create();
        dialog.show();dialog.getButton(-1).setOnClickListener(v->{
            if(state==null||openedRevision!=state.revision){toast("Danh sách đã thay đổi. Hãy mở mục lại.");dialog.dismiss();return;}
            String n=TripChecklist.clean(name.getText().toString()),cat=TripChecklist.clean(category.getText().toString());
            if(n.isEmpty()||n.length()>160){name.setError("Tên dài từ 1 đến 160 ký tự.");return;}
            if(cat.isEmpty()||cat.length()>60){category.setError("Tên nhóm dài từ 1 đến 60 ký tự.");return;}
            int need=parseCount(qty,"Nhập số từ 1 đến 999.",1,999),completed=parseCount(done,"Nhập số từ 0 đến 999.",0,999);
            if(need<0||completed<0)return;
            if(assignee.getText().length()>80){assignee.setError("Tên tối đa 80 ký tự.");return;}
            if(note.getText().length()>1000){note.setError("Ghi chú tối đa 1.000 ký tự.");return;}
            if(completed>need){
                if(old!=null&&completed==old.completedQuantity&&need<old.completedQuantity){
                    new MaterialAlertDialogBuilder(this).setTitle("Giảm số lượng?")
                            .setMessage("Đã chuẩn bị "+old.completedQuantity+" đơn vị. Nếu giảm tổng số cần chuẩn bị còn "+need+" thì số đã chuẩn bị cũng sẽ giảm còn "+need+".")
                            .setNegativeButton("Giữ lại",null).setPositiveButton("Đồng ý",(d,w)->done.setText(String.valueOf(need))).show();
                }else done.setError("Không thể lớn hơn số lượng cần chuẩn bị.");
                return;
            }
            Item item;
            try{item=TripChecklist.create(n,cat,assignee.getText().toString(),due[0],note.getText().toString(),need,completed,important.isChecked());}
            catch(IllegalArgumentException e){toast(e.getMessage());return;}
            if(old!=null){item.id=old.id;item.templateId=old.templateId;}
            Runnable save=()->saveEditor(dialog,old,item);
            String start=workspace.startDate,end=workspace.endDate;
            if(!due[0].isBlank()&&end!=null&&end.length()>=10&&TripChecklist.validDate(end.substring(0,10))
                    &&due[0].compareTo(end.substring(0,10))>0){
                new MaterialAlertDialogBuilder(this).setTitle("Hạn sau ngày về")
                        .setMessage("Bạn vẫn có thể đặt hạn này. Hạn chuẩn bị không thay đổi ngày chuyến đi.")
                        .setNegativeButton("Sửa hạn",null).setPositiveButton("Tiếp tục",(d,w)->save.run()).show();
            }else save.run();
        });
    }
    private void saveEditor(androidx.appcompat.app.AlertDialog dialog,Item old,Item item){
        Item duplicate=TripChecklist.duplicate(state,item.title,item.category,old==null?null:old.id);
        Runnable save=()->{if(change(s->{if(old==null)TripChecklist.add(s,item.copy());else TripChecklist.edit(s,item.copy());},
                old==null?"Đã thêm mục":"Đã lưu thay đổi",true))dialog.dismiss();};
        if(duplicate==null){save.run();return;}
        MaterialAlertDialogBuilder builder=new MaterialAlertDialogBuilder(this).setTitle("Tên mục đã có trong nhóm")
                .setMessage("Bạn có thể giữ hai món trùng tên riêng nếu chúng khác nhau.")
                .setNegativeButton("Quay lại",null).setPositiveButton("Giữ riêng",(d,w)->save.run());
        if(old==null&&TripChecklist.mergeCompatible(duplicate,item))builder.setNeutralButton("Gộp số lượng",(d,w)->{
            if(change(s->TripChecklist.merge(s,duplicate.id,item.copy()),"Đã gộp số lượng",true))dialog.dismiss();});
        builder.show();
    }
    private void itemMenu(View anchor,String id){
        if(state==null)return;Item item=TripChecklist.find(state,id);if(item==null||!item.active())return;
        PopupMenu menu=new PopupMenu(this,anchor);String[] labels={"Chỉnh sửa","Di chuyển lên","Di chuyển xuống","Xóa mục"};
        for(int i=0;i<labels.length;i++)menu.getMenu().add(0,i,0,labels[i]);
        menu.setOnMenuItemClickListener(m->{switch(m.getItemId()){
            case 0:showEditor(id);break;
            case 1:change(s->TripChecklist.moveWithinGroup(s,id,-1),"Đã cập nhật thứ tự",true);break;
            case 2:change(s->TripChecklist.moveWithinGroup(s,id,1),"Đã cập nhật thứ tự",true);break;
            case 3:change(s->TripChecklist.delete(s,id,System.currentTimeMillis()),"Đã chuyển vào mục đã xóa",true);break;
        }return true;});menu.show();
    }
    private void groupMenu(View anchor,String group){
        if(state==null)return;PopupMenu menu=new PopupMenu(this,anchor);
        menu.getMenu().add(0,0,0,"Thêm mục");menu.getMenu().add(0,1,0,"Đổi tên / gộp nhóm");
        menu.getMenu().add(0,2,0,"Bỏ nhóm");menu.setOnMenuItemClickListener(m->{
            // The standard entry editor permits selecting this or any other group.
            if(m.getItemId()==0)showEditor(null,group);
            if(m.getItemId()==1){
                ScrollView scroll=new ScrollView(this);LinearLayout p=panel(scroll);
                EditText name=field(this,group,"Tên nhóm mới",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
                addLabeled(p,"Tên nhóm mới",name);
                androidx.appcompat.app.AlertDialog dialog=new MaterialAlertDialogBuilder(this).setTitle("Đổi tên nhóm")
                        .setMessage("Nếu nhập nhóm đã tồn tại, các mục sẽ được chuyển sang nhóm đó. Số lượng và tiến độ không đổi.")
                        .setView(scroll).setPositiveButton("Lưu",null).setNegativeButton("Hủy",null).create();
                dialog.show();dialog.getButton(-1).setOnClickListener(v->{
                    if(change(s->TripChecklist.renameGroup(s,group,name.getText().toString()),"Đã cập nhật nhóm",true))dialog.dismiss();});
            }else if(m.getItemId()==2){
                MaterialAlertDialogBuilder b=new MaterialAlertDialogBuilder(this).setTitle("Bỏ nhóm "+group)
                        .setMessage("Chọn cách xử lý các mục trong nhóm này. Không xóa âm thầm các mục.")
                        .setNegativeButton("Hủy",null)
                        .setPositiveButton("Xóa cả nhóm",(d,w)->change(s->TripChecklist.deleteGroup(s,group,System.currentTimeMillis()),"Đã chuyển nhóm vào mục đã xóa",true));
                if(!TripChecklist.canonical(group).equals(TripChecklist.canonical(TripChecklist.OTHER)))
                    b.setNeutralButton("Chuyển sang Khác",(d,w)->change(s->TripChecklist.moveGroupToOther(s,group),"Đã chuyển các mục sang Khác",true));
                b.show();
            }
            return true;
        });menu.show();
    }
    private void mainMenu(View anchor){
        if(state==null){toast("Hãy tải lại checklist trước.");return;}
        PopupMenu menu=new PopupMenu(this,anchor);String[] labels={"Sổ tay riêng","Mục đã xóa ("+TripChecklist.deletedCount(state)+")","Tích tất cả","Bỏ tích tất cả","Sao chép từ chuyến khác"};
        for(int i=0;i<labels.length;i++)menu.getMenu().add(0,i,0,labels[i]);
        menu.setOnMenuItemClickListener(item->{switch(item.getItemId()){
            case 0:showNotebook();break;case 1:showDeleted();break;
            case 2:case 3:confirmAll(item.getItemId()==2);break;case 4:showCopy();break;
        }return true;});menu.show();
    }
    private void confirmAll(boolean complete){
        int total=TripChecklist.activeCount(state);if(total==0){toast("Chưa có mục chuẩn bị.");return;}
        new MaterialAlertDialogBuilder(this).setTitle(complete?"Đánh dấu mọi mục đã xong?":"Bỏ hoàn tất mọi mục?")
                .setMessage("Thao tác áp dụng "+total+" mục đang dùng trong chuyến này, kể cả các mục ngoài bộ lọc.")
                .setNegativeButton("Hủy",null).setPositiveButton("Đồng ý",(d,w)->
                        change(s->TripChecklist.completeAll(s,complete),complete?"Đã hoàn tất các mục":"Đã bỏ hoàn tất các mục",true)).show();
    }
    private void showNotebook(){
        final long openedRevision=state.revision;
        ScrollView scroll=new ScrollView(this);LinearLayout p=panel(scroll);
        TextView hint=label("Ghi chú riêng theo chuyến. Không tự đồng bộ tài khoản hoặc chia sẻ.",13,R.color.gs_text_muted,false);p.addView(hint);
        EditText note=field(this,state.note,"Ghi chú chuẩn bị…",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE);note.setMinLines(5);p.addView(note,new LinearLayout.LayoutParams(-1,-2));
        androidx.appcompat.app.AlertDialog d=new MaterialAlertDialogBuilder(this).setTitle("Sổ tay chuyến đi").setView(scroll)
                .setNegativeButton("Hủy",null).setPositiveButton("Lưu",null).show();
        d.getButton(-1).setOnClickListener(v->{if(state==null||openedRevision!=state.revision){toast("Danh sách đã thay đổi. Hãy mở lại sổ tay.");d.dismiss();return;}if(note.getText().length()>20000){note.setError("Ghi chú tối đa 20.000 ký tự.");return;}
            if(change(s->s.note=note.getText().toString(),"Đã lưu ghi chú",true))d.dismiss();});
    }
    private void showDeleted(){
        if(state==null)return;List<Item> deleted=new ArrayList<>();for(Item i:state.items)if(!i.active())deleted.add(i.copy());
        if(deleted.isEmpty()){toast("Không có mục đã xóa.");return;}
        String[] labels=new String[deleted.size()];for(int i=0;i<deleted.size();i++)labels[i]=deleted.get(i).title+" · "+deleted.get(i).category;
        new MaterialAlertDialogBuilder(this).setTitle("Mục đã xóa — chạm để khôi phục")
                .setItems(labels,(d,w)->change(s->TripChecklist.restore(s,deleted.get(w).id),"Đã khôi phục mục",true))
                .setNegativeButton("Đóng",null).setNeutralButton("Dọn mục đã xóa",(d,w)->new MaterialAlertDialogBuilder(this)
                    .setTitle("Xóa vĩnh viễn "+deleted.size()+" mục?")
                    .setMessage("Chỉ xóa các mục checklist trong thùng rác chuyến này. Không xóa lịch trình, ghi chú hoặc các mục đang dùng.")
                    .setNegativeButton("Hủy",null).setPositiveButton("Xóa vĩnh viễn",(confirm,i)->
                            change(TripChecklist::purgeDeleted,"Đã dọn mục đã xóa",false)).show()).show();
    }
    private void showTemplates(){
        if(state==null)return;
        if(loadingTemplates || !workspace.isCurrent(this))return;
        loadingTemplates=true;
        templateButton.setEnabled(false);
        final String destination=workspace.destination;
        final int days=tripDays();
        new Thread(()->{
            List<Suggestion> loaded;
            try {
                loaded=TripChecklistAssets.load(getAssets().open(TripChecklistAssets.FILE),destination,days);
            } catch(java.io.IOException | RuntimeException unavailable) {
                loaded=TripChecklist.suggestions(destination,days);
            }
            final List<Suggestion> suggestions=loaded;
            runOnUiThread(()->{
                loadingTemplates=false;
                if(isDestroyed()||isFinishing())return;
                templateButton.setEnabled(state!=null);
                if(state!=null && workspace.isCurrent(this) &&
                    getLifecycle().getCurrentState().isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED))
                    previewTemplates(suggestions);
            });
        },"checklist-asset").start();
    }
    private void previewTemplates(List<Suggestion> suggestions){
        String[] labels=new String[suggestions.size()];boolean[] checked=new boolean[suggestions.size()],existing=new boolean[suggestions.size()];
        for(int i=0;i<suggestions.size();i++){
            Suggestion row=suggestions.get(i);Item match=TripChecklist.matchingSuggestion(state,row);
            existing[i]=match!=null&&match.active();
            labels[i]=row.title+(row.quantity>1?" ×"+row.quantity:"")+" · "+row.category
                    +(existing[i]?" (đã có)":match!=null?" (khôi phục)":"");
            checked[i]=false;
        }
        androidx.appcompat.app.AlertDialog d=new MaterialAlertDialogBuilder(this).setTitle("Chọn gợi ý hành lý")
                .setMultiChoiceItems(labels,checked,(dialog,which,value)->{
                    if(existing[which]){checked[which]=false;((androidx.appcompat.app.AlertDialog)dialog).getListView().setItemChecked(which,false);toast("Mục đã có, giữ nguyên tiến độ.");}
                    else checked[which]=value;
                }).setNegativeButton("Hủy",null).setPositiveButton("Thêm mục đã chọn",null).show();
        d.getButton(-1).setOnClickListener(v->{
            Set<String> selected=new LinkedHashSet<>();for(int i=0;i<checked.length;i++)if(checked[i]&&!existing[i])selected.add(suggestions.get(i).id);
            if(selected.isEmpty()){toast("Bạn chưa chọn mục mới.");return;}
            if(change(s->TripChecklist.applySuggestions(s,suggestions,selected),"Đã thêm gợi ý",true))d.dismiss();
        });
    }

    private String reminderLabel(int choice){
        return choice==0?"18:00 ngày trước hạn":choice==1?"08:00 vào ngày hạn":"Chưa bật";
    }
    private String reminderScope(){return workspace.scope;}
    private void showReminderSettings(){
        if(state==null||!workspace.isCurrent(this))return;
        int active=TripReminders.checklistChoice(this,workspace.local,reminderScope(),workspace.id);
        String description="Hạn chỉ là một ngày, không suy đoán giờ cần hoàn thành. Chọn giờ nhận thông báo theo giờ Việt Nam. Các mục chưa xong cùng hạn được gom thành một nhắc; mục đã xong hoặc đã xóa không nhắc. Android có thể giao thông báo trễ.";
        if(active>=0)description+="\n\nĐang chọn "+reminderLabel(active)+(TripReminders.canNotify(this)?".":". Thông báo hệ thống đang tắt.");
        MaterialAlertDialogBuilder builder=new MaterialAlertDialogBuilder(this).setTitle("Nhắc hạn checklist")
                .setMessage(description).setNegativeButton("Đóng",null)
                .setPositiveButton(active<0?"Bật nhắc":"Đổi giờ",(d,w)->new MaterialAlertDialogBuilder(this)
                        .setTitle("Chọn giờ nhắc").setItems(new String[]{"18:00 ngày trước hạn","08:00 vào ngày hạn"},(x,i)->requestChecklistPermission(i))
                        .setNegativeButton("Hủy",null).show());
        if(active>=0)builder.setNeutralButton("Tắt nhắc",(d,w)->{
            if(workspace.isCurrent(this)&&TripReminders.disableChecklist(this,workspace.local,reminderScope(),workspace.id)){toast("Đã tắt nhắc hạn checklist.");render(false);}
            else toast("Chưa tắt được nhắc hạn. Hãy thử lại.");
        });
        builder.show();
    }
    private void requestChecklistPermission(int choice){
        if(state==null||!workspace.isCurrent(this))return;
        TripReminders.ensureChannel(this);
        if(TripReminders.canNotify(this)){applyReminderChoice(choice);return;}
        if(android.os.Build.VERSION.SDK_INT>=33&&checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED){
            pendingReminderChoice=choice;
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},CHECKLIST_NOTIFICATION_REQUEST);
        }else new MaterialAlertDialogBuilder(this).setTitle("Thông báo hệ thống đang tắt")
                .setMessage("Bật quyền thông báo trong cài đặt thiết bị, sau đó quay lại và chọn nhắc hạn một lần nữa. Không thay đổi checklist khi bạn từ chối.")
                .setNegativeButton("Đóng",null)
                .setPositiveButton("Mở cài đặt",(d,w)->startActivity(new Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE,getPackageName()))).show();
    }
    private void applyReminderChoice(int choice){
        if(state==null||!workspace.isCurrent(this)||!TripReminders.canNotify(this))return;
        if(TripReminders.setChecklist(this,workspace.local,reminderScope(),workspace.id,choice,state)){
            int count=TripChecklist.reminders(state,choice,System.currentTimeMillis()).size();
            toast("Đã bật nhắc hạn: "+reminderLabel(choice)+(count==0?". Chưa có hạn tương lai phù hợp.":". "+count+" ngày sẽ được nhắc."));
            render(false);
        }else toast("Chưa lưu được thiết lập nhắc hạn.");
    }
    @Override public void onRequestPermissionsResult(int requestCode,String[] permissions,int[] result){
        super.onRequestPermissionsResult(requestCode,permissions,result);
        if(requestCode!=CHECKLIST_NOTIFICATION_REQUEST)return;
        int choice=pendingReminderChoice;pendingReminderChoice=-1;
        if(choice<0)return;
        if(result.length>0&&result[0]==android.content.pm.PackageManager.PERMISSION_GRANTED&&TripReminders.canNotify(this)){
            if(state==null)load();
            applyReminderChoice(choice);
        }else toast("Chưa bật nhắc hạn. Checklist và hạn của bạn vẫn dùng được.");
    }

    private void showCopy(){
        if(state==null)return;
        // Copy only from eligible trips with the exact same storage/account scope.
        List<String> labels=new ArrayList<>();List<State> candidates=new ArrayList<>();
        if(workspace.local){
            for(var trip:new LocalTourDraftStore(this).list()){
                if(trip.id==null||trip.id.equals(workspace.id))continue;
                collectCopySource(trip.id,trip.title,true,labels,candidates);
            }
        }else{
            var snapshot=new TripHubCache(this).list(workspace.scope,"itineraries",TripHubData.Trip.class);
            if(snapshot!=null&&snapshot.items()!=null)for(var trip:snapshot.items()){
                if(trip==null||trip.id()==null||trip.id().equals(workspace.id)||trip.local())continue;
                collectCopySource(trip.id(),trip.title(),false,labels,candidates);
            }
        }
        if(candidates.isEmpty()){toast("Chưa có checklist của chuyến khác trong vùng lưu riêng hiện tại.");return;}
        new MaterialAlertDialogBuilder(this).setTitle("Sao chép danh sách chuẩn bị")
                .setItems(labels.toArray(new String[0]),(dialog,pos)->new MaterialAlertDialogBuilder(this)
                        .setTitle("Sao chép "+TripChecklist.activeCount(candidates.get(pos))+" mục?")
                        .setMessage("Tạo mục mới, không sao chép hạn, ghi chú, người phụ trách hoặc thông tin riêng. Các mục trùng tên và nhóm hiện có sẽ được giữ nguyên, không tạo thêm bản trùng.")
                        .setNegativeButton("Hủy",null)
                        .setNeutralButton("Giữ tiến độ",(d,w)->change(s->TripChecklist.copyPreparation(s,candidates.get(pos),true),"Đã sao chép checklist",true))
                        .setPositiveButton("Bắt đầu lại",(d,w)->change(s->TripChecklist.copyPreparation(s,candidates.get(pos),false),"Đã sao chép checklist",true)).show())
                .setNegativeButton("Hủy",null).show();
    }
    private void collectCopySource(String id,String title,boolean local,List<String> labels,List<State> candidates){
        Intent link=TripWorkspace.intent(this,TripChecklistActivity.class,id,local);
        TripWorkspace other=TripWorkspace.open(this,link);
        if(other==null||other.local!=local||!Objects.equals(other.scope,workspace.scope)||!other.isCurrent(this))return;
        State source=other.read(KIND,State.class);if(source==null)return;
        try{TripChecklist.validate(source);}catch(RuntimeException invalid){return;}
        if(TripChecklist.activeCount(source)==0)return;
        labels.add((title==null||title.isBlank()?"Chuyến đi":title)+" · "+TripChecklist.activeCount(source)+" mục");
        candidates.add(source.copy());
    }

}

