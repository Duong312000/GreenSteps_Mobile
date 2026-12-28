package com.greensteps.mobile.ui;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.text.InputFilter;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import android.graphics.Typeface;
import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.greensteps.mobile.R;
import com.greensteps.mobile.data.local.TripHubData;
import com.greensteps.mobile.data.local.TripWorkspace;
import com.greensteps.mobile.domain.TripTodayLogic;
import com.greensteps.mobile.domain.TripTodayLogic.*;
import com.greensteps.mobile.util.InsetsHelper;
import com.greensteps.mobile.util.NetworkMonitorReceiver;
import com.greensteps.mobile.util.TripReminderUi;
import com.greensteps.mobile.util.TripNearbyReminder;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Today's itinerary over the same saved trip, with strictly personal, device-local progress. */
public final class TripTodayActivity extends AppCompatActivity {
    private static final String STORE = "today_progress_v1";
    private TripWorkspace workspace;
    private Progress progress;
    private Window window;
    private List<Visit> visits = new ArrayList<>();
    private int day = 1;
    private boolean manualDay, resumed, unreadableProgress;
    private ScrollView scroll;
    private LinearLayout body;
    private long now;
    private TripNearbyReminder nearbyReminder;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        workspace = TripWorkspace.open(this,getIntent());
        if(workspace==null) { toast("Không thể mở chuyến đi này.");finish();return; }
        loadProgress();
        reloadCalendar();
        if(saved!=null){manualDay=saved.getBoolean("manual_day",false);day=manualDay?boundDay(saved.getInt("selected_day",window.recommendedDay())):window.recommendedDay();}
        else {int requested=getIntent().getIntExtra("initial_day",0);manualDay=requested>0;day=manualDay?boundDay(requested):window.recommendedDay();}
        build();render(false);nearbyReminder=new TripNearbyReminder(this,()->workspace);
        if(saved!=null)scroll.post(()->scroll.scrollTo(0,saved.getInt("scroll_y",0)));
    }
    @Override protected void onResume(){
        super.onResume();if(workspace==null||body==null||isFinishing())return;
        if(!workspace.isCurrent(this)){lostAccess();return;}
        if(!resumed){resumed=true;if(nearbyReminder!=null)nearbyReminder.resume();return;}
        TripWorkspace fresh=TripWorkspace.open(this,getIntent());
        if(fresh==null||!Objects.equals(fresh.id,workspace.id)||!Objects.equals(fresh.scope,workspace.scope)){lostAccess();return;}
        workspace=fresh;loadProgress();
        reloadCalendar();day=manualDay?boundDay(day):window.recommendedDay();render(true);if(nearbyReminder!=null)nearbyReminder.resume();
    }
    @Override protected void onPause(){if(nearbyReminder!=null)nearbyReminder.pause();super.onPause();}
    @Override protected void onDestroy(){if(nearbyReminder!=null)nearbyReminder.destroy();super.onDestroy();}
    @Override protected void onSaveInstanceState(Bundle out){
        super.onSaveInstanceState(out);out.putInt("selected_day",day);out.putBoolean("manual_day",manualDay);
        if(scroll!=null)out.putInt("scroll_y",scroll.getScrollY());
    }
    private void lostAccess(){toast("Không còn quyền mở dữ liệu chuyến đi. Tiến độ đã lưu không bị xóa.");finish();}
    private void loadProgress(){
        progress=workspace.read(STORE,Progress.class);unreadableProgress=progress==null&&workspace.exists(STORE);
        if(progress==null)progress=new Progress();
    }
    private void reloadCalendar(){
        now=System.currentTimeMillis();visits=new ArrayList<>();
        if(workspace.stops!=null)for(TripHubData.Stop s:workspace.stops)if(s!=null)
            visits.add(new Visit(s.id(),s.day(),s.time(),s.name(),s.address()));
        window=TripTodayLogic.window(workspace.startDate,workspace.endDate,workspace.days,visits,now);
    }
    private int boundDay(int n){return Math.max(1,Math.min(window.days(),n));}
    private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private int color(int res){return getColor(res);}
    private static String safe(String s,String fallback){return s==null||s.isBlank()?fallback:s;}
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    private TextView text(String value,int size,boolean bold,int tint){
        TextView v=new TextView(this);v.setText(value);v.setTextSize(size);v.setTextColor(color(tint));
        v.setLineSpacing(dp(2),1f);if(bold)v.setTypeface(v.getTypeface(),Typeface.BOLD);return v;
    }
    private LinearLayout vertical(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private LinearLayout horizontal(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    private LinearLayout.LayoutParams wrap(){return new LinearLayout.LayoutParams(-1,-2);}
    private void add(LinearLayout parent,View child,int margin){LinearLayout.LayoutParams p=wrap();p.topMargin=dp(margin);parent.addView(child,p);}
    private LinearLayout paper(LinearLayout parent,int margin){
        LinearLayout p=vertical();p.setPadding(dp(14),dp(14),dp(14),dp(14));p.setBackgroundResource(R.drawable.gs_paper);add(parent,p,margin);return p;
    }
    private MaterialButton button(String label,boolean primary,Runnable onClick){
        MaterialButton b=new CinematicButton(this);b.setText(label);b.setAllCaps(false);b.setTextSize(14);b.setMinimumHeight(dp(48));
        b.setInsetTop(dp(2));b.setInsetBottom(dp(2));b.setCornerRadius(dp(12));
        b.setPadding(dp(10),0,dp(10),0);
        b.setBackgroundTintList(ColorStateList.valueOf(color(primary?R.color.gs_primary:R.color.gs_surface_subtle)));
        b.setTextColor(color(primary?R.color.gs_on_primary:R.color.gs_text_primary));b.setOnClickListener(v->onClick.run());return b;
    }
    private void half(LinearLayout row,MaterialButton b,boolean first){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1f);if(!first)p.leftMargin=dp(8);row.addView(b,p);}
    private void build(){
        LinearLayout root=vertical();root.setBackgroundColor(color(R.color.gs_bg_canvas));root.setLayoutParams(new LinearLayout.LayoutParams(-1,-1));
        LinearLayout top=horizontal();top.setPadding(dp(10),dp(6),dp(10),dp(8));top.setBackgroundColor(color(R.color.gs_bg_primary));
        MaterialButton back=button("‹",false,this::finish);back.setContentDescription("Quay lại chuyến đi");top.addView(back,new LinearLayout.LayoutParams(dp(48),dp(48)));
        TextView title=text("Đang du lịch",18,true,R.color.gs_text_primary);title.setPadding(dp(12),0,dp(8),0);top.addView(title,new LinearLayout.LayoutParams(0,-2,1f));
        MaterialButton edit=button("Lịch trình",false,()->openSchedule(null));top.addView(edit,new LinearLayout.LayoutParams(-2,-2));
        root.addView(top,wrap());
        scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setClipToPadding(false);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1f));
        body=vertical();body.setPadding(dp(16),dp(8),dp(16),dp(24));scroll.addView(body,new ScrollView.LayoutParams(-1,-2));
        setContentView(root);InsetsHelper.applyTopAndBottomInsets(root);
    }
    private String relative(){
        if(progress.finishedAt>0)return "ĐÃ TỔNG KẾT";
        if(progress.startedAt>0)return "ĐANG GHI TIẾN ĐỘ";
        return switch(window.relation()){
            case BEFORE -> "SẮP KHỞI HÀNH";
            case TODAY -> "TRONG CHUYẾN ĐI";
            case AFTER -> "ĐÃ QUA NGÀY VỀ";
            case UNDATED -> "CHƯA CÓ ĐỦ NGÀY ĐI / VỀ";
            default -> "CẦN KIỂM TRA NGÀY LỊCH";
        };
    }
    private String timingMessage(){
        if(progress.finishedAt>0)return "Bạn đã tổng kết lúc "+TripTodayLogic.timestamp(progress.finishedAt)+" (giờ VN). Có thể mở lại nhật ký tiến độ nếu cần.";
        return switch(window.relation()){
            case BEFORE -> progress.startedAt>0?"Bạn đã bắt đầu ghi tiến độ sớm; ngày lịch dự kiến và đơn dịch vụ vẫn giữ nguyên.":"Đang xem trước. Nếu thực tế bắt đầu sớm, bạn có thể chủ động ghi tiến độ; lịch và đơn không đổi.";
            case TODAY -> "Ngày hiện tại theo giờ Việt Nam. Chọn ngày khác để xem lịch; tiến độ được ghi nhận theo thời gian thao tác thực tế.";
            case AFTER -> "Chuyến đã qua ngày về dự kiến. Bạn vẫn có thể bổ sung tiến độ, tổng kết khi đã sẵn sàng.";
            case UNDATED -> "Chọn ngày kế hoạch thủ công. Chưa có đủ ngày đi và về nên không suy đoán ngày hiện tại.";
            default -> "Ngày đi/về thiếu hợp lệ hoặc số ngày không khớp. Chọn ngày thủ công, sửa lịch để xác định ngày chính xác.";
        };
    }
    private boolean editable(){return !unreadableProgress&&workspace.hasDetail&&progress.finishedAt<=0&&(window.relation()!=Relative.BEFORE||progress.startedAt>0);}
    private void render(boolean keepScroll){
        int y=keepScroll?scroll.getScrollY():0;body.removeAllViews();
        now=System.currentTimeMillis();window=TripTodayLogic.window(workspace.startDate,workspace.endDate,workspace.days,visits,now);day=manualDay?boundDay(day):window.recommendedDay();
        LinearLayout hero=paper(body,4);
        hero.addView(text(relative(),12,true,R.color.gs_primary));
        add(hero,text(safe(workspace.title,"Chuyến đi của tôi"),22,true,R.color.gs_text_primary),7);
        add(hero,text(safe(workspace.destination,"Chưa ghi điểm đến"),14,false,R.color.gs_text_secondary),4);
        add(hero,text(workspace.local?"Bản lịch và tiến độ cá nhân lưu trên máy, không xác nhận check-in.":"Lịch đã lưu trên máy · Tiến độ cá nhân, không chia sẻ với nhóm, không xác nhận check-in.",12,false,R.color.gs_text_muted),8);
        add(hero,text(timingMessage(),13,false,R.color.gs_text_secondary),8);
        if(unreadableProgress)add(hero,text("Không đọc được tiến độ đã lưu. Chưa ghi đè dữ liệu cũ; vui lòng mở lại ứng dụng.",13,true,R.color.gs_status_error_text),8);
        else if(!workspace.hasDetail)add(hero,text("Chưa có chi tiết lịch trình trên máy. Mở lịch trực tuyến để tải ngày và điểm dừng.",13,true,R.color.gs_status_pending_text),8);
        else if(progress.finishedAt>0) add(hero,button("Mở lại tiến độ",false,()->persist(TripTodayLogic.reopen(progress),"Đã mở lại tiến độ.")),8);
        else if(progress.startedAt<=0&&window.relation()!=Relative.TODAY){
            add(hero,button(window.relation()==Relative.BEFORE?"Bắt đầu ghi tiến độ sớm":"Bắt đầu ghi tiến độ",true,()->{
                new MaterialAlertDialogBuilder(this).setTitle("Bắt đầu ghi tiến độ riêng?")
                    .setMessage("Chỉ đánh dấu trên thiết bị này; không sửa ngày đi/về, trạng thái đơn hay xác nhận check-in.")
                    .setNegativeButton("Hủy",null).setPositiveButton("Bắt đầu",(d,w)->persist(TripTodayLogic.start(progress,System.currentTimeMillis()),"Đã bắt đầu." )).show();
            }),8);
        }
        LinearLayout dateCard=paper(body,12);
        dateCard.addView(text("Ngày trong lịch",13,true,R.color.gs_text_secondary));
        LinearLayout controls=horizontal();add(dateCard,controls,8);
        MaterialButton before=button("‹",false,()->chooseDay(day-1));before.setContentDescription("Ngày trước");before.setEnabled(day>1);
        controls.addView(before,new LinearLayout.LayoutParams(dp(48),dp(48)));
        MaterialButton picker=button(TripTodayLogic.dayLabel(window,day)+" ▾",false,this::dayPicker);picker.setContentDescription("Chọn ngày, hiện tại "+TripTodayLogic.dayLabel(window,day));
        LinearLayout.LayoutParams center=new LinearLayout.LayoutParams(0,-2,1f);center.leftMargin=dp(8);center.rightMargin=dp(8);controls.addView(picker,center);
        MaterialButton after=button("›",false,()->chooseDay(day+1));after.setContentDescription("Ngày sau");after.setEnabled(day<window.days());controls.addView(after,new LinearLayout.LayoutParams(dp(48),dp(48)));
        if(window.relation()==Relative.TODAY&&day!=window.recommendedDay())add(dateCard,button("Về ngày hôm nay",false,()->{manualDay=false;day=window.recommendedDay();render(false);}),6);
        if(window.relation()==Relative.TODAY&&day==window.recommendedDay())add(dateCard,text("Hôm nay · Giờ Việt Nam",12,true,R.color.gs_primary),4);
        List<VisitRow> rows=TripTodayLogic.rows(visits,day);Counts counts=TripTodayLogic.counts(rows,progress);
        String summary=!workspace.hasDetail?"Chưa tải chi tiết lịch":counts.total()==0?"Chưa có điểm dừng":counts.completed()+" hoàn thành · "+counts.skipped()+" bỏ qua · "+counts.arrived()+" đang thực hiện";
        add(dateCard,text(summary,13,false,R.color.gs_text_secondary),8);
        ProgressBar bar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);bar.setMax(Math.max(1,counts.total()));bar.setProgress(counts.finished());bar.setContentDescription(counts.finished()+" trên "+counts.total()+" điểm đã xử lý");
        add(dateCard,bar,8);
        if(progress.last!=null&&editable())add(dateCard,button("Hoàn tác thay đổi gần nhất",false,()->persist(TripTodayLogic.undo(progress),"Đã hoàn tác.")),8);
        VisitRow next=TripTodayLogic.next(rows,progress);
        if(next!=null){
            LinearLayout p=paper(body,14);p.addView(text("ĐIỂM TIẾP THEO",12,true,R.color.gs_primary));
            add(p,text(safe(next.visit().name(),"Điểm dừng"),20,true,R.color.gs_text_primary),6);
            add(p,text(timeLabel(next.visit())+(next.trackable()&&TripTodayLogic.entry(progress,next.visit().id()).status==Status.ARRIVED?" · Đang ở điểm này":""),14,false,R.color.gs_text_secondary),3);
            if(!safe(next.visit().address(),"").isBlank())add(p,text(next.visit().address(),13,false,R.color.gs_text_secondary),4);
            add(p,button(next.trackable()?"Bản đồ / chỉ đường":"Mở bản đồ lịch",true,()->openSchedule(next)),10);
        } else if(!rows.isEmpty()){
            LinearLayout p=paper(body,14);p.addView(text("Bạn đã xử lý hết điểm của ngày này",17,true,R.color.gs_primary));
            add(p,text("Đây là ghi nhận cá nhân, không phải xác nhận hoàn tất các dịch vụ đã đặt.",13,false,R.color.gs_text_secondary),6);
            if(day<window.days())add(p,button("Xem ngày tiếp theo",true,()->chooseDay(day+1)),8);
        }
        add(body,text("Tiến độ từng điểm",19,true,R.color.gs_text_primary),18);
        if(rows.isEmpty()){
            LinearLayout p=paper(body,8);p.addView(text(workspace.hasDetail?"Ngày nghỉ hoặc chưa có kế hoạch":"Chưa tải chi tiết của ngày này",16,true,R.color.gs_text_primary));
            add(p,text("Bạn vẫn có thể mở lịch để bổ sung điểm hoặc xem ngày khác.",13,false,R.color.gs_text_secondary),5);
            add(p,button("Mở lịch trình",false,()->openSchedule(null)),8);
        }
        MaterialButton companion=button("AI \u0111\u1ed3ng h\u00e0nh",false,()->{
            if(!workspace.isCurrent(this)){lostAccess();return;}
            startActivity(TripCompanionPanel.intent(this,workspace.id,workspace.local,day));
        });companion.setTag("trip_today_companion");add(body,companion,8);
        for(VisitRow row:rows)point(row);
        if(visits.stream().anyMatch(v->v.day()<1||v.day()>TripTodayLogic.MAX_DAYS))add(body,text("Một số điểm có số ngày không hợp lệ. Mở lịch để cập nhật chúng.",12,false,R.color.gs_text_muted),8);
        add(body,text("Công cụ trong chuyến",19,true,R.color.gs_text_primary),18);
        LinearLayout tools=paper(body,8);LinearLayout links=horizontal();tools.addView(links,wrap());
        half(links,button("Chi tiêu",false,()->feature(TripExpensesActivity.class,null)),true);
        half(links,button("Nhật ký",false,()->feature(TripJournalActivity.class,null)),false);
        add(tools,button("Nhắc lịch theo giờ / vị trí",false,this::reminder),6);
        if(!unreadableProgress&&workspace.hasDetail&&progress.finishedAt<=0)add(tools,button("Tổng kết chuyến đi",true,this::confirmFinish),6);
        else if(progress.finishedAt>0)add(tools,text("Đã tổng kết nhưng vẫn có thể ghi chi tiêu, viết nhật ký hoặc mở lại tiến độ.",13,false,R.color.gs_text_secondary),6);
        scroll.post(()->scroll.scrollTo(0,y));
    }
    private String timeLabel(Visit v){return TripTodayLogic.minutes(v.time())<0?"Chưa xếp giờ":safe(v.time(),"Chưa xếp giờ").trim();}
    private String label(Status s){return switch(s){case ARRIVED->"Đã đến";case COMPLETED->"Hoàn thành";case SKIPPED->"Bỏ qua";default->"Chưa thực hiện";};}
    private void point(VisitRow row){
        Visit v=row.visit();Entry current=row.trackable()?TripTodayLogic.entry(progress,v.id()):new Entry();
        LinearLayout p=paper(body,8);LinearLayout top=horizontal();p.addView(top,wrap());
        TextView stamp=text(timeLabel(v),13,true,R.color.gs_primary);top.addView(stamp,new LinearLayout.LayoutParams(0,-2,1f));
        TextView state=text(!row.trackable()?"Chưa có mã điểm ổn định":label(current.status),12,true,current.status==Status.COMPLETED||current.status==Status.ARRIVED?R.color.gs_primary:R.color.gs_text_secondary);
        state.setGravity(Gravity.END);top.addView(state,new LinearLayout.LayoutParams(0,-2,1f));
        add(p,text(safe(v.name(),"Điểm dừng"),16,true,R.color.gs_text_primary),5);
        add(p,text(safe(v.address(),"Chưa có địa chỉ lưu trong lịch"),13,false,R.color.gs_text_secondary),3);
        if(current.status==Status.PENDING&&TripTodayLogic.overdue(window,v,now))add(p,text("Đã qua giờ dự kiến · Bạn vẫn có thể thực hiện điểm này.",12,false,R.color.gs_status_pending_text),5);
        if(current.arrivedAt>0)add(p,text("Giờ ghi nhận đến: "+TripTodayLogic.timestamp(current.arrivedAt)+" (VN)",12,false,R.color.gs_text_muted),5);
        if(current.completedAt>0)add(p,text("Giờ hoàn thành: "+TripTodayLogic.timestamp(current.completedAt)+" (VN)",12,false,R.color.gs_text_muted),4);
        if(current.skippedAt>0)add(p,text("Giờ bỏ qua: "+TripTodayLogic.timestamp(current.skippedAt)+" (VN)",12,false,R.color.gs_text_muted),4);
        if(!safe(current.note,"").isBlank())add(p,text("Ghi chú cá nhân: "+current.note,13,false,R.color.gs_text_secondary),5);
        if(!row.trackable())add(p,text("Cập nhật hoặc mở lịch để nhận mã điểm chính xác; chưa thể lưu tiến độ cho điểm này.",12,false,R.color.gs_text_muted),5);
        else if(editable()){
            LinearLayout main=horizontal();add(p,main,8);
            if(current.status==Status.PENDING){
                half(main,button("Đã đến",true,()->change(row,Status.ARRIVED,null)),true);
                half(main,button("Bỏ qua",false,()->skip(row)),false);
            }else if(current.status==Status.ARRIVED){
                half(main,button("Hoàn thành",true,()->change(row,Status.COMPLETED,null)),true);
                half(main,button("Bỏ qua",false,()->skip(row)),false);
            }else{
                half(main,button("Đặt lại tiến độ",false,()->new MaterialAlertDialogBuilder(this).setTitle("Đặt lại điểm này?")
                    .setMessage("Chỉ đổi tiến độ cá nhân; đơn đặt và lịch trình được giữ nguyên.").setNegativeButton("Hủy",null)
                    .setPositiveButton("Đặt lại",(d,w)->change(row,Status.PENDING,null)).show()),true);
            }
        }
        LinearLayout secondary=horizontal();add(p,secondary,4);
        half(secondary,button("Bản đồ",false,()->openSchedule(row)),true);
        half(secondary,button("Công cụ điểm ▾",false,()->pointTools(row)),false);
    }
    private void pointTools(VisitRow row){
        List<String> labels=new ArrayList<>();List<Runnable> actions=new ArrayList<>();
        labels.add("Ghi chi tiêu");actions.add(()->feature(TripExpensesActivity.class,row));
        labels.add("Lưu kỷ niệm");actions.add(()->feature(TripJournalActivity.class,row));
        if(row.trackable()){labels.add("Xem thời tiết tại điểm");actions.add(()->feature(TripWeatherActivity.class,row));}
        if(row.trackable()&&editable()){labels.add("Ghi chú cá nhân");actions.add(()->editNote(row,TripTodayLogic.entry(progress,row.visit().id()).note));}
        new MaterialAlertDialogBuilder(this).setTitle(safe(row.visit().name(),"Công cụ điểm dừng")).setItems(labels.toArray(new String[0]),(d,w)->actions.get(w).run()).setNegativeButton("Đóng",null).show();
    }
    private void chooseDay(int d){manualDay=true;day=boundDay(d);render(false);}
    private void dayPicker(){
        String[] options=new String[window.days()];for(int i=0;i<options.length;i++)options[i]=TripTodayLogic.dayLabel(window,i+1);
        new MaterialAlertDialogBuilder(this).setTitle("Chọn ngày").setSingleChoiceItems(options,day-1,(d,w)->{d.dismiss();chooseDay(w+1);}).setNegativeButton("Đóng",null).show();
    }
    private void skip(VisitRow row){inputNote("Bỏ qua điểm này?","Lý do (không bắt buộc)",TripTodayLogic.entry(progress,row.visit().id()).note,
            note->change(row,Status.SKIPPED,note));}
    private void editNote(VisitRow row,String note){inputNote("Ghi chú riêng","Không chia sẻ với thành viên khác",note,
            value->persist(TripTodayLogic.note(progress,row,value,System.currentTimeMillis()),"Đã lưu ghi chú."));}
    private interface NoteAction{void apply(String note);}
    private void inputNote(String title,String hint,String initial,NoteAction action){
        LinearLayout box=vertical();box.setPadding(dp(22),dp(10),dp(22),dp(8));EditText edit=new EditText(this);edit.setHint(hint);edit.setText(safe(initial,""));edit.setMinLines(2);edit.setMaxLines(5);edit.setFilters(new InputFilter[]{new InputFilter.LengthFilter(500)});box.addView(edit,wrap());
        new MaterialAlertDialogBuilder(this).setTitle(title).setView(box).setNegativeButton("Hủy",null)
            .setPositiveButton("Lưu",(d,w)->action.apply(edit.getText().toString())).show();
    }
    private void change(VisitRow row,Status target,String note){
        if(!editable())return;
        Runnable save=()->persist(TripTodayLogic.change(progress,row,target,note,System.currentTimeMillis()),"Đã ghi tiến độ cá nhân.");
        if(window.relation()==Relative.TODAY&&row.visit().day()>window.recommendedDay()&&target!=Status.PENDING){
            new MaterialAlertDialogBuilder(this).setTitle("Điểm thuộc ngày tương lai")
                .setMessage("Bạn đang ghi tiến độ vào thời điểm hiện tại cho một điểm trong ngày tới. Lịch/đơn không bị thay đổi.")
                .setNegativeButton("Hủy",null).setPositiveButton("Ghi nhận",(d,w)->save.run()).show();
        }else save.run();
    }
    private void confirmFinish(){
        int remaining=0;for(int d=1;d<=window.days();d++){Counts c=TripTodayLogic.counts(TripTodayLogic.rows(visits,d),progress);remaining+=c.pending()+c.arrived();}
        new MaterialAlertDialogBuilder(this).setTitle("Tổng kết tiến độ chuyến đi?")
            .setMessage((remaining>0?"Còn "+remaining+" điểm chưa xử lý. ":"")+"Các điểm này vẫn giữ nguyên trạng thái. Việc tổng kết chỉ lưu trên máy, không xác nhận hoặc hủy đơn dịch vụ.")
            .setNegativeButton("Quay lại",null).setPositiveButton("Tổng kết",(d,w)->persist(TripTodayLogic.finish(progress,System.currentTimeMillis()),"Đã tổng kết trên máy.")).show();
    }
    private void persist(Progress candidate,String success){
        if(!workspace.isCurrent(this)){lostAccess();return;}
        if(unreadableProgress||!workspace.hasDetail){toast("Chưa thể ghi tiến độ; dữ liệu cũ không bị ghi đè.");return;}
        if(candidate==null){toast("Không có thay đổi hoặc thao tác không còn hợp lệ.");return;}
        if(!workspace.write(STORE,candidate)){toast("Chưa thể lưu tiến độ. Dữ liệu trước đó vẫn được giữ. Thử lại.");return;}
        progress=candidate;render(true);toast(success);if(workspace.local)com.greensteps.mobile.widget.TripWidgetProvider.changed(this);
    }
    private void reminder(){
        if(!workspace.isCurrent(this)){lostAccess();return;}
        TripHubData.Trip trip=new TripHubData.Trip(workspace.id,workspace.title,workspace.destination,String.valueOf(workspace.days),workspace.local);
        TripHubData.Detail detail=new TripHubData.Detail(workspace.title,workspace.destination,workspace.startDate,workspace.endDate,workspace.stops);
        // Existing opt-in and alarm replacement path; no duplicate notification mechanism.
        TripReminderUi.showTrip(this,trip,!workspace.hasDetail||window.relation()==Relative.INVALID||window.relation()==Relative.UNDATED?null:detail,workspace.local?null:workspace.scope);
    }
    private void openSchedule(VisitRow row){
        if(!workspace.isCurrent(this)){lostAccess();return;}
        if(!workspace.local&&!NetworkMonitorReceiver.isConnected(this)){
            new MaterialAlertDialogBuilder(this).setTitle("Đang mất kết nối")
                .setMessage("Cần mạng để mở bản đồ của lịch tài khoản. Bạn vẫn xem được ngày, giờ và địa chỉ đã lưu tại đây.")
                .setPositiveButton("Đóng",null).show();return;
        }
        Intent i=new Intent(this,ScheduleEditorActivity.class).putExtra("id",workspace.id).putExtra("title",workspace.title).putExtra("local_draft",workspace.local)
            .putExtra("focus_day",row==null?day:row.visit().day());
        if(row!=null&&row.trackable())i.putExtra("focus_stop_id",row.visit().id());
        if(workspace.local)i.putExtra("source_tour_id",new com.greensteps.mobile.data.local.LocalTourDraftStore(this).sourceTourFor(workspace.id));
        startActivity(i);
    }
    private void feature(Class<?> target,VisitRow row){
        if(!workspace.isCurrent(this)){lostAccess();return;}
        Intent i=TripWorkspace.intent(this,target,workspace.id,workspace.local);
        if(row!=null&&row.trackable())i.putExtra("stop_id",row.visit().id()).putExtra("stop_name",row.visit().name());
        startActivity(i);
    }
}