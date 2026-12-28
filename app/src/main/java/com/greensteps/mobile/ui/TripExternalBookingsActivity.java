package com.greensteps.mobile.ui;

import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.*;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.os.PersistableBundle;
import android.text.InputFilter;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.greensteps.mobile.R;
import com.greensteps.mobile.data.local.*;
import com.greensteps.mobile.data.model.FullApiModels;
import com.greensteps.mobile.data.network.ApiClient;
import com.greensteps.mobile.domain.TripExternalBooking;
import com.greensteps.mobile.domain.TripExternalBooking.Record;
import com.greensteps.mobile.util.InsetsHelper;
import com.greensteps.mobile.util.NetworkMonitorReceiver;
import retrofit2.*;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.*;

/** Personal notes about external bookings: no booking/payment/refund authority or cloud writes. */
public final class TripExternalBookingsActivity extends AppCompatActivity {
    private static final ExecutorService IO=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"trip-external-bookings");t.setDaemon(true);return t;});
    private static final String[] LABELS={"Máy bay","Tàu hỏa","Xe khách","Lưu trú","Hoạt động","Khác"};
    private TripWorkspace workspace;
    private TripExternalBookingStore store;
    private LinearLayout rows;
    private TextView state;
    private MaterialButton add,retry;
    private List<Record> entries=Collections.emptyList();
    private final Set<String> revealed=new HashSet<>();
    private volatile boolean active;
    private volatile int generation;
    private boolean busy,checking,error;
    private Call<FullApiModels.ItineraryDetailResponse> fetch;
    private Future<?> job;
    private AlertDialog form;
    private EditText referenceField; private CheckBox referenceReveal;
    @Override protected void onCreate(Bundle b){
        super.onCreate(b);workspace=TripWorkspace.open(this,getIntent());
        if(workspace==null){finish();return;}store=new TripExternalBookingStore(this,workspace);build();
    }
    @Override protected void onStart(){active=true;super.onStart();if(workspace!=null)refresh();}
    @Override protected void onPause(){if(referenceReveal!=null)referenceReveal.setChecked(false);revealed.clear();if(rows!=null&&!checking&&!error)render(state.getText().toString(),false);super.onPause();}
    @Override protected void onStop(){
        active=false;generation++;busy=false;checking=false;revealed.clear();
        if(fetch!=null){fetch.cancel();fetch=null;}if(job!=null){job.cancel(true);job=null;}
        if(form!=null){form.dismiss();form=null;}
        super.onStop();
    }
    private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private TextView text(String value,int size,boolean bold){TextView t=new TextView(this);t.setText(value);t.setTextSize(size);t.setTextColor(getColor(R.color.gs_text_primary));if(bold)t.setTypeface(t.getTypeface(),Typeface.BOLD);return t;}
    private TextView secondary(String v){TextView t=text(v,13,false);t.setTextColor(getColor(R.color.gs_text_secondary));return t;}
    private LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private void attach(LinearLayout l,View child,int gap){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(gap);l.addView(child,p);}
    private MaterialButton button(String title,Runnable action,boolean outlined){MaterialButton b=outlined?new MaterialButton(this,null,com.google.android.material.R.attr.materialButtonOutlinedStyle):new MaterialButton(this);b.setAllCaps(false);b.setText(title);b.setMinimumHeight(dp(48));b.setOnClickListener(v->action.run());return b;}
    private void build(){
        LinearLayout root=column();root.setBackgroundColor(getColor(R.color.gs_bg_canvas));
        LinearLayout head=new LinearLayout(this);head.setGravity(Gravity.CENTER_VERTICAL);head.setPadding(dp(8),0,dp(12),0);head.setBackgroundColor(getColor(R.color.gs_bg_primary));
        ImageButton back=new ImageButton(this);back.setImageResource(R.drawable.ic_arrow_back);back.setContentDescription("Quay lại");android.util.TypedValue ripple=new android.util.TypedValue();getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless,ripple,true);if(ripple.resourceId!=0)back.setBackgroundResource(ripple.resourceId);
        back.setOnClickListener(v->finish());head.addView(back,new LinearLayout.LayoutParams(dp(48),dp(52)));head.addView(text("Đặt chỗ bên ngoài",20,true),new LinearLayout.LayoutParams(0,-2,1));root.addView(head);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);LinearLayout content=column();content.setPadding(dp(16),dp(14),dp(16),dp(20));scroll.addView(content);
        attach(content,text(workspace.title,22,true),0);
        attach(content,secondary("Tự nhập đặt chỗ đã thực hiện ở nơi khác. Không phải đơn GreenSteps, không xác nhận còn chỗ, thanh toán hay hoàn tiền."),8);
        attach(content,secondary("Riêng bạn trên thiết bị này, có sẵn ngoại tuyến. Không gửi mã đặt chỗ, ghi chú hoặc chia sẻ với bạn đồng hành."),6);
        add=button("Thêm đặt chỗ",()->openForm(null),false);attach(content,add,12);
        if(workspace.formerGuestAuthorized(this))attach(content,button("Dữ liệu đã lưu khi là khách",()->{
            if(workspace.formerGuestAuthorized(this))startActivity(TripWorkspace.intent(this,FormerGuestRecoveryActivity.class,workspace.id,false));
        },true),6);
        retry=button("Thử lại",this::refresh,true);retry.setVisibility(View.GONE);attach(content,retry,4);
        state=secondary("");state.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);attach(content,state,8);
        rows=column();attach(content,rows,8);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));setContentView(root);InsetsHelper.applyTopAndBottomInsets(root);
    }
    private boolean current(int token){return active&&generation==token&&!isDestroyed()&&!isFinishing()&&workspace!=null&&workspace.isCurrent(this);}
    private boolean ready(){return active&&!busy&&!checking&&!error&&workspace!=null&&workspace.isCurrent(this);}
    private void refresh(){
        if(!active||workspace==null||!workspace.isCurrent(this)){finish();return;}
        if(busy||checking)return;
        revealed.clear();
        if(workspace.local||!NetworkMonitorReceiver.isConnected(this)){load();return;}
        int token=++generation;checking=true;entries=Collections.emptyList();render("Đang xác minh quyền chuyến đi…",false);
        fetch=ApiClient.get(this).getItineraryDetail(workspace.id);
        fetch.enqueue(new Callback<>(){
            @Override public void onResponse(Call<FullApiModels.ItineraryDetailResponse> call,Response<FullApiModels.ItineraryDetailResponse> r){
                if(!current(token))return;fetch=null;checking=false;
                if(r.code()==401||r.code()==403||r.code()==404){new TripHubCache(TripExternalBookingsActivity.this).invalidateTrip(workspace.scope,workspace.id);finish();return;}
                if(!r.isSuccessful()||r.body()==null||!workspace.id.equals(r.body().id)){fail("Không xác minh được quyền chuyến đi. Hãy thử lại.");return;}
                new TripHubCache(TripExternalBookingsActivity.this).saveDetail(workspace.scope,r.body());if(!workspace.isCurrent(TripExternalBookingsActivity.this)){finish();return;}load();
            }
            @Override public void onFailure(Call<FullApiModels.ItineraryDetailResponse> call,Throwable t){if(current(token)&&!call.isCanceled()){fetch=null;checking=false;fail("Không xác minh được quyền chuyến đi. Hãy thử lại.");}}
        });
    }
    private void fail(String message){busy=false;checking=false;entries=Collections.emptyList();revealed.clear();render(message,true);}
    private void load(){
        int token=++generation;busy=true;render("Đang đọc đặt chỗ trên máy…",false);
        job=IO.submit(()->{
            try{List<Record> result=store.list(()->current(token));runOnUiThread(()->{
                if(!current(token))return;busy=false;entries=result;revealed.clear();render(result.size()+"/"+TripExternalBooking.MAX_RECORDS+" mục • Riêng tư trên máy",false);
            });}catch(IOException|RuntimeException e){runOnUiThread(()->{if(current(token))fail("Không đọc được dữ liệu. Hãy thử lại; các bản lưu cũ không bị ghi đè.");});}
        });
    }
    private static String category(String key){for(int i=0;i<TripExternalBooking.CATEGORIES.length;i++)if(TripExternalBooking.CATEGORIES[i].equals(key))return LABELS[i];return LABELS[5];}
    private static String displayDate(String date){return date==null||date.isEmpty()?"Ngày chưa xác định":date.substring(8,10)+"/"+date.substring(5,7)+"/"+date.substring(0,4);}
    private void render(String message,boolean failed){
        if(rows==null)return;
        error=failed;state.setText(message);retry.setVisibility(failed?View.VISIBLE:View.GONE);
        add.setEnabled(!busy&&!checking&&!error&&entries.size()<TripExternalBooking.MAX_RECORDS);
        rows.removeAllViews();if(checking||failed)return;
        if(entries.isEmpty()&&!busy){attach(rows,text("Chưa có đặt chỗ bên ngoài",17,true),10);attach(rows,secondary("Ví dụ: vé máy bay, khách sạn bạn đặt ở nơi khác hoặc một hoạt động đã hẹn. Tự nhập để dễ tìm lại khi đi du lịch."),6);return;}
        for(Record item:entries){
            LinearLayout card=column();card.setBackgroundResource(R.drawable.gs_paper);card.setPadding(dp(14),dp(12),dp(14),dp(10));
            attach(card,secondary(category(item.category)+" • Tự nhập"),0);
            TextView title=text(item.title,17,true);title.setMaxLines(2);title.setEllipsize(android.text.TextUtils.TruncateAt.END);attach(card,title,3);
            attach(card,secondary(item.provider.isEmpty()?"Nhà cung cấp chưa nhập":item.provider),4);
            attach(card,text(displayDate(item.date)+" • "+(item.time.isEmpty()?"Giờ chưa xác định":item.time),14,true),6);
            if(!item.address.isEmpty())attach(card,secondary(item.address),4);
            if(!item.notes.isEmpty())attach(card,secondary(item.notes),4);
            boolean show=revealed.contains(item.id);
            TextView code=text("Mã đặt chỗ: "+(show?item.reference:TripExternalBooking.maskedReference(item)),14,false);attach(card,code,7);
            if(!item.reference.isEmpty()){
                LinearLayout row=new LinearLayout(this);MaterialButton toggle=button(show?"Ẩn mã":"Hiện mã",()->{
                    if(!ready())return;if(!revealed.add(item.id))revealed.remove(item.id);render(state.getText().toString(),false);
                },true);
                toggle.setContentDescription((show?"Ẩn mã ":"Hiện mã ")+item.title);
                MaterialButton copy=button("Sao chép mã",()->copyCode(item),true);copy.setContentDescription("Sao chép mã "+item.title);
                toggle.setEnabled(!busy);copy.setEnabled(!busy);row.addView(toggle,new LinearLayout.LayoutParams(0,-2,1));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.leftMargin=dp(8);row.addView(copy,lp);attach(card,row,4);
            }
            LinearLayout actions=new LinearLayout(this);MaterialButton edit=button("Sửa",()->openForm(item),true),remove=button("Xóa",()->askDelete(item),true);
            edit.setContentDescription("Sửa "+item.title);remove.setContentDescription("Xóa "+item.title);edit.setEnabled(!busy);remove.setEnabled(!busy);
            actions.addView(edit,new LinearLayout.LayoutParams(0,-2,1));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.leftMargin=dp(8);actions.addView(remove,lp);attach(card,actions,4);attach(rows,card,10);
        }
    }
    private void copyCode(Record item){
        if(!ready()||item.reference.isEmpty())return;
        ClipboardManager clip=(ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
        if(clip==null)return;
        ClipData data=ClipData.newPlainText("Mã đặt chỗ",item.reference);
        if(Build.VERSION.SDK_INT>=33){PersistableBundle extras=new PersistableBundle();extras.putBoolean(ClipDescription.EXTRA_IS_SENSITIVE,true);data.getDescription().setExtras(extras);}
        clip.setPrimaryClip(data);Toast.makeText(this,"Đã sao chép mã. Chỉ dán vào nơi bạn tin cậy.",Toast.LENGTH_SHORT).show();
    }
    private EditText field(LinearLayout form,String hint,String value,int limit,boolean multiline,boolean sensitive){
        attach(form,secondary(hint),8);EditText input=new EditText(this);input.setHint(hint);input.setText(value);input.setTextSize(15);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(limit)});
        if(sensitive)input.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        else input.setInputType(InputType.TYPE_CLASS_TEXT|(multiline?InputType.TYPE_TEXT_FLAG_MULTI_LINE:InputType.TYPE_TEXT_FLAG_CAP_SENTENCES));
        input.setSingleLine(!multiline);if(sensitive){input.setTransformationMethod(android.text.method.PasswordTransformationMethod.getInstance());input.setSaveEnabled(false);if(Build.VERSION.SDK_INT>=26)input.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);}if(multiline){input.setMinLines(2);input.setMaxLines(4);}attach(form,input,2);return input;
    }
    private void openForm(Record old){
        if(!ready())return;
        revealed.clear();render(state.getText().toString(),false);
        LinearLayout body=column();body.setPadding(dp(20),dp(8),dp(20),dp(8));
        attach(body,secondary("Loại đặt chỗ"),0);
        Spinner category=new Spinner(this);ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,LABELS);adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);category.setAdapter(adapter);
        int initial=5;if(old!=null)for(int i=0;i<TripExternalBooking.CATEGORIES.length;i++)if(TripExternalBooking.CATEGORIES[i].equals(old.category))initial=i;
        category.setSelection(initial);attach(body,category,2);
        EditText title=field(body,"Tên đặt chỗ (bắt buộc)",old==null?"":old.title,120,false,false);
        EditText provider=field(body,"Nhà cung cấp (nếu biết)",old==null?"":old.provider,120,false,false);
        final String[] date={old==null?"":old.date},time={old==null?"":old.time};
        final MaterialButton[] dateButton={null},timeButton={null};
        dateButton[0]=button(displayDate(date[0]),()->{
            Calendar now=Calendar.getInstance();int y=date[0].isEmpty()?now.get(Calendar.YEAR):Integer.parseInt(date[0].substring(0,4)),m=date[0].isEmpty()?now.get(Calendar.MONTH):Integer.parseInt(date[0].substring(5,7))-1,d=date[0].isEmpty()?now.get(Calendar.DAY_OF_MONTH):Integer.parseInt(date[0].substring(8,10));
            new DatePickerDialog(this,(picker,year,month,day)->{date[0]=String.format(Locale.ROOT,"%04d-%02d-%02d",year,month+1,day);dateButton[0].setText(displayDate(date[0]));},y,m,d).show();
        },true);
        timeButton[0]=button(time[0].isEmpty()?"Giờ chưa xác định":time[0],()->{
            int h=time[0].isEmpty()?8:Integer.parseInt(time[0].substring(0,2)),m=time[0].isEmpty()?0:Integer.parseInt(time[0].substring(3,5));
            new TimePickerDialog(this,(picker,hour,minute)->{time[0]=String.format(Locale.ROOT,"%02d:%02d",hour,minute);timeButton[0].setText(time[0]);},h,m,true).show();
        },true);
        LinearLayout dates=new LinearLayout(this);dates.setGravity(Gravity.CENTER_VERTICAL);dates.addView(dateButton[0],new LinearLayout.LayoutParams(0,-2,1));dates.addView(button("Bỏ ngày",()->{date[0]="";dateButton[0].setText(displayDate(""));},true));attach(body,dates,8);
        LinearLayout times=new LinearLayout(this);times.setGravity(Gravity.CENTER_VERTICAL);times.addView(timeButton[0],new LinearLayout.LayoutParams(0,-2,1));times.addView(button("Bỏ giờ",()->{time[0]="";timeButton[0].setText("Giờ chưa xác định");},true));attach(body,times,4);
        EditText address=field(body,"Địa chỉ / nơi gặp (nếu có)",old==null?"":old.address,240,false,false);
        EditText ref=field(body,"Mã đặt chỗ (không bắt buộc)",old==null?"":old.reference,80,false,true);
        CheckBox view=new CheckBox(this);referenceField=ref;referenceReveal=view;view.setText("Hiện mã khi nhập");view.setOnCheckedChangeListener((v,checked)->{ref.setTransformationMethod(checked?null:android.text.method.PasswordTransformationMethod.getInstance());ref.setSelection(ref.length());});attach(body,view,2);
        EditText notes=field(body,"Ghi chú cá nhân",old==null?"":old.notes,500,true,false);
        attach(body,secondary("Không nhập mật khẩu, số hộ chiếu, dữ liệu thẻ hoặc mã đăng nhập. Đây chỉ là ghi chép riêng."),6);
        TextView err=secondary("");err.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);attach(body,err,6);
        ScrollView scroll=new ScrollView(this);scroll.addView(body);
        AlertDialog dialog=new MaterialAlertDialogBuilder(this).setTitle(old==null?"Thêm đặt chỗ bên ngoài":"Sửa đặt chỗ bên ngoài").setView(scroll).setNegativeButton("Hủy",null).setPositiveButton("Lưu",null).create();
        form=dialog;dialog.setOnDismissListener(v->{if(form==dialog){form=null;referenceField=null;referenceReveal=null;}});dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            if(!ready())return;
            Record r=new Record();r.category=TripExternalBooking.CATEGORIES[category.getSelectedItemPosition()];r.title=title.getText().toString();r.provider=provider.getText().toString();r.date=date[0];r.time=time[0];r.address=address.getText().toString();r.reference=ref.getText().toString();r.notes=notes.getText().toString();
            try{TripExternalBooking.validate(r);}catch(IllegalArgumentException e){err.setText("Kiểm tra tên, ngày, giờ và trường nhập. Tên đặt chỗ là bắt buộc.");return;}
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);save(old,r,dialog,err);
        });
    }
    private void save(Record old,Record input,AlertDialog dialog,TextView err){
        int token=++generation;busy=true;render("Đang lưu trên thiết bị…",false);
        job=IO.submit(()->{
            boolean ok=false;try{if(old==null)store.add(input,()->current(token));else store.edit(old.id,old.updatedAt,input,()->current(token));ok=true;}catch(IOException|RuntimeException ignored){}
            boolean success=ok;runOnUiThread(()->{
                if(!current(token))return;busy=false;
                if(success){dialog.dismiss();load();}
                else {err.setText("Chưa lưu được. Dữ liệu có thể đã thay đổi hoặc không còn chỗ. Hãy đóng và thử lại.");dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);render(entries.size()+"/"+TripExternalBooking.MAX_RECORDS+" mục • Riêng tư trên máy",false);}
            });
        });
    }
    private void askDelete(Record item){
        if(!ready())return;new MaterialAlertDialogBuilder(this).setTitle("Xóa đặt chỗ tự nhập?")
            .setMessage("Chỉ xóa ghi chép “"+item.title+"” trên máy. Không hủy đặt chỗ, không hoàn tiền và không ảnh hưởng nhà cung cấp.")
            .setNegativeButton("Giữ lại",null).setPositiveButton("Xóa ghi chép",(d,w)->{if(ready())remove(item);}).show();
    }
    private void remove(Record item){
        int token=++generation;busy=true;revealed.clear();render("Đang xóa ghi chép…",false);
        job=IO.submit(()->{
            boolean ok=false;try{store.remove(item.id,item.updatedAt,()->current(token));ok=true;}catch(IOException|RuntimeException ignored){}
            boolean success=ok;runOnUiThread(()->{if(!current(token))return;busy=false;Toast.makeText(this,success?"Đã xóa ghi chép riêng.":"Chưa xóa được; hãy kiểm tra lại.",Toast.LENGTH_SHORT).show();load();});
        });
    }
}
