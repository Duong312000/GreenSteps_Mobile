package com.greensteps.mobile.ui;

import android.app.DatePickerDialog;
import android.content.Intent;
import android.os.Bundle;
import android.graphics.Typeface;
import android.text.InputType;
import android.view.View;
import android.view.Gravity;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AlertDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.greensteps.mobile.R;
import com.greensteps.mobile.data.local.TripWorkspace;
import com.greensteps.mobile.data.local.TripExpenseSqlite;
import com.greensteps.mobile.data.local.TripBudgetAlerts;
import com.greensteps.mobile.data.local.SessionManager;
import com.greensteps.mobile.domain.TripExpenseLedger;
import com.greensteps.mobile.domain.TripAnalytics;
import com.greensteps.mobile.domain.TripExpenseLedger.*;
import static com.greensteps.mobile.domain.TripExpenseLedger.SELF;
import com.greensteps.mobile.util.InsetsHelper;
import java.text.NumberFormat;
import java.util.*;

/** Private, device-local trip accounting. Never performs payments or booking operations. */
public final class TripExpensesActivity extends AppCompatActivity {
    private static final String MEDIA_KIND="expense-media-v1";
    private static final Object LEDGER_LOCK=new Object();
    private static final java.util.concurrent.ExecutorService MEDIA=java.util.concurrent.Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"expense-receipt");t.setDaemon(true);return t;});
    private static java.lang.ref.WeakReference<TripExpensesActivity> active=new java.lang.ref.WeakReference<>(null);
    private androidx.activity.result.ActivityResultLauncher<String> photoPicker;
    private androidx.activity.result.ActivityResultLauncher<String> budgetPermission;
    private String pendingBudgetEpoch;
    private String receiptExpense;
    private int receiptVersion;
    private TripWorkspace trip;
    private TripGroupExpensesPanel sharedPanel;
    private TripExpenseCsvExport csvExport;
    private Book book;
    private LinearLayout body,tabs;
    private ScrollView scroll;
    private int tab,page;
    private boolean busy,badBook,compareCarbon;
    private String category="",payerFilter="",dateFilter="";
    private ExpenseForm form;
    private boolean initialHandled;

    @Override protected void onCreate(Bundle state){
        super.onCreate(state);trip=TripWorkspace.open(this,getIntent());
        if(trip==null){toast("Không thể mở chuyến đi.");finish();return;}
        if(state!=null){receiptExpense=state.getString("receiptExpense");receiptVersion=state.getInt("receiptVersion");}
        photoPicker=registerForActivityResult(new androidx.activity.result.contract.ActivityResultContracts.GetContent(),this::onReceiptPicked);
        budgetPermission=registerForActivityResult(new androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),granted->{
            String epoch=pendingBudgetEpoch;pendingBudgetEpoch=null;
            if(epoch==null||isFinishing()||isDestroyed())return;
            if(granted&&TripBudgetAlerts.enable(this,trip,epoch))render();
            else {toast("Ch\u01b0a b\u1eadt nh\u1eafc m\u1ed1c d\u1ef1 to\u00e1n.");render();}
        });
        csvExport=new TripExpenseCsvExport(this,trip,state);
        if(state!=null){tab=state.getInt("tab");page=state.getInt("page");category=empty(state.getString("category"));payerFilter=empty(state.getString("payer"));dateFilter=empty(state.getString("date"));initialHandled=state.getBoolean("initialHandled");}
        LinearLayout root=col();root.setBackgroundColor(getColor(R.color.gs_bg_canvas));setContentView(root);InsetsHelper.applyTopAndBottomInsets(root);
        LinearLayout chrome=col();chrome.setId(R.id.tripExpensesChrome);chrome.setBackgroundColor(getColor(R.color.gs_bg_primary));root.addView(chrome,new LinearLayout.LayoutParams(-1,-2));
        LinearLayout bar=row();bar.setPadding(dp(8),dp(3),dp(14),dp(3));
        MaterialButton back=btn("‹ Quay lại",false);back.setOnClickListener(v->finish());bar.addView(back);
        TextView h=text("Chi tiêu chuyến đi",20,true,R.color.gs_text_primary);h.setPadding(dp(12),0,0,0);bar.addView(h,new LinearLayout.LayoutParams(0,-2,1));chrome.addView(bar,new LinearLayout.LayoutParams(-1,-2));
        if(!trip.local){MaterialButton shared=btn("Sổ chi chung trực tuyến",false);shared.setOnClickListener(v->{if(sharedPanel==null)sharedPanel=new TripGroupExpensesPanel(this,trip);sharedPanel.show();});chrome.addView(shared,new LinearLayout.LayoutParams(-1,-2));}
        tabs=row();tabs.setPadding(dp(12),0,dp(12),0);chrome.addView(tabs,new LinearLayout.LayoutParams(-1,-2));
        scroll=new ScrollView(this);body=col();body.setPadding(dp(14),dp(8),dp(14),dp(22));scroll.addView(body);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        reload();if(state!=null&&state.getBundle("form")!=null&&!badBook){Bundle b=state.getBundle("form");String id=b.getString("editing");Expense e=id==null?null:book.findExpense(id);if(id==null||e!=null&&!e.deleted&&e.version==b.getInt("version"))openForm(e,b);else toast("Khoản chi đã thay đổi; mở lại để sửa.");}
        else if(!initialHandled&&getIntent().getBooleanExtra("quick_add",false)&&!badBook){initialHandled=true;openForm(null,null);}
    }
    @Override protected void onResume(){super.onResume();if(trip!=null&&!trip.isCurrent(this)){toast("Phiên chuyến đi đã thay đổi.");finish();}else if(body!=null){active=new java.lang.ref.WeakReference<>(this);if(form==null)reload();}}
    @Override protected void onSaveInstanceState(Bundle b){super.onSaveInstanceState(b);b.putString("receiptExpense",receiptExpense);b.putInt("receiptVersion",receiptVersion);b.putInt("tab",tab);b.putInt("page",page);b.putString("category",category);b.putString("payer",payerFilter);b.putString("date",dateFilter);b.putBoolean("initialHandled",initialHandled);if(form!=null)b.putBundle("form",form.snapshot());if(csvExport!=null)csvExport.saveState(b);}
    private static String empty(String s){return s==null?"":s;}
    private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private String money(long n){return NumberFormat.getIntegerInstance(new Locale("vi","VN")).format(n)+" đ";}
    private LinearLayout col(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    private TextView text(String s,int size,boolean bold,int color){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(getColor(color));if(bold)t.setTypeface(t.getTypeface(),Typeface.BOLD);return t;}
    private MaterialButton btn(String s,boolean primary){MaterialButton b=primary?new CinematicButton(this):new CinematicButton(this,null,com.google.android.material.R.attr.materialButtonOutlinedStyle);b.setText(s);b.setAllCaps(false);b.setMinHeight(dp(48));return b;}
    private void action(LinearLayout l,String label,boolean primary,Runnable run){MaterialButton b=btn(label,primary);b.setOnClickListener(v->run.run());l.addView(b,new LinearLayout.LayoutParams(-1,-2));}
    private void hint(LinearLayout l,String s){TextView t=text(s,13,false,R.color.gs_text_muted);t.setPadding(0,dp(4),0,dp(4));l.addView(t);}
    private void heading(LinearLayout l,String s){TextView t=text(s,17,true,R.color.gs_text_primary);t.setPadding(0,dp(10),0,dp(6));l.addView(t);}
    private void line(LinearLayout l,String label,String value,boolean strong){LinearLayout r=row();r.setPadding(0,dp(5),0,dp(5));r.addView(text(label,14,strong,R.color.gs_text_secondary),new LinearLayout.LayoutParams(0,-2,1));TextView t=text(value,strong?16:14,strong,strong?R.color.gs_primary:R.color.gs_text_primary);t.setGravity(Gravity.END);t.setPadding(dp(8),0,0,0);r.addView(t);l.addView(r);}
    private LinearLayout card(){LinearLayout c=col();c.setBackgroundResource(R.drawable.gs_paper);c.setPadding(dp(14),dp(12),dp(14),dp(12));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.bottomMargin=dp(10);body.addView(c,p);return c;}
    private LinearLayout formBody(){LinearLayout p=col();p.setPadding(dp(20),dp(8),dp(20),dp(12));return p;}
    private ScrollView wrap(LinearLayout l){ScrollView s=new ScrollView(this);s.addView(l);return s;}
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    private EditText field(String hint,String value,int type,int max){EditText e=new EditText(this);e.setHint(hint);e.setInputType(type);e.setText(empty(value));e.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(max)});e.setMinHeight(dp(48));return e;}
    private String read(EditText e){return e.getText().toString().trim();}
    private void label(LinearLayout l,String s){TextView t=text(s,13,true,R.color.gs_text_secondary);t.setPadding(0,dp(8),0,0);l.addView(t);}
    private Spinner spinner(List<String> labels,int pos){Spinner s=new Spinner(this);ArrayAdapter<String> a=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,labels);a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);s.setAdapter(a);s.setSelection(Math.max(0,pos));s.setMinimumHeight(dp(48));return s;}
    private void dateField(LinearLayout p,EditText e){p.addView(e);action(p,"Chọn ngày",false,()->{Calendar c=Calendar.getInstance();String s=read(e);if(TripExpenseLedger.validDate(s)){String[] v=s.split("-");c.set(Integer.parseInt(v[0]),Integer.parseInt(v[1])-1,Integer.parseInt(v[2]));}new DatePickerDialog(this,(view,y,m,d)->e.setText(String.format(Locale.ROOT,"%04d-%02d-%02d",y,m+1,d)),c.get(Calendar.YEAR),c.get(Calendar.MONTH),c.get(Calendar.DAY_OF_MONTH)).show();});}
    private void confirm(String title,String message,Runnable run){new MaterialAlertDialogBuilder(this).setTitle(title).setMessage(message).setNegativeButton("Quay lại",null).setPositiveButton("Xác nhận",(d,w)->run.run()).show();}
    private static Book loadBook(android.content.Context context,TripWorkspace workspace){return TripExpenseSqlite.load(context,workspace).book;}
    private Book load(){synchronized(LEDGER_LOCK){return loadBook(this,trip);}}
    private void reload(){if(!trip.isCurrent(this)){finish();return;}try{book=load();badBook=false;}catch(RuntimeException e){book=null;badBook=true;}render();}
    private interface Change{void run(Book b);}
    private boolean change(Change op){if(busy||badBook||!trip.isCurrent(this))return false;busy=true;try{synchronized(LEDGER_LOCK){TripExpenseSqlite.Snapshot snapshot=TripExpenseSqlite.load(this,trip);Book current=snapshot.book;long before=current.actual();String epoch=new SessionManager(this).widgetGuestEpoch();op.run(current);current.validate();if(!TripExpenseSqlite.save(this,trip,snapshot.revision,current)){toast("Chưa lưu. Kiểm tra bộ nhớ rồi thử lại.");return false;}book=current;TripBudgetAlerts.committed(this,trip,epoch,snapshot.revision+1,before,current.actual());}render();return true;}catch(RuntimeException e){toast(e.getMessage()==null?"Không thể lưu. Dữ liệu cũ được giữ lại.":e.getMessage());return false;}finally{busy=false;}}
    private void render(){
        if(isFinishing())return;
        tabs.removeAllViews();String[] names={"Khoản chi","Chia tiền","Lịch sử","Phân tích"};for(int i=0;i<names.length;i++){int n=i;MaterialButton b=btn(names[i],tab==i);b.setTextSize(12);b.setMinWidth(0);b.setMinimumWidth(0);b.setSingleLine(false);b.setMaxLines(2);b.setPadding(dp(3),0,dp(3),0);b.setOnClickListener(v->{tab=n;page=0;render();scroll.scrollTo(0,0);});tabs.addView(b,new LinearLayout.LayoutParams(0,-2,1));}
        body.removeAllViews();if(badBook){heading(body,"Chưa đọc được sổ");hint(body,"Không đặt lại dữ liệu để tránh mất thông tin.");action(body,"Thử lại",false,this::reload);return;}if(book==null)return;
        LinearLayout summary=card();summary.addView(text(trip.title,18,true,R.color.gs_text_primary));hint(summary,trip.destination+" • Sổ trên thiết bị này, không đồng bộ");
        line(summary,"Dự toán lịch",trip.plannedCost>=0?money(trip.plannedCost):"Chưa có dự toán",false);line(summary,"Thực chi đã ghi nhận",money(book.actual()),true);line(summary,"Trong đó khoản riêng",money(book.personalActual()),false);
        if(trip.plannedCost>=0){long diff=trip.plannedCost-book.actual();line(summary,diff>=0?"Dự toán còn lại":"Vượt dự toán",money(Math.abs(diff)),false);}
        hint(summary,"Không phải ví hoặc xác nhận thanh toán. Xem cọc, nghĩa vụ và tình trạng đơn chính thức ở màn đặt dịch vụ. Chỉ ghi tiền thực sự đã chi, không nhập trùng cọc và toàn bộ giá đơn.");
        if(tab==0)expenses();else if(tab==1)group();else if(tab==2)history();else analytics();
    }
    private static final String SCENARIO_KIND="trip-carbon-scenario-v1";
    private void bar(LinearLayout l,String label,String value,long amount,long maximum){
        line(l,label,value,false);
        ProgressBar progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100);progress.setProgress(TripAnalytics.bar(amount,maximum));
        progress.setProgressTintList(android.content.res.ColorStateList.valueOf(getColor(R.color.gs_primary)));
        progress.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        l.addView(progress,new LinearLayout.LayoutParams(-1,dp(8)));
    }
    private void analytics(){
        TripAnalytics.Spending a=TripAnalytics.spending(book,trip.plannedCost);
        LinearLayout summary=card();heading(summary,"Chi tiêu và ngân sách");hint(summary,"Dữ liệu sổ cá nhân đã lưu trên thiết bị, không lấy từ ví hay thanh toán. Sổ chung trực tuyến không được gộp.");
        line(summary,"Tổng chi trước hoàn",money(a.gross),false);line(summary,"Đã ghi hoàn",money(a.refunds),false);line(summary,"Thực chi ròng",money(a.net),true);
        line(summary,"Khoản cá nhân",money(a.personal),false);line(summary,"Khoản nhóm cục bộ",money(a.group),false);
        if(a.budgetKnown()){
            line(summary,"Ngân sách dự kiến",money(a.planned),false);
            line(summary,a.remaining()>=0?"Còn theo dự toán":"Vượt dự toán",money(Math.abs(a.remaining())),true);
            if(a.planned>0)bar(summary,"Đã dùng",String.format(Locale.getDefault(),"%.1f%%",100.0*a.net/a.planned),a.net,a.planned);
            else hint(summary,"Dự toán bằng 0, không tính phần trăm.");
        }else hint(summary,"Chưa có dự toán; không thể kết luận còn hay vượt ngân sách.");
        if(a.entries==0)hint(summary,"Chưa có khoản chi đã ghi nhận. Không có dữ liệu không đồng nghĩa chuyến đi miễn phí.");
        budgetAlert(summary);
        LinearLayout cats=card();heading(cats,"Cơ cấu thực chi");if(a.net==0)hint(cats,"Chưa có chi phí ròng.");
        else for(Map.Entry<String,Long> e:a.categories.entrySet())if(e.getValue()>0)bar(cats,e.getKey(),money(e.getValue()),e.getValue(),a.net);
        LinearLayout daily=card();heading(daily,"Chi theo ngày ghi trên khoản");hint(daily,"Hoàn tiền giảm chi phí của ngày khoản gốc, không phải ngày nhận hoàn. Không phải dòng tiền ngân hàng.");
        long largest=0;for(long n:a.days.values())largest=Math.max(largest,n);if(a.days.isEmpty())hint(daily,"Chưa có ngày ghi chi tiêu.");
        int count=0;for(Map.Entry<String,Long> e:a.days.entrySet()){if(count++>=30*(page+1)){action(daily,"Xem thêm ngày",false,()->{page++;render();});break;}bar(daily,e.getKey(),money(e.getValue()),e.getValue(),largest);}
        if(csvExport!=null)action(body,"Xuất CSV",false,csvExport::preview);
        carbon();
    }
    private void budgetAlert(LinearLayout summary){
        TripBudgetAlerts.Status status=TripBudgetAlerts.status(this,trip);
        if(status==TripBudgetAlerts.Status.UNREADABLE){hint(summary,"Kh\u00f4ng \u0111\u1ecdc \u0111\u01b0\u1ee3c c\u00e0i \u0111\u1eb7t nh\u1eafc m\u1ed1c. Kh\u00f4ng g\u1eedi th\u00f4ng b\u00e1o.");return;}
        if(status==TripBudgetAlerts.Status.ON||status==TripBudgetAlerts.Status.BLOCKED){
            hint(summary,status==TripBudgetAlerts.Status.ON?"\u0110ang nh\u1eafc khi chi r\u00f2ng l\u1ea7n l\u01b0\u1ee3t ch\u1ea1m 80% ho\u1eb7c 100% d\u1ef1 to\u00e1n l\u1ecbch.":"Nh\u1eafc m\u1ed1c t\u1ea1m d\u1eebng: thi\u1ebfu d\u1ef1 to\u00e1n ho\u1eb7c quy\u1ec1n th\u00f4ng b\u00e1o.");
            action(summary,"T\u1eaft nh\u1eafc m\u1ed1c d\u1ef1 to\u00e1n",false,()->{if(!TripBudgetAlerts.disable(this,trip))toast("Ch\u01b0a l\u01b0u \u0111\u01b0\u1ee3c.");render();});
        }else if(trip.plannedCost>0){
            hint(summary,"T\u00f9y ch\u1ecdn nh\u1eafc khi ch\u1ea1m 80% v\u00e0 100% d\u1ef1 to\u00e1n l\u1ecbch; kh\u00f4ng ph\u1ea3i h\u1ea1n m\u1ee9c thanh to\u00e1n.");
            action(summary,"B\u1eadt nh\u1eafc m\u1ed1c d\u1ef1 to\u00e1n",false,()->confirm("B\u1eadt nh\u1eafc m\u1ed1c d\u1ef1 to\u00e1n?","Ch\u1ec9 d\u00f9ng chi r\u00f2ng trong s\u1ed5 c\u1ee5c b\u1ed9. Kh\u00f4ng nh\u1eafc l\u1ea1i m\u1ed1c c\u0169; gi\u1ea3m chi qua m\u1ed1c s\u1ebd cho ph\u00e9p nh\u1eafc l\u1ea1i khi t\u0103ng. Th\u00f4ng b\u00e1o kh\u00f4ng hi\u1ec7n t\u00ean chuy\u1ebfn hay s\u1ed1 ti\u1ec1n.",this::enableBudgetAlert));
        }
    }
    private void enableBudgetAlert(){
        if(isFinishing()||pendingBudgetEpoch!=null||!trip.isCurrent(this))return;
        String epoch=new SessionManager(this).widgetGuestEpoch();
        if(android.os.Build.VERSION.SDK_INT>=33&&androidx.core.content.ContextCompat.checkSelfPermission(this,android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED){
            pendingBudgetEpoch=epoch;budgetPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS);return;
        }
        if(!TripBudgetAlerts.enable(this,trip,epoch))toast("Ch\u01b0a b\u1eadt nh\u1eafc m\u1ed1c; ki\u1ec3m tra d\u1ef1 to\u00e1n v\u00e0 quy\u1ec1n th\u00f4ng b\u00e1o.");
        render();
    }
    private TripAnalytics.Scenario readScenario(){
        TripAnalytics.Scenario s=trip.read(SCENARIO_KIND,TripAnalytics.Scenario.class);
        if(s==null){if(trip.exists(SCENARIO_KIND))throw new IllegalStateException("Không đọc được kịch bản đã lưu.");s=new TripAnalytics.Scenario();}
        s.validate();return s;
    }
    private void carbon(){
        LinearLayout c=card();heading(c,"Ước tính CO₂e vận chuyển");hint(c,"Kịch bản riêng trên thiết bị. Đây không phải báo cáo phát thải thực tế của chuyến đi. Không lấy số carbon của sản phẩm/lịch trình vì có thể khác ý nghĩa.");
        TripAnalytics.Scenario s;try{s=readScenario();}catch(RuntimeException ex){hint(c,"Không đọc được kịch bản. Dữ liệu cũ được giữ lại.");action(c,"Thử lại",false,this::render);return;}
        hint(c,TripAnalytics.SCOPE);hint(c,TripAnalytics.SOURCE);hint(c,"Hệ số theo một phương tiện/chặng, không tự chia theo hành khách; đi bộ/xe đạp dùng hệ số mô phỏng 0,008 kg/km.");
        if(s.legs.isEmpty())hint(c,"Chưa có chặng để ước tính. Nhập phương tiện và khoảng cách dự kiến theo kế hoạch của bạn.");
        else{
            line(c,"Tổng khoảng cách nhập",TripAnalytics.km(s.metres())+" km",false);line(c,"Tổng CO₂e ước tính",TripAnalytics.kg(s.grams())+" kg",true);
            for(Map.Entry<TripAnalytics.Fuel,Long> e:s.gramsByFuel().entrySet())bar(c,e.getKey().label,TripAnalytics.kg(e.getValue())+" kg",e.getValue(),s.grams());
            CheckBox compare=new CheckBox(this);compare.setText("So sánh giả định cùng quãng đường dùng xăng");compare.setChecked(compareCarbon);c.addView(compare);compare.setOnCheckedChangeListener((b,v)->{compareCarbon=v;render();});
            if(compareCarbon){long baseline=0;for(TripAnalytics.Leg leg:s.legs)baseline+=TripAnalytics.grams(new TripAnalytics.Leg(leg.id,leg.title,TripAnalytics.Fuel.PETROL,leg.metres));
                line(c,"Giả định toàn bộ dùng xăng",TripAnalytics.kg(baseline)+" kg",false);long diff=s.grams()-baseline;line(c,diff>0?"Kịch bản cao hơn":diff<0?"Kịch bản thấp hơn":"Chênh lệch giả định",TripAnalytics.kg(Math.abs(diff))+" kg",true);hint(c,"Chỉ so sánh hai giả định nội bộ, không phải CO₂ thực tế đã tiết kiệm.");}
            for(TripAnalytics.Leg leg:s.legs){
                heading(c,leg.title);line(c,leg.fuel.label+" • "+TripAnalytics.km(leg.metres)+" km",TripAnalytics.kg(TripAnalytics.grams(leg))+" kg",false);
                hint(c,"Hệ số mô phỏng "+TripAnalytics.kg(leg.fuel.gramsPerKm)+" kg/km");
                LinearLayout r=row();MaterialButton edit=btn("Sửa",false);edit.setOnClickListener(v->carbonForm(leg));r.addView(edit,new LinearLayout.LayoutParams(0,-2,1));MaterialButton remove=btn("Xóa",false);remove.setOnClickListener(v->confirm("Bỏ chặng ước tính?","Chỉ xóa chặng trong kịch bản riêng, không sửa lịch trình.",()->saveScenario(x->x.remove(leg.id))));r.addView(remove,new LinearLayout.LayoutParams(0,-2,1));c.addView(r);
            }
        }
        action(c,"+ Nhập chặng ước tính",true,()->carbonForm(null));
    }
    private interface ScenarioChange{void apply(TripAnalytics.Scenario s);}
    private boolean saveScenario(ScenarioChange change){
        if(!trip.isCurrent(this))return false;
        try{synchronized(LEDGER_LOCK){TripAnalytics.Scenario s=readScenario();change.apply(s);s.validate();if(!trip.write(SCENARIO_KIND,s))throw new IllegalStateException("Chưa lưu được kịch bản.");}render();return true;}
        catch(RuntimeException e){toast(e.getMessage()==null?"Chưa lưu được.":e.getMessage());return false;}
    }
    private void carbonForm(TripAnalytics.Leg old){
        LinearLayout p=formBody();hint(p,"Đây là quãng đường bạn tự nhập để mô phỏng, chưa được đo hay xác minh tự động.");
        EditText title=field("Tên chặng",old==null?"":old.title,InputType.TYPE_CLASS_TEXT,120);p.addView(title);
        List<String> labels=new ArrayList<>();for(TripAnalytics.Fuel f:TripAnalytics.Fuel.values())labels.add(f.label+" • "+TripAnalytics.kg(f.gramsPerKm)+" kg/km");
        Spinner fuel=spinner(labels,old==null?0:old.fuel.ordinal());p.addView(fuel);
        EditText km=field("Khoảng cách km (ví dụ 12,5)",old==null?"":TripAnalytics.km(old.metres),InputType.TYPE_CLASS_TEXT,10);p.addView(km);
        AlertDialog d=new MaterialAlertDialogBuilder(this).setTitle(old==null?"Thêm chặng ước tính":"Sửa chặng ước tính").setView(p).setNegativeButton("Hủy",null).setPositiveButton("Lưu",null).create();
        d.setOnShowListener(v->d.getButton(-1).setOnClickListener(b->{try{String label=read(title);if(label.isEmpty()){title.setError("Nhập tên chặng.");return;}long metres=TripAnalytics.parseKm(read(km));TripAnalytics.Leg leg=new TripAnalytics.Leg(old==null?TripExpenseLedger.newId():old.id,label,TripAnalytics.Fuel.values()[fuel.getSelectedItemPosition()],metres);if(saveScenario(s->s.put(leg)))d.dismiss();}catch(RuntimeException e){km.setError(e.getMessage());}}));d.show();
    }
    private void expenses(){
        action(body,"+ Thêm chi tiêu",true,()->openForm(null,null));action(body,"Lọc khoản chi",false,this::filters);
        if(!category.isEmpty()||!payerFilter.isEmpty()||!dateFilter.isEmpty())hint(body,"Đang lọc: "+(category.isEmpty()?"mọi loại":category)+" • "+(payerFilter.isEmpty()?"mọi người":book.label(payerFilter))+" • "+(dateFilter.isEmpty()?"mọi ngày":dateFilter));
        LinearLayout stats=card();heading(stats,"Chi theo nhóm");boolean any=false;for(Map.Entry<String,Long> entry:book.categoryTotals().entrySet())if(entry.getValue()>0){line(stats,entry.getKey(),money(entry.getValue()),false);any=true;}if(!any)hint(stats,"Chưa có dữ liệu.");
        List<Expense> rows=new ArrayList<>();for(Expense e:book.expenses)if(!e.deleted&&(category.isEmpty()||category.equals(e.category))&&(payerFilter.isEmpty()||payerFilter.equals(e.payer))&&(dateFilter.isEmpty()||dateFilter.equals(e.date)))rows.add(e);
        rows.sort((a,b)->{int n=b.date.compareTo(a.date);return n!=0?n:b.time.compareTo(a.time);});heading(body,"Khoản chi • "+rows.size());
        if(rows.isEmpty()){hint(card(),"Chưa có khoản nào trong bộ lọc. Ví dụ: tiền ăn 300.000 đ (ví dụ không tính vào tổng).");return;}
        int max=Math.min(rows.size(),40*(page+1));for(int i=0;i<max;i++)expenseRow(rows.get(i));if(max<rows.size())action(body,"Xem thêm",false,()->{page++;render();});
    }
    private void expenseRow(Expense e){
        LinearLayout c=card();c.addView(text(e.title,16,true,R.color.gs_text_primary));hint(c,e.date+" "+e.time+" • "+e.category+" • "+(e.personal?"Khoản riêng":"Nhóm cục bộ"));
        line(c,"Người trả: "+book.label(e.payer),money(e.amount),true);long returned=book.refundTotal(e.id);if(returned>0){line(c,"Đã ghi tiền hoàn",money(returned),false);line(c,"Chi ròng",money(e.amount-returned),false);}
        if(!e.personal)for(Share s:e.shares)line(c,book.label(s.person),money(s.amount),false);
        if(e.stopName!=null&&!e.stopName.isEmpty()){boolean found=false;if(trip.stops!=null)for(com.greensteps.mobile.data.local.TripHubData.Stop stop:trip.stops)if(Objects.equals(e.stopId,stop.id()))found=true;hint(c,"Điểm: "+e.stopName+(found?"":" (tên lưu lại, có thể đã rời lịch)"));}
        if(e.orderRef!=null&&!e.orderRef.isEmpty())hint(c,"Mã đơn ghi thủ công: "+e.orderRef+" • "+orderStageLabel(e.orderStage)+" • Chưa đối soát máy chủ");
        if(e.receiptId!=null){
            hint(c,"Ảnh hóa đơn lưu riêng trên thiết bị.");
            action(c,"Xem ảnh hóa đơn",false,()->viewReceipt(e.receiptId));
            action(c,"Thay ảnh hóa đơn",false,()->pickReceipt(e));
            action(c,"Bỏ ảnh hóa đơn",false,()->confirm("Bỏ ảnh?","Chỉ bỏ bản sao riêng trong sổ, giữ nguyên ảnh gốc trong thư viện.",()->{String old=e.receiptId;if(change(b->b.setReceipt(e.id,e.version,null)))discardReceiptLater(trip,old);}));
        }else action(c,"+ Gắn ảnh hóa đơn",false,()->pickReceipt(e));
        if(e.note!=null&&!e.note.isEmpty())hint(c,e.note);LinearLayout r=row();MaterialButton edit=btn("Sửa",false);edit.setOnClickListener(v->openForm(e,null));r.addView(edit,new LinearLayout.LayoutParams(0,-2,1));MaterialButton f=btn("Ghi tiền hoàn",false);f.setEnabled(returned<e.amount);f.setOnClickListener(v->refund(e));r.addView(f,new LinearLayout.LayoutParams(0,-2,1));c.addView(r);
        action(c,"Xóa khỏi tổng chi",false,()->confirm("Xóa khoản chi?","Giữ lịch sử và cho khôi phục. Các khoản hoàn trả giữa thành viên vẫn còn; số dư sẽ tính lại.",()->change(b->b.setExpenseDeleted(e.id,e.version,true))));
    }
    private void filters(){
        LinearLayout p=formBody();List<String> cs=new ArrayList<>();cs.add("Mọi nhóm");cs.addAll(TripExpenseLedger.CATEGORIES);Spinner c=spinner(cs,cs.indexOf(category));p.addView(c);
        List<String> ids=new ArrayList<>(),labels=new ArrayList<>();ids.add("");labels.add("Mọi người trả");for(Person x:book.people){ids.add(x.id);labels.add(book.label(x.id));}
        Spinner who=spinner(labels,ids.indexOf(payerFilter));p.addView(who);EditText d=field("Ngày yyyy-MM-dd hoặc bỏ trống",dateFilter,InputType.TYPE_CLASS_DATETIME|InputType.TYPE_DATETIME_VARIATION_DATE,10);p.addView(d);
        AlertDialog a=new MaterialAlertDialogBuilder(this).setTitle("Lọc khoản chi").setView(p).setNegativeButton("Hủy",null).setNeutralButton("Đặt lại",(x,w)->{category=payerFilter=dateFilter="";page=0;render();}).setPositiveButton("Áp dụng",null).create();
        a.setOnShowListener(v->a.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(w->{String value=read(d);if(!value.isEmpty()&&!TripExpenseLedger.validDate(value)){d.setError("Ngày không hợp lệ");return;}dateFilter=value;category=c.getSelectedItemPosition()==0?"":cs.get(c.getSelectedItemPosition());payerFilter=ids.get(who.getSelectedItemPosition());page=0;render();a.dismiss();}));a.show();
    }
    private void openForm(Expense old,Bundle restore){if(form==null){form=new ExpenseForm(old,restore);form.show();}}
    private final class ExpenseForm {
        final Expense old;final String id;final Bundle restore;
        final List<String> ids=new ArrayList<>(),names=new ArrayList<>(),stopIds=new ArrayList<>(),stopNames=new ArrayList<>();
        final List<CheckBox> selected=new ArrayList<>();final List<EditText> values=new ArrayList<>();
        EditText title,amount,date,time,note,orderRef;CheckBox personal,orderConfirm;Spinner cat,method,payer,stop,orderStage;LinearLayout group;AlertDialog dialog;
        ExpenseForm(Expense old,Bundle restore){this.old=old;this.restore=restore;id=restore!=null?restore.getString("id",TripExpenseLedger.newId()):old==null?TripExpenseLedger.newId():old.id;}
        String state(String key,String fallback){return restore==null?fallback:restore.getString(key,fallback);}
        void show(){
            LinearLayout p=formBody();label(p,"Mô tả");title=field("Ví dụ: ăn trưa",state("title",old==null?"":old.title),InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES,120);p.addView(title);
            label(p,"Tiền đã chi (VND nguyên)");amount=field("150000 hoặc 150.000",state("amount",old==null?"":Long.toString(old.amount)),InputType.TYPE_CLASS_TEXT,24);p.addView(amount);
            label(p,"Ngày chi");date=field("yyyy-MM-dd",state("date",old==null?TripExpenseLedger.today():old.date),InputType.TYPE_CLASS_DATETIME|InputType.TYPE_DATETIME_VARIATION_DATE,10);dateField(p,date);
            label(p,"Giờ (HH:mm)");time=field("HH:mm",state("time",old==null?TripExpenseLedger.now():old.time),InputType.TYPE_CLASS_DATETIME|InputType.TYPE_DATETIME_VARIATION_TIME,5);p.addView(time);
            label(p,"Loại chi");cat=spinner(TripExpenseLedger.CATEGORIES,TripExpenseLedger.CATEGORIES.indexOf(state("category",old==null?"Khác":old.category)));p.addView(cat);
            personal=new CheckBox(TripExpensesActivity.this);personal.setText("Khoản riêng của tôi (không tính nợ nhóm)");personal.setChecked(restore==null?old==null||old.personal:restore.getBoolean("personal"));p.addView(personal);
            group=col();p.addView(group);hint(group,"Chỉ chia với người đã đặt tên cục bộ trong trang Chia tiền. Không gửi tiền tự động.");
            Set<String> prior=new HashSet<>();if(old!=null){prior.add(old.payer);for(Share s:old.shares)prior.add(s.person);}
            for(Person person:book.people)if(!person.archived||prior.contains(person.id)){ids.add(person.id);names.add(book.label(person.id));}
            label(group,"Người trả");payer=spinner(names,ids.indexOf(state("payer",old==null?SELF:old.payer)));group.addView(payer);
            label(group,"Cách chia");method=spinner(Arrays.asList("Chia đều","Số tiền cụ thể","Theo tỷ lệ"),restore==null?(old==null||old.personal?0:1):restore.getInt("method"));group.addView(method);
            label(group,"Ai chịu khoản chi?");
            Set<String> checked=new HashSet<>();
            if(restore!=null){ArrayList<String> saved=restore.getStringArrayList("selected");if(saved!=null)checked.addAll(saved);}
            else if(old==null||old.personal)checked.addAll(ids);else for(Share s:old.shares)checked.add(s.person);
            Map<String,Long> previous=new HashMap<>();if(old!=null)for(Share s:old.shares)previous.put(s.person,s.amount);
            for(int i=0;i<ids.size();i++){String who=ids.get(i);LinearLayout r=row();CheckBox box=new CheckBox(TripExpensesActivity.this);box.setText(names.get(i));box.setChecked(checked.contains(who));selected.add(box);r.addView(box,new LinearLayout.LayoutParams(0,-2,1));EditText value=field("Giá trị",state("split:"+who,old==null?"1":Long.toString(previous.getOrDefault(who,0L))),InputType.TYPE_CLASS_NUMBER,15);values.add(value);r.addView(value,new LinearLayout.LayoutParams(dp(104),-2));group.addView(r);box.setOnCheckedChangeListener((b,c)->update());}
            method.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){public void onItemSelected(AdapterView<?> parent,View v,int pos,long item){update();}public void onNothingSelected(AdapterView<?> parent){}});
            personal.setOnCheckedChangeListener((b,c)->group.setVisibility(c?View.GONE:View.VISIBLE));group.setVisibility(personal.isChecked()?View.GONE:View.VISIBLE);update();
            label(p,"Điểm liên kết (tùy chọn)");stopIds.add("");stopNames.add("Không liên kết");
            if(trip.stops!=null)for(com.greensteps.mobile.data.local.TripHubData.Stop s:trip.stops)if(s!=null&&s.id()!=null&&!s.id().isEmpty()&&!stopIds.contains(s.id())){stopIds.add(s.id());stopNames.add(s.name());}
            String choice=state("stopId",old==null?empty(getIntent().getStringExtra("stop_id")):empty(old.stopId));
            String name=state("stopName",old==null?empty(getIntent().getStringExtra("stop_name")):empty(old.stopName));
            if(!choice.isEmpty()&&!stopIds.contains(choice)){stopIds.add(choice);stopNames.add(name.isEmpty()?"Điểm đã lưu":name);}
            stop=spinner(stopNames,stopIds.indexOf(choice));p.addView(stop);
            label(p,"Liên kết mã đơn đã kiểm tra (tùy chọn)");
            hint(p,"Không tự lấy số tiền đơn. Chỉ nhập số tiền thực trả đã kiểm tra ở màn đơn hoặc chứng từ, phân biệt cọc/phần còn lại/thanh toán một lần. Mã không xác nhận thanh toán.");
            orderRef=field("Mã đơn (nếu có)",state("orderRef",old==null?"":old.orderRef),InputType.TYPE_CLASS_TEXT,120);p.addView(orderRef);
            orderStage=spinner(Arrays.asList("Cọc đã thực trả","Số còn lại đã thực trả","Thanh toán một lần"),restore==null?(old==null||old.orderStage==null?0:old.orderStage.ordinal()):restore.getInt("orderStage"));p.addView(orderStage);
            orderConfirm=new CheckBox(TripExpensesActivity.this);orderConfirm.setText("Tôi đã kiểm tra số tiền thực sự đã trả; chỉ đang ghi thủ công.");orderConfirm.setChecked(restore==null?old!=null&&old.orderManuallyConfirmed:restore.getBoolean("orderConfirmed"));p.addView(orderConfirm);
            label(p,"Ghi chú (tùy chọn)");note=field("Nguồn tiền / mô tả hóa đơn",state("note",old==null?"":old.note),InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE,500);p.addView(note);
            dialog=new MaterialAlertDialogBuilder(TripExpensesActivity.this).setTitle(old==null?"Thêm khoản chi":"Sửa khoản chi").setView(wrap(p)).setNegativeButton("Hủy",null).setPositiveButton("Xem trước",null).create();
            dialog.setOnDismissListener(v->{if(form==this)form=null;});dialog.setOnShowListener(v->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(w->preview()));dialog.show();
        }
        void update(){for(int i=0;i<values.size();i++){EditText v=values.get(i);v.setVisibility(method.getSelectedItemPosition()==0?View.GONE:View.VISIBLE);v.setEnabled(selected.get(i).isChecked());v.setHint(method.getSelectedItemPosition()==1?"VND":"Tỷ lệ");}}
        Expense build(){
            Expense e=new Expense();e.id=id;e.title=read(title);e.date=read(date);e.time=read(time);e.amount=TripExpenseLedger.parseMoney(read(amount),false);e.category=TripExpenseLedger.CATEGORIES.get(cat.getSelectedItemPosition());e.note=read(note);e.personal=personal.isChecked();
            if(e.title.isEmpty()||!TripExpenseLedger.validDate(e.date)||!TripExpenseLedger.validTime(e.time))throw new IllegalArgumentException("Nhập mô tả và ngày, giờ hợp lệ.");
            Map<String,Long> split=new LinkedHashMap<>();if(e.personal){e.payer=SELF;e.method=Split.EQUAL;split.put(SELF,1L);}else{e.payer=ids.get(payer.getSelectedItemPosition());e.method=Split.values()[method.getSelectedItemPosition()];for(int i=0;i<selected.size();i++)if(selected.get(i).isChecked())split.put(ids.get(i),e.method==Split.EQUAL?1L:TripExpenseLedger.parseMoney(read(values.get(i)),true));}
            e.shares=TripExpenseLedger.allocate(e.amount,split,e.method);
            int idx=stop.getSelectedItemPosition();if(idx>0){e.stopId=stopIds.get(idx);e.stopName=stopNames.get(idx);}
            String ref=read(orderRef);if(!ref.isEmpty()){
                if(!orderConfirm.isChecked())throw new IllegalArgumentException("Kiểm tra số tiền thực trả rồi xác nhận liên kết mã đơn.");
                e.orderRef=ref;e.orderStage=OrderStage.values()[orderStage.getSelectedItemPosition()];e.orderManuallyConfirmed=true;
            }
            return e;
        }
        void preview(){
            try{Expense e=build();StringBuilder msg=new StringBuilder(e.title+"\n"+money(e.amount)+" • "+e.date+" "+e.time+"\nNgười trả: "+book.label(e.payer)+"\n");for(Share s:e.shares)msg.append("\n").append(book.label(s.person)).append(": ").append(money(s.amount));
                if(TripExpenseLedger.validDate(trip.startDate)&&e.date.compareTo(trip.startDate)<0||TripExpenseLedger.validDate(trip.endDate)&&e.date.compareTo(trip.endDate)>0)msg.append("\n\nNgày ngoài chuyến, vẫn có thể lưu.");
                if(e.orderRef!=null)msg.append("\n\nMã đơn ghi thủ công: ").append(e.orderRef).append(" • ").append(orderStageLabel(e.orderStage)).append(". Không xác nhận với máy chủ.");if(old!=null)msg.append("\n\nSố dư sẽ tính lại; các hoàn trả cũ vẫn giữ.");
                confirm("Xác nhận khoản chi",msg.toString(),()->{if(change(b->{if(old==null)b.addExpense(e);else b.editExpense(e,old.version);}))dialog.dismiss();});
            }catch(RuntimeException ex){toast(ex.getMessage()==null?"Kiểm tra nội dung.":ex.getMessage());}
        }
        Bundle snapshot(){Bundle b=new Bundle();b.putString("id",id);if(old!=null){b.putString("editing",old.id);b.putInt("version",old.version);}b.putString("title",read(title));b.putString("amount",read(amount));b.putString("date",read(date));b.putString("time",read(time));b.putString("note",read(note));b.putString("orderRef",read(orderRef));b.putInt("orderStage",orderStage.getSelectedItemPosition());b.putBoolean("orderConfirmed",orderConfirm.isChecked());b.putString("category",TripExpenseLedger.CATEGORIES.get(cat.getSelectedItemPosition()));b.putBoolean("personal",personal.isChecked());b.putString("payer",ids.get(payer.getSelectedItemPosition()));b.putInt("method",method.getSelectedItemPosition());b.putString("stopId",stopIds.get(stop.getSelectedItemPosition()));b.putString("stopName",stopNames.get(stop.getSelectedItemPosition()));ArrayList<String> names=new ArrayList<>();for(int i=0;i<selected.size();i++){if(selected.get(i).isChecked())names.add(ids.get(i));b.putString("split:"+ids.get(i),read(values.get(i)));}b.putStringArrayList("selected",names);return b;}
    }
    private static String orderStageLabel(OrderStage stage){if(stage==OrderStage.DEPOSIT)return "Cọc";if(stage==OrderStage.BALANCE)return "Phần còn lại";return "Thanh toán một lần";}
    private void pickReceipt(Expense e){
        if(photoPicker==null||receiptExpense!=null)return;
        if(!trip.isCurrent(this))return;
        receiptExpense=e.id;receiptVersion=e.version;
        try{photoPicker.launch("image/*");}catch(RuntimeException ex){receiptExpense=null;toast("Không mở được trình chọn ảnh.");}
    }
    private static JournalMediaStore mediaStore(TripWorkspace workspace,android.content.Context context){
        return new JournalMediaStore(context,workspace.mediaDirectory(MEDIA_KIND));
    }
    private void onReceiptPicked(android.net.Uri uri){
        final String target=receiptExpense;final int version=receiptVersion;receiptExpense=null;
        if(uri==null||target==null||trip==null||!trip.isCurrent(this))return;
        final TripWorkspace workspace=trip;final android.content.Context app=getApplicationContext();
        toast("Đang sao chép ảnh riêng trên máy…");
        MEDIA.execute(()->{
            JournalMediaStore store=null;String imported=null;boolean success=false;
            try{
                if(!workspace.isCurrent(app))return;
                store=mediaStore(workspace,app);
                imported=store.importUri(uri).id;
                String previous;
                synchronized(LEDGER_LOCK){
                    if(!workspace.isCurrent(app))throw new IllegalStateException("Chuyến đã thay đổi.");
                    TripExpenseSqlite.Snapshot snapshot=TripExpenseSqlite.load(app,workspace);Book latest=snapshot.book;Expense e=latest.findExpense(target);
                    if(e==null)throw new IllegalArgumentException("Khoản chi không còn.");
                    previous=e.receiptId;
                    latest.setReceipt(target,version,imported);latest.validate();
                    if(!TripExpenseSqlite.save(app,workspace,snapshot.revision,latest))throw new IllegalStateException("Chưa lưu được ảnh.");
                    success=true;
                    if(previous!=null)store.discard(previous,latest.receiptRefs());
                    store.sweep(latest.receiptRefs(),System.currentTimeMillis());
                }
            }catch(java.io.IOException|RuntimeException ex){
                // Discard only the new owned copy, never the old attachment or source file.
                if(store!=null&&imported!=null&&!success){
                    synchronized(LEDGER_LOCK){
                        try{Book latest=loadBook(app,workspace);store.discard(imported,latest.receiptRefs());}
                        catch(RuntimeException ignored){}
                    }
                }
            }finally{
                boolean ok=success;
                new android.os.Handler(android.os.Looper.getMainLooper()).post(()->{
                    TripExpensesActivity a=active.get();
                    if(a!=null&&!a.isFinishing()&&!a.isDestroyed()&&a.trip!=null&&a.trip.id.equals(workspace.id)&&a.trip.scope.equals(workspace.scope)&&a.trip.isCurrent(a)){
                        if(a.form==null)a.reload();
                        a.toast(ok?"Ảnh hóa đơn đã được lưu riêng.":"Chưa lưu được ảnh. Khoản chi và ảnh cũ được giữ lại; kiểm tra quyền, kích thước hoặc thử lại.");
                    }
                });
            }
        });
    }
    private void discardReceiptLater(TripWorkspace workspace,String mediaId){
        android.content.Context app=getApplicationContext();
        MEDIA.execute(()->{if(!workspace.isCurrent(app))return;try{synchronized(LEDGER_LOCK){Book latest=loadBook(app,workspace);mediaStore(workspace,app).discard(mediaId,latest.receiptRefs());}}catch(RuntimeException ignored){}});
    }
    private void viewReceipt(String id){
        try{
            if(!trip.isCurrent(this))return;
            java.io.File f=mediaStore(trip,this).image(id);
            if(f==null||!f.isFile()){toast("Bản sao ảnh không còn đọc được; có thể thay ảnh.");return;}
            ImageView image=new ImageView(this);image.setAdjustViewBounds(true);image.setScaleType(ImageView.ScaleType.FIT_CENTER);
            LinearLayout p=formBody();p.addView(image,new LinearLayout.LayoutParams(-1,dp(340)));hint(p,"Chỉ xem ảnh riêng trên máy; không gửi đến nhóm hoặc cộng đồng.");
            AlertDialog d=new MaterialAlertDialogBuilder(this).setTitle("Ảnh hóa đơn").setView(p).setNegativeButton("Đóng",null).create();
            d.setOnDismissListener(v->com.bumptech.glide.Glide.with(this).clear(image));
            d.show();
            com.bumptech.glide.Glide.with(this).load(f).diskCacheStrategy(com.bumptech.glide.load.engine.DiskCacheStrategy.NONE).skipMemoryCache(true).into(image);
        }catch(RuntimeException e){toast("Không thể mở ảnh hóa đơn.");}
    }
    private void refund(Expense e){
        LinearLayout p=formBody();hint(p,"Chỉ ghi tiền đã thực tế nhận lại bên ngoài. Không gửi yêu cầu hoàn tiền đến đối tác.");line(p,"Còn được ghi hoàn",money(e.amount-book.refundTotal(e.id)),true);
        EditText amount=field("Số tiền VND","",InputType.TYPE_CLASS_NUMBER,16);p.addView(amount);EditText date=field("yyyy-MM-dd",TripExpenseLedger.today(),InputType.TYPE_CLASS_DATETIME|InputType.TYPE_DATETIME_VARIATION_DATE,10);label(p,"Ngày nhận lại tiền");dateField(p,date);
        EditText note=field("Ghi chú","",InputType.TYPE_CLASS_TEXT,500);p.addView(note);String id=TripExpenseLedger.newId();
        AlertDialog d=new MaterialAlertDialogBuilder(this).setTitle("Ghi nhận tiền hoàn").setView(wrap(p)).setNegativeButton("Hủy",null).setPositiveButton("Ghi nhận",null).create();
        d.setOnShowListener(v->d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(w->{try{Refund r=new Refund();r.id=id;r.expenseId=e.id;r.amount=TripExpenseLedger.parseMoney(read(amount),false);r.date=read(date);r.note=read(note);if(change(b->b.addRefund(r)))d.dismiss();}catch(IllegalArgumentException ex){amount.setError(ex.getMessage());}}));d.show();
    }
    private void group(){
        LinearLayout m=card();heading(m,"Người đi cùng");hint(m,"Tên chỉ là nhãn trên máy, không liên hệ hoặc cấp quyền tài khoản.");
        for(Person person:book.people){LinearLayout r=row();r.addView(text(book.label(person.id),14,false,R.color.gs_text_primary),new LinearLayout.LayoutParams(0,-2,1));if(!SELF.equals(person.id)){MaterialButton b=btn(person.archived?"Khôi phục":"Rời nhóm",false);b.setOnClickListener(v->confirm(person.archived?"Khôi phục người này?":"Đánh dấu đã rời?","Giữ nguyên các khoản cũ và số dư.",()->change(l->l.archivePerson(person.id,!person.archived))));r.addView(b);}m.addView(r);}
        action(m,"+ Thêm người",false,this::addPerson);
        LinearLayout balance=card();heading(balance,"Số dư nhóm");hint(balance,"Dương = cần nhận, âm = cần trả. Khoản riêng không tính vào nhóm.");
        for(Map.Entry<String,Long> e:book.balances().entrySet())line(balance,book.label(e.getKey()),e.getValue()==0?"Đã cân bằng":(e.getValue()>0?"Nhận ":"Trả ")+money(Math.abs(e.getValue())),false);
        heading(balance,"Gợi ý trả lại");List<Transfer> suggested=book.transfers();if(suggested.isEmpty())hint(balance,"Không có khoản nợ nhóm cần đối soát.");
        for(Transfer t:suggested){line(balance,book.label(t.from)+" → "+book.label(t.to),money(t.amount),true);action(balance,"Ghi hoàn trả này",false,()->settlement(t));}
        action(body,"+ Ghi hoàn trả thủ công",true,()->settlement(null));heading(body,"Lịch sử hoàn trả");
        List<Settlement> rows=new ArrayList<>(book.settlements);Collections.reverse(rows);int max=Math.min(rows.size(),40*(page+1));for(int i=0;i<max;i++)settlementRow(rows.get(i));if(max<rows.size())action(body,"Xem thêm",false,()->{page++;render();});if(rows.isEmpty())hint(body,"Chưa có khoản hoàn trả.");
        action(body,"Chia sẻ tóm tắt nhóm",false,this::shareSummary);
    }
    private void addPerson(){LinearLayout p=formBody();EditText name=field("Tên để phân biệt","",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_WORDS,80);p.addView(name);String id=TripExpenseLedger.newId();
        AlertDialog d=new MaterialAlertDialogBuilder(this).setTitle("Thêm người đi cùng").setView(p).setNegativeButton("Hủy",null).setPositiveButton("Thêm",null).create();d.setOnShowListener(v->d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(w->{if(change(b->b.addPerson(id,read(name))))d.dismiss();}));d.show();}
    private void settlement(Transfer t){
        if(book.people.size()<2){toast("Thêm người đi cùng trước.");return;}
        LinearLayout p=formBody();hint(p,"Ghi tiền đã trả ngoài app. Không chuyển tiền và không xác thực ngân hàng.");List<String> ids=new ArrayList<>(),names=new ArrayList<>();for(Person person:book.people){ids.add(person.id);names.add(book.label(person.id));}
        label(p,"Người gửi");Spinner from=spinner(names,t==null?0:ids.indexOf(t.from));p.addView(from);label(p,"Người nhận");Spinner to=spinner(names,t==null?1:ids.indexOf(t.to));p.addView(to);
        EditText amount=field("Tiền VND",t==null?"":Long.toString(t.amount),InputType.TYPE_CLASS_NUMBER,16);p.addView(amount);EditText date=field("yyyy-MM-dd",TripExpenseLedger.today(),InputType.TYPE_CLASS_DATETIME|InputType.TYPE_DATETIME_VARIATION_DATE,10);label(p,"Ngày trả");dateField(p,date);EditText note=field("Ghi chú","",InputType.TYPE_CLASS_TEXT,500);p.addView(note);
        CheckBox over=new CheckBox(this);over.setText("Đây thực sự là trả dư/trả trước nếu vượt số dư");p.addView(over);String id=TripExpenseLedger.newId();
        AlertDialog d=new MaterialAlertDialogBuilder(this).setTitle("Ghi hoàn trả").setView(wrap(p)).setNegativeButton("Hủy",null).setPositiveButton("Ghi chờ xác nhận",null).create();
        d.setOnShowListener(v->d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(w->{try{Settlement s=new Settlement();s.id=id;s.from=ids.get(from.getSelectedItemPosition());s.to=ids.get(to.getSelectedItemPosition());s.amount=TripExpenseLedger.parseMoney(read(amount),false);s.date=read(date);s.note=read(note);if(change(b->b.addSettlement(s,over.isChecked())))d.dismiss();}catch(IllegalArgumentException ex){amount.setError(ex.getMessage());}}));d.show();
    }
    private String status(SettlementState s){switch(s){case PENDING:return "Chờ ghi nhận";case CONFIRMED:return "Đã ghi nhận thủ công";case REJECTED:return "Không xác nhận";default:return "Đã hủy ghi nhận";}}
    private void settlementRow(Settlement s){
        LinearLayout c=card();line(c,book.label(s.from)+" → "+book.label(s.to),money(s.amount),true);hint(c,s.date+" • "+status(s.state)+(s.overpayment?" • Trả dư/trả trước":""));if(s.note!=null&&!s.note.isEmpty())hint(c,s.note);
        if(s.state==SettlementState.PENDING){action(c,"Xác nhận đã trả bên ngoài",false,()->{boolean over=s.amount>book.allowableSettlement(s.from,s.to);confirm(over?"Xác nhận cả phần trả dư?":"Ghi nhận đã trả?",(over?"Số dư hiện tại đã đổi, khoản có thể là trả dư. ":"")+"Chỉ xác nhận khi hoàn trả đã thực sự xảy ra. Không phải xác nhận từ người nhận hoặc ngân hàng.",()->change(b->b.transitionSettlement(s.id,s.version,SettlementState.CONFIRMED,over)));});action(c,"Không xác nhận",false,()->change(b->b.transitionSettlement(s.id,s.version,SettlementState.REJECTED,false)));}
        if(s.state==SettlementState.CONFIRMED||s.state==SettlementState.PENDING)action(c,"Hủy bút toán",false,()->confirm("Hủy ghi nhận?","Chỉ sửa số dư sổ trên máy, không lấy lại tiền đã trả.",()->change(b->b.transitionSettlement(s.id,s.version,SettlementState.VOID,false))));
    }
    private void shareSummary(){StringBuilder s=new StringBuilder("Tóm tắt chi nhóm • "+trip.title+"\nSổ cục bộ, không xác nhận thanh toán.\nThực chi nhóm: "+money(book.actual()-book.personalActual()));for(Map.Entry<String,Long> e:book.balances().entrySet())s.append("\n").append(book.label(e.getKey())).append(": ").append(e.getValue()==0?"0 đ":(e.getValue()>0?"Nhận ":"Trả ")+money(Math.abs(e.getValue())));String result=s.toString();confirm("Chia sẻ thông tin nhóm",result+"\n\nKhông gồm khoản riêng, ghi chú, hóa đơn, mã đơn. Chọn người nhận ở màn chia sẻ.",()->startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,result),"Chia sẻ tóm tắt chi nhóm")));}
    private void history(){
        heading(body,"Khoản chi đã xóa");boolean any=false;int count=0;
        for(Expense e:book.expenses)if(e.deleted){any=true;if(count++>=40*(page+1))continue;LinearLayout c=card();line(c,e.title,money(e.amount),true);hint(c,e.date+" • Đã xóa khỏi tổng");action(c,"Khôi phục",false,()->change(b->b.setExpenseDeleted(e.id,e.version,false)));}if(!any)hint(body,"Chưa xóa khoản nào.");if(count>40*(page+1))action(body,"Xem thêm khoản xóa",false,()->{page++;render();});
        heading(body,"Tiền hoàn đã ghi");if(book.refunds.isEmpty())hint(body,"Chưa có bút toán hoàn.");List<Refund> rs=new ArrayList<>(book.refunds);Collections.reverse(rs);int max=Math.min(rs.size(),40*(page+1));for(int i=0;i<max;i++){Refund r=rs.get(i);Expense e=book.findExpense(r.expenseId);LinearLayout c=card();line(c,e==null?"Khoản đã lưu":e.title,money(r.amount),true);hint(c,r.date+(r.voided?" • Đã hủy":" • Ghi hoàn thủ công"));if(r.note!=null&&!r.note.isEmpty())hint(c,r.note);if(!r.voided)action(c,"Hủy ghi khoản hoàn",false,()->confirm("Hủy ghi nhận hoàn?","Bỏ tiền hoàn khỏi tổng chi ròng, không tác động việc hoàn tiền thực tế.",()->change(b->b.voidRefund(r.id,r.version))));}if(max<rs.size())action(body,"Xem thêm khoản hoàn",false,()->{page++;render();});
        heading(body,"Thao tác gần đây");
        List<Audit> events=new ArrayList<>(book.audit);Collections.reverse(events);
        java.text.SimpleDateFormat fmt=new java.text.SimpleDateFormat("dd/MM HH:mm",new Locale("vi","VN"));
        for(int i=0;i<Math.min(30,events.size());i++){Audit a=events.get(i);if(a!=null)hint(body,fmt.format(new Date(a.at))+" • "+auditLabel(a.action)+" • phiên bản "+a.version);}
        if(events.isEmpty())hint(body,"Chưa có thao tác.");
    }
    private static String auditLabel(String s){
        if(s==null)return "Thao tác";
        switch(s){
            case "expense-add":return "Thêm khoản chi";
            case "expense-edit":return "Sửa khoản chi";
            case "expense-delete":return "Xóa khoản";
            case "expense-restore":return "Khôi phục khoản";
            case "refund-add":return "Ghi tiền hoàn";
            case "refund-void":return "Hủy ghi tiền hoàn";
            case "receipt-set":return "Gắn/thay ảnh hóa đơn";
            case "person-archive":return "Người rời nhóm";
            case "person-restore":return "Khôi phục người";
            case "settlement-pending":return "Ghi hoàn trả chờ";
            case "settlement-confirmed":return "Ghi nhận hoàn trả";
            case "settlement-rejected":return "Không xác nhận";
            case "settlement-void":return "Hủy ghi hoàn trả";
            default:return "Cập nhật sổ";
        }
    }
}
