package com.greensteps.mobile.ui;

import android.content.Intent;
import android.os.Bundle;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.greensteps.mobile.R;
import com.greensteps.mobile.data.local.*;
import com.greensteps.mobile.data.model.FullApiModels;
import com.greensteps.mobile.data.network.ApiClient;
import com.greensteps.mobile.util.*;
import retrofit2.*;

/** Single entry point for private planning tools. No payment or cloud writes from this view. */
public final class TripOverviewActivity extends AppCompatActivity {
    private TripWorkspace workspace;
    private LinearLayout content;
    private int generation;
    private Call<FullApiModels.ItineraryDetailResponse> fetch;
    private String refreshState="";
    private boolean checkingAccess;
    private boolean exportOwner, exporting;
    private static final java.util.concurrent.ExecutorService EXPORT_IO=java.util.concurrent.Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"trip-pdf-export");t.setDaemon(true);return t;});

    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(getColor(R.color.gs_bg_canvas));
        LinearLayout header=new LinearLayout(this);header.setGravity(Gravity.CENTER_VERTICAL);header.setPadding(dp(8),0,dp(16),0);
        header.setBackgroundColor(getColor(R.color.gs_bg_primary));
        ImageButton back=new ImageButton(this);back.setImageResource(R.drawable.ic_arrow_back);back.setContentDescription("Quay lại");
        android.util.TypedValue ripple=new android.util.TypedValue();getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless,ripple,true);if(ripple.resourceId!=0)back.setBackgroundResource(ripple.resourceId);
        header.addView(back,new LinearLayout.LayoutParams(dp(48),dp(52)));back.setOnClickListener(v->finish());
        TextView h=text("Chuyến đi của tôi",19,true);header.addView(h,new LinearLayout.LayoutParams(0,-2,1));
        root.addView(header,new LinearLayout.LayoutParams(-1,-2));
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);
        content=new LinearLayout(this);content.setOrientation(LinearLayout.VERTICAL);content.setPadding(dp(16),dp(12),dp(16),dp(20));
        scroll.addView(content);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));setContentView(root);InsetsHelper.applyTopAndBottomInsets(root);
    }
    @Override protected void onResume(){super.onResume();refresh();}
    @Override protected void onPause(){super.onPause();generation++;exporting=false;exportOwner=false;if(fetch!=null){fetch.cancel();fetch=null;}}
    private int dp(float v){return Math.round(v*getResources().getDisplayMetrics().density);}
    private TextView text(String s,int size,boolean bold){
        var t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(getColor(R.color.gs_text_primary));
        if(bold)t.setTypeface(t.getTypeface(),Typeface.BOLD);return t;
    }
    private TextView small(String value){TextView t=text(value,12,false);t.setTextColor(getColor(R.color.gs_text_secondary));return t;}
    private void space(int height){View v=new View(this);content.addView(v,new LinearLayout.LayoutParams(1,dp(height)));}
    private String safe(String s,String d){return s==null||CompatText.isBlank(s)?d:s;}
    private void refresh(){
        int token=++generation;if(fetch!=null)fetch.cancel();
        workspace=TripWorkspace.open(this,getIntent());
        if(workspace==null){Toast.makeText(this,"Chuyến đi không còn truy cập được trên thiết bị/tài khoản này.",Toast.LENGTH_LONG).show();finish();return;}
        checkingAccess=!workspace.local&&NetworkMonitorReceiver.isConnected(this);
        exportOwner=workspace.local;
        refreshState=workspace.local?"Lịch trên thiết bị · Dùng được khi mất mạng":
            NetworkMonitorReceiver.isConnected(this)?"Đang kiểm tra bản lịch mới nhất…":"Ngoại tuyến · Bản lưu gần nhất";
        render();
        if(workspace.local||!NetworkMonitorReceiver.isConnected(this))return;
        final TripWorkspace original=workspace;String scope=original.scope;
        fetch=ApiClient.get(this).getItineraryDetail(original.id);
        fetch.enqueue(new Callback<>(){
            @Override public void onResponse(Call<FullApiModels.ItineraryDetailResponse> c,Response<FullApiModels.ItineraryDetailResponse> r){
                if(token!=generation||isFinishing()||isDestroyed()||workspace!=original||!original.isCurrent(TripOverviewActivity.this))return;
                fetch=null;checkingAccess=false;
                if((r.code()==401||r.code()==403||r.code()==404)){
                    // Revoked access is not a network failure or a reason to show the old cloud snapshot.
                    new TripHubCache(TripOverviewActivity.this).invalidateTrip(scope,original.id);
                    Toast.makeText(TripOverviewActivity.this,"Chuyến đi không còn quyền truy cập. Hãy kiểm tra tài khoản hoặc lời mời.",Toast.LENGTH_LONG).show();finish();return;
                }
                if(r.isSuccessful()&&r.body()!=null&&original.id.equals(r.body().id)){
                    new TripHubCache(TripOverviewActivity.this).saveDetail(scope,r.body());
                    workspace=TripWorkspace.open(TripOverviewActivity.this,getIntent());
                    if(workspace==null){finish();return;}
                    exportOwner=ownsCloud(r.body(),workspace);
                    refreshState="Lịch đã cập nhật · Công cụ cá nhân lưu trên thiết bị";
                }else refreshState="Chưa cập nhật được; đang xem bản lưu.";
                render();
            }
            @Override public void onFailure(Call<FullApiModels.ItineraryDetailResponse> c,Throwable e){
                if(token!=generation||isFinishing()||isDestroyed()||c.isCanceled())return;
                fetch=null;checkingAccess=false;refreshState="Chưa kết nối được; đang xem bản lưu.";render();
            }
        });
    }
    private void render(){
        if(workspace==null||!workspace.isCurrent(this)){finish();return;}
        // Preserve the user's scroll while returning from tools or applying an online refresh.
        ScrollView scroll=(ScrollView)content.getParent();int y=scroll.getScrollY();
        content.removeAllViews();
        if(checkingAccess){content.addView(text("Đang xác minh quyền truy cập…",18,true));content.addView(small("Chờ một chút trước khi mở lịch tài khoản."));return;}
        LinearLayout intro=new LinearLayout(this);intro.setId(R.id.tripOverviewIntro);intro.setOrientation(LinearLayout.VERTICAL);
        intro.setPadding(dp(14),dp(12),dp(14),dp(12));intro.setBackgroundResource(R.drawable.gs_paper);
        content.addView(intro,new LinearLayout.LayoutParams(-1,-2));
        TextView tripTitle=text(workspace.title,25,true);
        if(android.os.Build.VERSION.SDK_INT>=28)tripTitle.setAccessibilityHeading(true);
        intro.addView(tripTitle);
        String subtitle=safe(workspace.destination,"Chưa chọn điểm đến")+" · "+workspace.days+" ngày";
        intro.addView(small(subtitle));
        if(workspace.local&&new LocalTourDraftStore(this).isArchived(workspace.id)){
            TextView archive=small("Đã lưu trữ · Dữ liệu riêng vẫn còn trên máy.");intro.addView(archive);
            MaterialButton restore=new CinematicButton(this,null,com.google.android.material.R.attr.materialButtonOutlinedStyle);
            restore.setText("Khôi phục chuyến đi");intro.addView(restore);
            restore.setOnClickListener(v->{if(new LocalTourDraftStore(this).setArchived(workspace.id,false))refresh();else Toast.makeText(this,"Chưa khôi phục được.",Toast.LENGTH_SHORT).show();});
        }
        if(workspace.startDate!=null&&!CompatText.isBlank(workspace.startDate))intro.addView(small(workspace.startDate+" – "+safe(workspace.endDate,"Chưa xác định")));
        TextView state=small(refreshState);state.setPadding(0,dp(7),0,0);state.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);intro.addView(state);
        space(12);
        MaterialButton action=new CinematicButton(this);action.setText("Xem hôm nay");action.setMinimumHeight(dp(48));
        content.addView(action,new LinearLayout.LayoutParams(-1,-2));action.setOnClickListener(v->launch(TripTodayActivity.class));
        MaterialButton companion=new CinematicButton(this,null,com.google.android.material.R.attr.materialButtonOutlinedStyle);
        companion.setText("AI \u0111\u1ed3ng h\u00e0nh");companion.setAllCaps(false);companion.setMinimumHeight(dp(48));companion.setTag("trip_overview_companion");
        companion.setEnabled(workspace.hasDetail);content.addView(companion,new LinearLayout.LayoutParams(-1,-2));
        if(workspace.hasDetail){TextView companionHint=small(TripCompanionPanel.localHint(TripCompanionPanel.localSnapshot(this,workspace,0)));companionHint.setTag("trip_overview_companion_hint");content.addView(companionHint);}
        companion.setOnClickListener(v->{if(workspace!=null&&workspace.isCurrent(this))startActivity(TripCompanionPanel.intent(this,workspace.id,workspace.local,0));});
        content.addView(text("CÔNG CỤ CHUYẾN ĐI",13,true));space(4);
        LinearLayout row1=toolRow();tool(row1,R.drawable.ic_nav_itinerary,"trip_tool_schedule","Lịch trình","Bản đồ, giờ và điểm dừng",()->openEditor());tool(row1,R.drawable.ic_wallet,"trip_tool_expenses","Chi tiêu","Thực chi và chia tiền",()->launch(TripExpensesActivity.class));
        LinearLayout row2=toolRow();tool(row2,R.drawable.ic_trip_checklist,"trip_tool_checklist","Chuẩn bị","Checklist hành lý",()->launch(TripChecklistActivity.class));tool(row2,R.drawable.ic_trip_journal,"trip_tool_journal","Nhật ký","Ghi chú, ảnh riêng tư",()->launch(TripJournalActivity.class));
        space(8);
        MaterialButton documents=new CinematicButton(this,null,com.google.android.material.R.attr.materialButtonOutlinedStyle);
        documents.setText("Tài liệu chuyến đi");documents.setMinimumHeight(dp(48));documents.setAllCaps(false);
        content.addView(documents,new LinearLayout.LayoutParams(-1,-2));documents.setOnClickListener(v->launch(TripDocumentsActivity.class));
        MaterialButton share=new CinematicButton(this,null,com.google.android.material.R.attr.materialButtonOutlinedStyle);
        share.setText("Chia sẻ lịch trình PDF");share.setMinimumHeight(dp(48));share.setEnabled(workspace.hasDetail&&(workspace.local||exportOwner)&&!exporting);
        content.addView(share,new LinearLayout.LayoutParams(-1,-2));share.setOnClickListener(v->confirmExport());
        MaterialButton calendar=new CinematicButton(this,null,com.google.android.material.R.attr.materialButtonOutlinedStyle);
        calendar.setText("Xuất lịch (.ics)");calendar.setMinimumHeight(dp(48));calendar.setEnabled(workspace.hasDetail&&(workspace.local||exportOwner)&&!exporting);
        content.addView(calendar,new LinearLayout.LayoutParams(-1,-2));calendar.setOnClickListener(v->beginCalendarExport());
        if(!workspace.local&&!exportOwner)content.addView(small("Chỉ chủ chuyến đi đã xác minh quyền qua mạng mới có thể chia sẻ PDF."));
        space(6);TextView note=small("Các công cụ cá nhân lưu trên thiết bị này; không tự chia sẻ hoặc thanh toán.");content.addView(note);
        if(workspace.plannedCost>=0){space(10);content.addView(text("Ngân sách dự kiến",13,false));content.addView(text(workspace.plannedCost==0?"0 ₫ / chưa nhập dự toán":FormatUtils.money(workspace.plannedCost),20,true));content.addView(small("Không phải chi phí đã thanh toán."));}
        space(16);LinearLayout timelineHead=new LinearLayout(this);timelineHead.setGravity(Gravity.CENTER_VERTICAL);
        timelineHead.addView(text("Lịch trình",19,true),new LinearLayout.LayoutParams(0,-2,1));
        MaterialButton remind=new CinematicButton(this,null,com.google.android.material.R.attr.materialButtonOutlinedStyle);remind.setText("Nhắc lịch");remind.setMinimumHeight(dp(48));timelineHead.addView(remind);
        remind.setOnClickListener(v->reminder());content.addView(timelineHead);
        if(!workspace.hasDetail)content.addView(small("Chưa có chi tiết ngoại tuyến. Cập nhật khi có mạng."));
        else if(workspace.stops.isEmpty())content.addView(small("Chưa có điểm dừng. Mở lịch để thêm hoạt động."));
        int last=0;
        for(var stop:workspace.stops){
            if(stop==null)continue;
            if(stop.day()!=last){last=stop.day();space(10);content.addView(text("NGÀY "+last,13,true));}
            TextView point=text((stop.time()==null||CompatText.isBlank(stop.time())?"":stop.time()+" · ")+safe(stop.name(),"Điểm dừng"),15,false);
            point.setPadding(dp(6),dp(7),dp(6),0);content.addView(point);
            if(stop.address()!=null&&!CompatText.isBlank(stop.address())){TextView address=small(stop.address());address.setPadding(dp(6),0,dp(6),dp(4));content.addView(address);}
        }
        scroll.post(()->scroll.scrollTo(0,y));
    }
    private boolean compactTools(){
        var config=getResources().getConfiguration();
        return config.screenWidthDp<360||config.fontScale>=1.3f;
    }
    private LinearLayout toolRow(){
        LinearLayout r=new LinearLayout(this);
        r.setOrientation(compactTools()?LinearLayout.VERTICAL:LinearLayout.HORIZONTAL);
        content.addView(r,new LinearLayout.LayoutParams(-1,-2));return r;
    }
    private void tool(LinearLayout row,int icon,String tag,String title,String subtitle,Runnable open){
        boolean compact=compactTools();
        var profile=EnvironmentVisuals.profile(EnvironmentVisuals.last(this));
        var world=EnvironmentVisuals.world(profile);
        boolean dark=(getResources().getConfiguration().uiMode&android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                ==android.content.res.Configuration.UI_MODE_NIGHT_YES;
        int accent=dark?profile.accent():profile.ink();
        int paper=dark?androidx.core.graphics.ColorUtils.blendARGB(world.darkPaper(),getColor(R.color.gs_bg_primary),.22f)
                :androidx.core.graphics.ColorUtils.blendARGB(world.paper(),getColor(R.color.gs_bg_primary),.36f);
        int outline=dark?world.darkOutline():world.outline();
        CinematicActionLayout tile=new CinematicActionLayout(this);tile.setTag(tag);tile.setOrientation(compact?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);
        tile.setPadding(dp(10),dp(10),dp(10),dp(10));tile.setGravity(Gravity.CENTER_VERTICAL);
        tile.setMinimumHeight(dp(compact?68:90));
        var surface=new android.graphics.drawable.GradientDrawable();surface.setColor(paper);surface.setCornerRadius(dp(8));surface.setStroke(dp(1),outline);
        tile.setBackground(surface);tile.setClipToOutline(true);
        android.util.TypedValue ripple=new android.util.TypedValue();
        if(getTheme().resolveAttribute(android.R.attr.selectableItemBackground,ripple,true)&&ripple.resourceId!=0)
            tile.setForeground(androidx.core.content.ContextCompat.getDrawable(this,ripple.resourceId));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(compact?-1:0,compact?-2:-1,compact?0:1);
        lp.setMargins(dp(3),dp(3),dp(3),dp(3));row.addView(tile,lp);
        LinearLayout labels=new LinearLayout(this);labels.setOrientation(LinearLayout.VERTICAL);labels.setGravity(Gravity.CENTER_VERTICAL);
        TextView heading=text(title,16,true);heading.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        TextView detail=small(subtitle);detail.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        ImageView symbol=new ImageView(this);symbol.setImageResource(icon);symbol.setColorFilter(accent);
        symbol.setPadding(dp(7),dp(7),dp(7),dp(7));symbol.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        var medallion=new android.graphics.drawable.GradientDrawable();medallion.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        medallion.setColor(androidx.core.graphics.ColorUtils.blendARGB(paper,dark?accent:profile.soft(),dark?.16f:.57f));
        medallion.setStroke(dp(1),outline);symbol.setBackground(medallion);
        LinearLayout.LayoutParams symbolParams=new LinearLayout.LayoutParams(dp(34),dp(34));symbolParams.setMarginEnd(dp(8));
        if(compact){
            tile.addView(symbol,symbolParams);
            tile.addView(labels,new LinearLayout.LayoutParams(0,-2,1));
            labels.addView(heading);labels.addView(detail);
        }else{
            LinearLayout top=new LinearLayout(this);top.setGravity(Gravity.CENTER_VERTICAL);
            top.addView(symbol,symbolParams);top.addView(heading,new LinearLayout.LayoutParams(0,-2,1));
            tile.addView(top,new LinearLayout.LayoutParams(-1,-2));
            detail.setPadding(0,dp(5),0,0);tile.addView(detail,new LinearLayout.LayoutParams(-1,-2));
        }
        tile.setContentDescription(title+". "+subtitle);tile.setFocusable(true);tile.setClickable(true);tile.setOnClickListener(v->open.run());
    }
    private void launch(Class<?> activity){
        if(workspace==null||!workspace.isCurrent(this)){finish();return;}
        startActivity(TripWorkspace.intent(this,activity,workspace.id,workspace.local));
    }
    private void reminder(){
        if(workspace==null||!workspace.isCurrent(this)){finish();return;}
        if(workspace.local&&new LocalTourDraftStore(this).isArchived(workspace.id)){Toast.makeText(this,"Khôi phục chuyến đi trước khi bật nhắc lịch.",Toast.LENGTH_SHORT).show();return;}
        TripHubData.Trip row=new TripHubData.Trip(workspace.id,workspace.title,workspace.destination,String.valueOf(workspace.days),workspace.local);
        TripHubData.Detail detail=new TripHubData.Detail(workspace.title,workspace.destination,workspace.startDate,workspace.endDate,workspace.stops);
        TripReminderUi.showTrip(this,row,workspace.hasDetail?detail:null,workspace.local?null:workspace.scope);
    }
    private boolean ownsCloud(FullApiModels.ItineraryDetailResponse detail,TripWorkspace trip){
        String user=new SessionManager(this).getUserId();
        return !trip.local&&detail!=null&&trip.id.equals(detail.id)&&user!=null&&!CompatText.isBlank(user)&&user.equals(detail.userId)
                &&(detail.collaborationRole==null||CompatText.isBlank(detail.collaborationRole)||"owner".equals(detail.collaborationRole));
    }
    private void confirmExport(){
        if(exporting||workspace==null||!workspace.isCurrent(this)||!workspace.hasDetail||(!workspace.local&&!exportOwner))return;
        final int version=generation;final TripWorkspace snapshot=workspace;
        new MaterialAlertDialogBuilder(this).setTitle("Chia sẻ lịch trình PDF")
                .setMessage("PDF gồm tên chuyến, ngày, giờ, tên điểm dừng và địa chỉ. Không xuất chi phí, vé, ảnh, thông tin tài khoản hoặc ghi chú riêng. Người nhận có thể lưu bản sao.")
                .setNegativeButton("Hủy",null).setPositiveButton("Tạo PDF",(d,w)->{
                    if(version!=generation||workspace!=snapshot||!snapshot.isCurrent(this))return;
                    prepareExport(snapshot);
                }).show();
    }
    private void prepareExport(TripWorkspace original){
        if(exporting)return;exporting=true;int version=++generation;render();
        if(original.local){writeExport(original,version);return;}
        if(!NetworkMonitorReceiver.isConnected(this)){exporting=false;exportOwner=false;render();Toast.makeText(this,"Cần kết nối mạng để xác minh quyền chia sẻ.",Toast.LENGTH_LONG).show();return;}
        fetch=ApiClient.get(this).getItineraryDetail(original.id);
        fetch.enqueue(new Callback<>(){
            public void onResponse(Call<FullApiModels.ItineraryDetailResponse> c,Response<FullApiModels.ItineraryDetailResponse> r){
                if(version!=generation||isDestroyed()||isFinishing()||!original.isCurrent(TripOverviewActivity.this))return;
                fetch=null;
                if(!r.isSuccessful()||!ownsCloud(r.body(),original)){
                    exporting=false;exportOwner=false;
                    if(r.code()==401||r.code()==403||r.code()==404)new TripHubCache(TripOverviewActivity.this).invalidateTrip(original.scope,original.id);
                    Toast.makeText(TripOverviewActivity.this,"Không xác minh được quyền chia sẻ. Chưa tạo PDF.",Toast.LENGTH_LONG).show();render();return;
                }
                new TripHubCache(TripOverviewActivity.this).saveDetail(original.scope,r.body());
                workspace=TripWorkspace.open(TripOverviewActivity.this,getIntent());
                if(workspace==null||!workspace.hasDetail){exporting=false;finish();return;}
                exportOwner=true;writeExport(workspace,version);
            }
            public void onFailure(Call<FullApiModels.ItineraryDetailResponse> c,Throwable t){
                if(version!=generation||isDestroyed()||isFinishing()||c.isCanceled())return;fetch=null;exporting=false;exportOwner=false;render();
                Toast.makeText(TripOverviewActivity.this,"Không xác minh được quyền. Chưa tạo PDF.",Toast.LENGTH_LONG).show();
            }
        });
    }
    private void writeExport(TripWorkspace snapshot,int version){
        final android.content.Context app=getApplicationContext();
        EXPORT_IO.execute(()->{
            java.io.File file=null;
            try{file=TripPdfExporter.create(app,snapshot);}catch(java.io.IOException|RuntimeException ignored){}
            final java.io.File result=file;
            runOnUiThread(()->{
                if(version!=generation||isDestroyed()||isFinishing()||workspace!=snapshot||!snapshot.isCurrent(this)){TripPdfExporter.discard(app,result);return;}
                exporting=false;render();
                if(result==null){Toast.makeText(this,"Chưa tạo được PDF. Kiểm tra dung lượng và thử lại.",Toast.LENGTH_LONG).show();return;}
                try{Intent chooser=Intent.createChooser(TripPdfExporter.shareIntent(this,result),"Chia sẻ lịch trình");startActivity(chooser);}
                catch(java.io.IOException|RuntimeException e){TripPdfExporter.discard(app,result);Toast.makeText(this,"Không có ứng dụng nhận PDF.",Toast.LENGTH_LONG).show();}
            });
        });
    }
    private void beginCalendarExport(){
        if(exporting||workspace==null||!workspace.hasDetail||!workspace.isCurrent(this)||(!workspace.local&&!exportOwner))return;
        TripWorkspace original=workspace;
        if(original.local){previewCalendar(original,generation);return;}
        if(!NetworkMonitorReceiver.isConnected(this)){exportOwner=false;render();Toast.makeText(this,"Cần mạng để xác minh quyền xuất lịch.",Toast.LENGTH_LONG).show();return;}
        exporting=true;int version=++generation;render();
        fetch=ApiClient.get(this).getItineraryDetail(original.id);
        fetch.enqueue(new Callback<>(){
            public void onResponse(Call<FullApiModels.ItineraryDetailResponse> c,Response<FullApiModels.ItineraryDetailResponse> r){
                if(version!=generation||workspace!=original||isFinishing()||isDestroyed()||!original.isCurrent(TripOverviewActivity.this))return;
                fetch=null;exporting=false;
                if(!r.isSuccessful()||!ownsCloud(r.body(),original)){
                    exportOwner=false;
                    if(r.code()==401||r.code()==403||r.code()==404){new TripHubCache(TripOverviewActivity.this).invalidateTrip(original.scope,original.id);finish();return;}
                    render();Toast.makeText(TripOverviewActivity.this,"Không xác minh được quyền. Chưa xuất lịch.",Toast.LENGTH_LONG).show();return;
                }
                new TripHubCache(TripOverviewActivity.this).saveDetail(original.scope,r.body());
                workspace=TripWorkspace.open(TripOverviewActivity.this,getIntent());
                if(workspace==null||!workspace.hasDetail){finish();return;}
                exportOwner=true;render();previewCalendar(workspace,version);
            }
            public void onFailure(Call<FullApiModels.ItineraryDetailResponse> c,Throwable e){
                if(version!=generation||isFinishing()||isDestroyed()||c.isCanceled())return;
                fetch=null;exporting=false;exportOwner=false;render();Toast.makeText(TripOverviewActivity.this,"Không xác minh được quyền. Chưa xuất lịch.",Toast.LENGTH_LONG).show();
            }
        });
    }
    private void previewCalendar(TripWorkspace snapshot,int version){
        final com.greensteps.mobile.domain.TripCalendar.Preview preview;
        try{preview=TripCalendarExporter.preview(snapshot);}
        catch(RuntimeException e){Toast.makeText(this,"Lịch quá lớn hoặc chưa hợp lệ để xuất.",Toast.LENGTH_LONG).show();return;}
        String message="Xuất "+preview.events().size()+" điểm có ngày và giờ bắt đầu (giờ Việt Nam). Bỏ qua "+preview.skipped()+" điểm chưa đủ ngày, giờ hoặc nội dung hợp lệ.\n\n"
            +"Chỉ gồm tên chuyến, tên điểm dừng, ngày giờ và địa chỉ. Không kèm thời lượng tự đoán, vé, chi phí, ghi chú, ảnh hoặc thông tin tài khoản.\n\n"
            +"Đây là bản chụp một lần, không tự đồng bộ khi lịch thay đổi. Ứng dụng nhận tệp có thể lưu bản sao; khi nhập lại có thể bị trùng.";
        MaterialAlertDialogBuilder dialog=new MaterialAlertDialogBuilder(this).setTitle("Xuất lịch sang ứng dụng lịch").setMessage(message).setNegativeButton("Đóng",null);
        if(!preview.events().isEmpty())dialog.setPositiveButton("Tạo và chọn ứng dụng",(d,w)->{
            if(version!=generation||workspace!=snapshot||!snapshot.isCurrent(this)||exporting||(!snapshot.local&&!exportOwner))return;
            confirmCalendarAccess(snapshot,preview);
        });
        dialog.show();
    }
    private void confirmCalendarAccess(TripWorkspace original,com.greensteps.mobile.domain.TripCalendar.Preview approved){
        if(original.local){writeCalendar(original,approved);return;}
        if(!NetworkMonitorReceiver.isConnected(this)){exportOwner=false;render();Toast.makeText(this,"Cần mạng để xác minh quyền xuất lịch.",Toast.LENGTH_LONG).show();return;}
        exporting=true;int version=++generation;render();
        fetch=ApiClient.get(this).getItineraryDetail(original.id);
        fetch.enqueue(new Callback<>(){
            public void onResponse(Call<FullApiModels.ItineraryDetailResponse> c,Response<FullApiModels.ItineraryDetailResponse> r){
                if(version!=generation||workspace!=original||isFinishing()||isDestroyed()||!original.isCurrent(TripOverviewActivity.this))return;
                fetch=null;exporting=false;
                if(!r.isSuccessful()||!ownsCloud(r.body(),original)){
                    exportOwner=false;
                    if(r.code()==401||r.code()==403||r.code()==404){new TripHubCache(TripOverviewActivity.this).invalidateTrip(original.scope,original.id);finish();return;}
                    render();Toast.makeText(TripOverviewActivity.this,"Không còn xác minh được quyền. Chưa xuất lịch.",Toast.LENGTH_LONG).show();return;
                }
                new TripHubCache(TripOverviewActivity.this).saveDetail(original.scope,r.body());
                workspace=TripWorkspace.open(TripOverviewActivity.this,getIntent());
                if(workspace==null||!workspace.hasDetail){finish();return;}
                exportOwner=true;render();
                com.greensteps.mobile.domain.TripCalendar.Preview latest;
                try{latest=TripCalendarExporter.preview(workspace);}
                catch(RuntimeException e){Toast.makeText(TripOverviewActivity.this,"Lịch đã thay đổi hoặc quá lớn. Chưa xuất lịch.",Toast.LENGTH_LONG).show();return;}
                if(!approved.equals(latest)){
                    Toast.makeText(TripOverviewActivity.this,"Lịch vừa thay đổi; vui lòng xem lại.",Toast.LENGTH_LONG).show();
                    previewCalendar(workspace,version);return;
                }
                writeCalendar(workspace,latest);
            }
            public void onFailure(Call<FullApiModels.ItineraryDetailResponse> c,Throwable e){
                if(version!=generation||isFinishing()||isDestroyed()||c.isCanceled())return;
                fetch=null;exporting=false;exportOwner=false;render();Toast.makeText(TripOverviewActivity.this,"Không xác minh được quyền. Chưa xuất lịch.",Toast.LENGTH_LONG).show();
            }
        });
    }
    private void writeCalendar(TripWorkspace snapshot,com.greensteps.mobile.domain.TripCalendar.Preview preview){
        exporting=true;int version=++generation;render();
        android.content.Context app=getApplicationContext();
        EXPORT_IO.execute(()->{
            java.io.File file=null;
            try{file=TripCalendarExporter.create(app,snapshot,preview);}catch(java.io.IOException|RuntimeException ignored){}
            final java.io.File result=file;
            runOnUiThread(()->{
                if(version!=generation||isDestroyed()||isFinishing()||workspace!=snapshot||!snapshot.isCurrent(this)){TripCalendarExporter.discard(app,result);return;}
                exporting=false;render();
                if(result==null){Toast.makeText(this,"Chưa tạo được tệp lịch. Hãy thử lại.",Toast.LENGTH_LONG).show();return;}
                try{startActivity(Intent.createChooser(TripCalendarExporter.shareIntent(this,result),"Chọn ứng dụng lưu hoặc chia sẻ lịch"));}
                catch(java.io.IOException|RuntimeException e){TripCalendarExporter.discard(app,result);Toast.makeText(this,"Không có ứng dụng nhận tệp lịch.",Toast.LENGTH_LONG).show();}
            });
        });
    }
    private void openEditor(){
        if(workspace==null||!workspace.isCurrent(this)){finish();return;}
        if(workspace.local&&new LocalTourDraftStore(this).isArchived(workspace.id)){Toast.makeText(this,"Khôi phục chuyến đi trước khi sửa lịch.",Toast.LENGTH_SHORT).show();return;}
        if(!workspace.local&&!NetworkMonitorReceiver.isConnected(this)){
            Toast.makeText(this,"Cần mạng để sửa lịch tài khoản. Bạn vẫn xem và dùng công cụ cá nhân ngoại tuyến.",Toast.LENGTH_LONG).show();return;
        }
        startActivity(new Intent(this,ScheduleEditorActivity.class).putExtra("id",workspace.id).putExtra("title",workspace.title)
            .putExtra("local_draft",workspace.local).putExtra("source_tour_id",workspace.local?new LocalTourDraftStore(this).sourceTourFor(workspace.id):null));
    }
}