package com.greensteps.mobile.ui;

import android.app.Activity;
import android.content.*;
import android.database.Cursor;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.provider.OpenableColumns;
import android.view.*;
import android.widget.*;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.FileProvider;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.greensteps.mobile.R;
import com.greensteps.mobile.data.local.*;
import com.greensteps.mobile.data.model.FullApiModels;
import com.greensteps.mobile.data.network.ApiClient;
import com.greensteps.mobile.domain.TripDocumentRules;
import com.greensteps.mobile.util.InsetsHelper;
import com.greensteps.mobile.util.NetworkMonitorReceiver;
import retrofit2.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.BooleanSupplier;

/** Personal device-only vault; no network requests carry documents or filenames. */
public final class TripDocumentsActivity extends AppCompatActivity {
    private static final ExecutorService IO=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"trip-documents");t.setDaemon(true);return t;});
    private TripWorkspace workspace;
    private TripDocumentStore store;
    private LinearLayout rows;
    private TextView status;
    private MaterialButton add,retry,external;
    private volatile boolean active;
    private volatile int generation;
    private boolean busy, checking;
    private List<TripDocumentStore.Entry> entries=Collections.emptyList();
    private Call<FullApiModels.ItineraryDetailResponse> fetch;
    private Future<?> job;
    private CancellationSignal cancel;
    private File viewerFile;
    private Uri viewerUri;
    private ActivityResultLauncher<Intent> picker,viewer;
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        workspace=TripWorkspace.open(this,getIntent());
        if(workspace==null){finish();return;}
        store=new TripDocumentStore(this,workspace);
        picker=registerForActivityResult(new ActivityResultContracts.StartActivityForResult(),result->{
            if(result.getResultCode()==Activity.RESULT_OK&&result.getData()!=null){
                Uri uri=result.getData().getData();
                if(uri!=null&&ContentResolver.SCHEME_CONTENT.equals(uri.getScheme()))verify(()->importFile(uri));
                else fail("Không đọc được tệp đã chọn.");
            }
        });
        viewer=registerForActivityResult(new ActivityResultContracts.StartActivityForResult(),result->releaseViewer());
        build();
    }
    @Override protected void onStart(){
        active=true;super.onStart();
        if(workspace!=null&&!busy&&!checking){if(!workspace.isCurrent(this)){finish();return;}refresh();}
    }
    @Override protected void onStop(){
        active=false;generation++;busy=false;checking=false;
        if(fetch!=null){fetch.cancel();fetch=null;}
        if(cancel!=null){cancel.cancel();cancel=null;}
        if(job!=null){job.cancel(true);job=null;}
        super.onStop();
    }
    @Override protected void onDestroy(){releaseViewer();super.onDestroy();}
    private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private TextView text(String value,int size,boolean bold){
        TextView v=new TextView(this);v.setText(value);v.setTextSize(size);v.setTextColor(getColor(R.color.gs_text_primary));if(bold)v.setTypeface(v.getTypeface(),Typeface.BOLD);return v;
    }
    private TextView secondary(String value){TextView t=text(value,13,false);t.setTextColor(getColor(R.color.gs_text_secondary));return t;}
    private MaterialButton button(String title,Runnable action,boolean outlined){
        MaterialButton b=outlined?new CinematicButton(this,null,com.google.android.material.R.attr.materialButtonOutlinedStyle):new CinematicButton(this);
        b.setText(title);b.setAllCaps(false);b.setMinimumHeight(dp(48));b.setOnClickListener(v->action.run());return b;
    }
    private LinearLayout column(){LinearLayout v=new LinearLayout(this);v.setOrientation(LinearLayout.VERTICAL);return v;}
    private void attach(LinearLayout parent,View child,int gap){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(gap);parent.addView(child,lp);}
    private void build(){
        LinearLayout root=column();root.setBackgroundColor(getColor(R.color.gs_bg_canvas));
        LinearLayout head=new LinearLayout(this);head.setGravity(Gravity.CENTER_VERTICAL);head.setBackgroundColor(getColor(R.color.gs_bg_primary));head.setPadding(dp(8),0,dp(12),0);
        ImageButton back=new ImageButton(this);back.setImageResource(R.drawable.ic_arrow_back);back.setContentDescription("Quay lại");
        android.util.TypedValue r=new android.util.TypedValue();getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless,r,true);if(r.resourceId!=0)back.setBackgroundResource(r.resourceId);
        back.setOnClickListener(v->finish());head.addView(back,new LinearLayout.LayoutParams(dp(48),dp(52)));
        head.addView(text("Tài liệu chuyến đi",20,true),new LinearLayout.LayoutParams(0,-2,1));root.addView(head);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);LinearLayout content=column();content.setPadding(dp(16),dp(12),dp(16),dp(20));scroll.addView(content);
        attach(content,text(workspace.title,22,true),0);
        attach(content,secondary("Chỉ lưu trên thiết bị này, riêng cho tài khoản và chuyến đi của bạn. Bạn đồng hành không xem được. Không đồng bộ hoặc tự chia sẻ."),8);
        attach(content,secondary("Tự chọn PDF hoặc ảnh JPG, PNG, WebP (tối đa 12 tệp, 10 MB/tệp và 60 MB tổng). Chỉ nhập tài liệu bạn cần; tránh lưu giấy tờ nhạy cảm không cần thiết."),6);
        add=button("Thêm tài liệu",this::pick,false);attach(content,add,12);
        if(workspace.formerGuestAuthorized(this))attach(content,button("Dữ liệu đã lưu khi là khách",()->{
            if(ready()&&workspace.formerGuestAuthorized(this))startActivity(TripWorkspace.intent(this,FormerGuestRecoveryActivity.class,workspace.id,false));
        },true),6);
        external=button("Đặt chỗ bên ngoài",()->{if(ready())verify(()->{
            if(workspace!=null&&workspace.isCurrent(this))startActivity(TripWorkspace.intent(this,TripExternalBookingsActivity.class,workspace.id,workspace.local));
        });},true);attach(content,external,6);

        retry=button("Thử lại",this::refresh,true);attach(content,retry,6);retry.setVisibility(View.GONE);
        status=secondary("");status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);attach(content,status,8);
        rows=column();attach(content,rows,8);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));setContentView(root);InsetsHelper.applyTopAndBottomInsets(root);
    }
    private boolean current(int token){return active&&token==generation&&!isFinishing()&&!isDestroyed()&&workspace!=null&&workspace.isCurrent(this);}
    private boolean ready(){return active&&!busy&&!checking&&workspace!=null&&workspace.isCurrent(this);}
    private void refresh(){if(workspace!=null&&!busy&&!checking)verify(this::load);}
    private void verify(Runnable next){
        if(!active||workspace==null||!workspace.isCurrent(this)){finish();return;}
        if(busy)return;
        if(fetch!=null){fetch.cancel();fetch=null;}
        final int token=++generation;
        if(workspace.local||!NetworkMonitorReceiver.isConnected(this)){checking=false;next.run();return;}
        checking=true;entries=Collections.emptyList();render("Đang xác minh quyền truy cập…",false);
        fetch=ApiClient.get(this).getItineraryDetail(workspace.id);
        fetch.enqueue(new Callback<>(){
            @Override public void onResponse(Call<FullApiModels.ItineraryDetailResponse> c,Response<FullApiModels.ItineraryDetailResponse> response){
                if(!current(token))return;
                fetch=null;checking=false;
                if(response.code()==401||response.code()==403||response.code()==404){
                    new TripHubCache(TripDocumentsActivity.this).invalidateTrip(workspace.scope,workspace.id);finish();return;
                }
                if(!response.isSuccessful()||response.body()==null||!workspace.id.equals(response.body().id)){fail("Không xác minh được quyền chuyến đi. Hãy thử lại.");return;}
                new TripHubCache(TripDocumentsActivity.this).saveDetail(workspace.scope,response.body());
                if(!workspace.isCurrent(TripDocumentsActivity.this)){finish();return;}
                next.run();
            }
            @Override public void onFailure(Call<FullApiModels.ItineraryDetailResponse> c,Throwable e){
                if(!current(token)||c.isCanceled())return;fetch=null;checking=false;fail("Không xác minh được quyền chuyến đi. Hãy thử lại.");
            }
        });
    }
    private void render(String message,boolean error){
        if(rows==null)return;
        status.setText(message);retry.setVisibility(error?View.VISIBLE:View.GONE);
        add.setEnabled(!busy&&!checking&&!error&&entries.size()<TripDocumentRules.MAX_COUNT);
        external.setEnabled(!busy&&!checking);
        rows.removeAllViews();
        if(checking||error)return;
        if(entries.isEmpty()&&!busy){attach(rows,secondary("Chưa có tài liệu. Hãy tự chọn vé, xác nhận đặt chỗ hoặc ảnh thông tin cần dùng."),8);return;}
        for(TripDocumentStore.Entry doc:entries){
            LinearLayout card=column();card.setBackgroundResource(R.drawable.gs_paper);card.setPadding(dp(14),dp(11),dp(14),dp(9));
            boolean pdf=doc.mime.equals("application/pdf");
            LinearLayout info=new LinearLayout(this);info.setGravity(Gravity.CENTER_VERTICAL);
            ImageView icon=new ImageView(this);icon.setImageResource(pdf?R.drawable.ic_trip_document:R.drawable.ic_trip_image);
            icon.setImageTintList(android.content.res.ColorStateList.valueOf(getColor(R.color.gs_primary)));icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            info.addView(icon,new LinearLayout.LayoutParams(dp(30),dp(30)));
            LinearLayout detail=column();LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.leftMargin=dp(12);info.addView(detail,lp);
            TextView name=text(doc.title,16,true);name.setMaxLines(2);name.setEllipsize(android.text.TextUtils.TruncateAt.END);attach(detail,name,0);
            String size=doc.size<1024L*1024?String.format(Locale.getDefault(),"%.0f KB",doc.size/1024.0):String.format(Locale.getDefault(),"%.1f MB",doc.size/(1024.0*1024));
            String added=doc.addedAt>0?new java.text.SimpleDateFormat("dd/MM/yyyy",Locale.getDefault()).format(new Date(doc.addedAt)):"";
            attach(detail,secondary((pdf?"PDF":"Ảnh")+" • "+size+(added.isEmpty()?"":" • "+added)),4);
            attach(card,info,0);
            LinearLayout actions=new LinearLayout(this);actions.setGravity(Gravity.CENTER_VERTICAL);
            MaterialButton open=button("Mở",()->{if(ready())verify(()->openFile(doc));},true);open.setContentDescription("Mở "+doc.title);open.setEnabled(!busy&&!checking);
            MaterialButton remove=button("Xóa",()->confirmDelete(doc),true);remove.setContentDescription("Xóa "+doc.title);remove.setEnabled(!busy&&!checking);
            actions.addView(open,new LinearLayout.LayoutParams(0,-2,1));LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(0,-2,1);rp.leftMargin=dp(8);actions.addView(remove,rp);attach(card,actions,5);attach(rows,card,9);
        }
    }
    private void fail(String msg){busy=false;checking=false;entries=Collections.emptyList();render(msg,true);}
    private void load(){
        int token=++generation;busy=true;render("Đang đọc tài liệu riêng…",false);
        job=IO.submit(()->{
            try{List<TripDocumentStore.Entry> result=store.list(()->current(token));runOnUiThread(()->{
                if(!current(token))return;busy=false;entries=result;long bytes=0;for(var d:result)bytes+=d.size;
                render(result.size()+"/"+TripDocumentRules.MAX_COUNT+" tài liệu • "+String.format(Locale.getDefault(),"%.1f/60 MB",bytes/(1024.0*1024))+" • Lưu trên máy",false);
            });}catch(IOException|RuntimeException e){runOnUiThread(()->{if(current(token))fail("Không đọc được kho tài liệu trên thiết bị. Hãy thử lại.");});}
        });
    }
    private void pick(){
        if(!ready())return;
        Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT);intent.addCategory(Intent.CATEGORY_OPENABLE);intent.setType("*/*");
        intent.putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"application/pdf","image/jpeg","image/png","image/webp"});
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try{picker.launch(intent);}catch(RuntimeException e){Toast.makeText(this,"Thiết bị không có ứng dụng chọn tệp.",Toast.LENGTH_LONG).show();}
    }
    private void importFile(Uri uri){
        int token=++generation;busy=true;render("Đang kiểm tra và sao chép tài liệu…",false);
        final CancellationSignal signal=new CancellationSignal();cancel=signal;
        job=IO.submit(()->{
            boolean success=false;
            try{
                String name=null;long reported=-1;
                try(Cursor cursor=getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE},null,null,null,signal)){
                    if(cursor!=null&&cursor.moveToFirst()){
                        int n=cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME),s=cursor.getColumnIndex(OpenableColumns.SIZE);
                        if(n>=0&&!cursor.isNull(n))name=cursor.getString(n);if(s>=0&&!cursor.isNull(s))reported=cursor.getLong(s);
                    }
                }
                if(reported>TripDocumentRules.MAX_FILE||!current(token))throw new IOException("Invalid size");
                String mime=getContentResolver().getType(uri);
                try(android.content.res.AssetFileDescriptor fd=getContentResolver().openAssetFileDescriptor(uri,"r",signal)){
                    if(fd==null)throw new IOException("Unavailable");
                    try(InputStream in=fd.createInputStream()){store.add(in,name,mime,()->current(token));success=true;}
                }
            }catch(IOException|RuntimeException ignored){}
            boolean ok=success;runOnUiThread(()->{
                if(!current(token))return;cancel=null;busy=false;
                Toast.makeText(this,ok?"Đã lưu bản sao riêng trên máy.":"Không lưu được. Kiểm tra định dạng, kích thước và dung lượng còn lại.",Toast.LENGTH_LONG).show();load();
            });
        });
    }
    private void openFile(TripDocumentStore.Entry doc){
        int token=++generation;busy=true;render("Đang chuẩn bị bản xem chỉ đọc…",false);
        job=IO.submit(()->{
            File file=null;try{file=store.viewerCopy(doc.id,()->current(token));}catch(IOException|RuntimeException ignored){}
            final File result=file;runOnUiThread(()->{
                if(!current(token)){if(result!=null)IO.execute(()->TripDocumentStore.discardViewer(getApplicationContext(),result));return;}
                busy=false;if(result==null){Toast.makeText(this,"Không mở được tài liệu.",Toast.LENGTH_SHORT).show();load();return;}
                viewerFile=result;
                try{
                    viewerUri=FileProvider.getUriForFile(this,getPackageName()+".trip.documents",result);
                    Intent read=new Intent(Intent.ACTION_VIEW);read.setDataAndType(viewerUri,doc.mime);read.setClipData(ClipData.newRawUri("Tài liệu",viewerUri));read.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    Intent chooser=Intent.createChooser(read,"Chọn ứng dụng xem tài liệu");chooser.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);chooser.setClipData(read.getClipData());
                    viewer.launch(chooser);
                }catch(RuntimeException e){releaseViewer();Toast.makeText(this,"Không có ứng dụng xem định dạng này.",Toast.LENGTH_LONG).show();load();}
            });
        });
    }
    private void releaseViewer(){
        final File copy=viewerFile;final Uri uri=viewerUri;viewerFile=null;viewerUri=null;
        if(uri!=null)try{revokeUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(RuntimeException ignored){}
        if(copy!=null){Context app=getApplicationContext();IO.execute(()->TripDocumentStore.discardViewer(app,copy));}
    }
    private void confirmDelete(TripDocumentStore.Entry doc){
        if(!ready())return;
        new MaterialAlertDialogBuilder(this).setTitle("Xóa tài liệu này?")
            .setMessage("Chỉ xóa bản sao riêng “"+doc.title+"” trong chuyến đi trên máy này. Tệp gốc và tài liệu của người khác không bị ảnh hưởng.")
            .setNegativeButton("Giữ lại",null).setPositiveButton("Xóa bản sao",(d,w)->{if(ready())verify(()->removeFile(doc));}).show();
    }
    private void removeFile(TripDocumentStore.Entry doc){
        int token=++generation;busy=true;render("Đang xóa bản sao…",false);
        job=IO.submit(()->{
            boolean success=false;try{store.remove(doc.id,()->current(token));success=true;}catch(IOException|RuntimeException ignored){}
            boolean ok=success;runOnUiThread(()->{if(!current(token))return;busy=false;Toast.makeText(this,ok?"Đã xóa bản sao.":"Không xóa được tệp.",Toast.LENGTH_LONG).show();load();});
        });
    }
}
