package com.greensteps.mobile.ui;

import android.app.AlertDialog;
import android.content.*;
import android.os.Bundle;
import android.graphics.Typeface;
import android.view.View;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.greensteps.mobile.R;
import com.greensteps.mobile.data.local.*;
import com.greensteps.mobile.data.local.TripHubData.*;
import com.greensteps.mobile.data.model.*;
import com.greensteps.mobile.data.network.ApiClient;
import com.greensteps.mobile.databinding.ActivityTripHubBinding;
import com.greensteps.mobile.util.FormatUtils;
import com.greensteps.mobile.util.InsetsHelper;
import com.greensteps.mobile.util.NetworkMonitorReceiver;
import java.text.DateFormat;
import java.util.*;
import retrofit2.*;

public final class TripHubActivity extends AppCompatActivity {
    private ActivityTripHubBinding b;
    private TripHubCache cache;
    private LocalTourDraftStore drafts;
    private SessionManager session;
    private String account;
    private int generation,pending;
    private boolean failed;
    private Snapshot<Trip> remoteTrips;
    private Snapshot<Order> orders;
    private Snapshot<Notice> notices;
    private Snapshot<Ticket> tickets;
    private String ticketScope(){return account==null?"guest-management":account;}

    @Override protected void onCreate(Bundle state){
        super.onCreate(state);b=ActivityTripHubBinding.inflate(getLayoutInflater());setContentView(b.getRoot());
        InsetsHelper.applyTopAndBottomInsets(b.getRoot());
        cache=new TripHubCache(this);drafts=new LocalTourDraftStore(this);session=new SessionManager(this);
        b.back.setOnClickListener(v->finish());b.refresh.setOnClickListener(v->refresh());
    }
    @Override protected void onResume(){super.onResume();refresh();}
    private boolean online(){return NetworkMonitorReceiver.isConnected(this);}
    private String currentAccount(){return session.isLoggedIn()&&TripHubData.validId(session.getUserId())?"account:"+session.getUserId():null;}
    private boolean valid(int ticket,String scope){return !isDestroyed()&&!isFinishing()&&ticket==generation&&Objects.equals(scope,currentAccount());}
    private void refresh(){
        int ticket=++generation;account=currentAccount();pending=0;failed=false;
        remoteTrips=cache.list(account,"itineraries",Trip.class);
        orders=cache.list(account,"orders",Order.class);
        notices=cache.list(account,"notices",Notice.class);
        tickets=cache.list(ticketScope(),"tickets",Ticket.class);
        String scope=account;
        if(scope!=null&&online()){
            pending=3;
            ApiClient.get(this).getUserItineraries(session.getUserId()).enqueue(fetch(ticket,scope,"itineraries",rows->{
                var trips=TripHubData.trips(rows);
                var previous=cache.list(scope,"itineraries",Trip.class);
                if(previous!=null&&previous.items()!=null){Set<String> ids=new HashSet<>();for(Trip shown:trips)ids.add(shown.id());for(Trip old:previous.items())if(old!=null&&!ids.contains(old.id()))cache.invalidateTrip(scope,old.id());}
                com.greensteps.mobile.util.TripReminders.refreshRemoteTripList(this,scope,trips);
                return trips;
            },s->remoteTrips=s));
            ApiClient.get(this).getBookings().enqueue(fetch(ticket,scope,"orders",rows->{
                var eligible=TripHubData.tickets(rows);
                cache.save(scope,"tickets",eligible);
                tickets=new Snapshot<>(System.currentTimeMillis(),eligible);
                var updated=TripHubData.orders(rows);
                com.greensteps.mobile.util.TripReminders.refreshOrders(this,scope,updated);
                return updated;
            },s->orders=s));
            ApiClient.get(this).getUserNotifications(session.getUserId()).enqueue(fetch(ticket,scope,"notices",TripHubData::notices,s->notices=s));
        }
        render();
    }
    private <A,T> Callback<List<A>> fetch(int ticket,String scope,String key,java.util.function.Function<List<A>,List<T>> convert,java.util.function.Consumer<Snapshot<T>> set){
        return new Callback<List<A>>(){
            public void onResponse(Call<List<A>> call,Response<List<A>> response){
                if(!valid(ticket,scope))return;
                if(response.isSuccessful()&&response.body()!=null){
                    var rows=convert.apply(response.body());cache.save(scope,key,rows);
                    set.accept(new Snapshot<>(System.currentTimeMillis(),rows));
                }else failed=true;
                pending--;render();
            }
            public void onFailure(Call<List<A>> call,Throwable t){if(valid(ticket,scope)){failed=true;pending--;render();}}
        };
    }
    private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private TextView text(String label,int size,boolean bold,int color){
        var t=new TextView(this);t.setText(label);t.setTextSize(size);t.setTextColor(getColor(color));if(bold)t.setTypeface(t.getTypeface(),Typeface.BOLD);
        return t;
    }
    private void section(LinearLayout parent,String title,String extra){
        parent.removeAllViews();var heading=text(title,19,true,R.color.gs_text_primary);heading.setPadding(0,dp(20),0,dp(4));parent.addView(heading);
        if(extra!=null&&!extra.isBlank()){var note=text(extra,12,false,R.color.gs_text_muted);note.setPadding(0,0,0,dp(6));parent.addView(note);}
    }
    private String time(long ts){return ts<=0?"Chưa đồng bộ":DateFormat.getDateTimeInstance(DateFormat.SHORT,DateFormat.SHORT,new Locale("vi","VN")).format(new Date(ts));}
    private String known(Snapshot<?> s){return s==null?"Chưa có bản lưu trên máy":"Cập nhật "+time(s.savedAt());}
    private void card(LinearLayout parent,String title,String subtitle,Runnable click){
        var row=new LinearLayout(this);row.setOrientation(LinearLayout.VERTICAL);row.setBackgroundResource(R.drawable.gs_paper);
        row.setPadding(dp(14),dp(12),dp(14),dp(12));row.setMinimumHeight(dp(60));
        var lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(8);parent.addView(row,lp);
        row.addView(text(title,16,true,R.color.gs_text_primary));
        if(subtitle!=null&&!subtitle.isBlank()){var sub=text(subtitle,13,false,R.color.gs_text_muted);sub.setPadding(0,dp(5),0,0);row.addView(sub);}
        if(click!=null){row.setFocusable(true);row.setClickable(true);row.setOnClickListener(v->click.run());}
    }
    private String safe(String s,String otherwise){return FormatUtils.safeText(s,otherwise);}
    private void render(){
        if(isFinishing()||isDestroyed())return;
        b.status.setText(!online()?"Ngoại tuyến · Chỉ xem dữ liệu đã lưu. Trạng thái đơn có thể đã thay đổi."
                :pending>0?"Đang cập nhật · Vẫn xem được bản lưu trên máy."
                :failed?"Chưa đồng bộ đủ dữ liệu · Giữ bản lưu gần nhất."
                :account==null?"Khách tham quan · Lịch trình và mã đơn lưu trên máy."
                :"Dữ liệu chuyến đi · Bản xem ngoại tuyến tự lưu khi cập nhật.");
        section(b.trips,"Lịch trình",account==null?"Bản nháp trên thiết bị":known(remoteTrips)+" · Mở từng lịch để lưu chi tiết");
        var all=TripHubData.combine(TripHubData.trips(drafts.list()),remoteTrips==null?null:remoteTrips.items());
        if(all.isEmpty())card(b.trips,"Chưa có lịch trình","Bắt đầu lập kế hoạch trong Trợ lý AI.",()->startActivity(new Intent(this,MainActivity.class).putExtra("tab",R.id.nav_itinerary).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)));
        for(var trip:all)card(b.trips,safe(trip.title(),"Lịch trình"),safe(trip.destination(),"Chưa xác định điểm đến")+
                " · "+safe(trip.days(),"?")+" ngày\n"+(trip.local()?"Lưu trên máy · Xem lịch":"Lịch tài khoản · Xem chi tiết"),()->openTrip(trip));
        var archived=TripHubData.trips(drafts.listArchived());
        if(!archived.isEmpty()){
            TextView label=text("Đã lưu trữ",15,true,R.color.gs_text_secondary);label.setPadding(0,dp(14),0,0);b.trips.addView(label);
            for(var trip:archived)card(b.trips,safe(trip.title(),"Chuyến đi"),"Đã lưu trữ · Mở để xem hoặc khôi phục",()->openTrip(trip));
        }
        section(b.orders,"Đơn đặt chỗ và mã xác nhận",account==null?"Đơn khách lưu trên thiết bị":known(orders));
        if(orders!=null&&orders.items()!=null)for(var row:orders.items())
            card(b.orders,safe(row.title(),"Đơn đặt chỗ"),"Mã đơn: "+row.id()+"\n"+safe(row.date(),"Chưa có ngày")+" · "+safe(row.status(),"Chưa xác nhận"),()->openOrder(row,false,null,null));
        if(com.greensteps.mobile.BuildConfig.PILOT_CHECKOUT){card(b.orders,"Đặt gộp lịch trình","Giỏ dịch vụ và đơn thanh toán gộp",()->startActivity(new Intent(this,BundleCartActivity.class)));card(b.orders,"Đơn vận chuyển","Vé và thuê xe đã lưu",()->startActivity(new Intent(this,TransportActivity.class).putExtra("orders",true)));}
        var guests=account==null?new GuestReceiptStore(this).list():java.util.Collections.<GuestReceiptStore.Receipt>emptyList();
        for(var row:guests){
            var order=new Order(row.id(),safe(row.title(),"Đơn của khách"),row.date(),null,row.amount(),safe(row.status(),"Chưa kiểm tra trạng thái"));
            card(b.orders,order.title(),"Mã đơn: "+order.id()+"\n"+safe(order.date(),"Chưa có ngày")+" · "+order.status()+" (bản lưu)",()->openOrder(order,true,row.capability(),row.managementCapability()));
        }
        if((orders==null||orders.items()==null||orders.items().isEmpty())&&guests.isEmpty())
            card(b.orders,"Chưa có mã đơn đã lưu","Mã đặt chỗ sẽ xuất hiện sau khi tạo đơn thành công.",null);
        card(b.orders,"Tra cứu đơn đặt chỗ","Dùng mã đơn · cần kết nối mạng.",()->{
            if(!online()){Toast.makeText(this,"Cần mạng để tra cứu đơn mới.",Toast.LENGTH_SHORT).show();return;}
            startActivity(new Intent(this,BookingLookupActivity.class));
        });
        section(b.tickets,"Vé điện tử ngoại tuyến",known(tickets));
        if(tickets==null||tickets.items()==null||tickets.items().isEmpty())
            card(b.tickets,"Chưa có vé đủ điều kiện check-in","Vé thật xuất hiện sau khi máy chủ xác nhận đơn đủ điều kiện. Mã đặt chỗ không phải vé.",null);
        else for(var ticket:tickets.items())card(b.tickets,safe(ticket.title(),"Vé điện tử"),
            "Vé đã lưu · "+safe(ticket.date(),"Chưa rõ ngày")+" · Chạm để mở",()->showTicket(ticket));
        section(b.notices,"Thông báo chuyến đi",account==null?"Thông báo tài khoản và bản lưu":known(notices));
        if(notices==null||notices.items()==null||notices.items().isEmpty())
            card(b.notices,"Chưa có thông báo đã lưu",account==null?"Đơn của khách vẫn có thể kiểm tra bằng mã đơn.":"Cập nhật khi có mạng để nhận thông báo mới.",null);
        else for(var note:notices.items())card(b.notices,safe(note.title(),"Thông báo"),safe(note.message(),"")+"\n"+safe(note.date(),""),null);
        if(account!=null)card(b.notices,"Mở hộp thư thông báo","Đọc và quản lý thông báo trực tuyến.",()->{
            if(online())startActivity(new Intent(this,NotificationsActivity.class));else Toast.makeText(this,"Đang ngoại tuyến. Xem thông báo đã lưu ở trên.",Toast.LENGTH_SHORT).show();
        });
    }
    private void openTrip(Trip trip){
        startActivity(TripWorkspace.intent(this,TripOverviewActivity.class,trip.id(),trip.local()));
    }
    private void showTicket(Ticket voucher){
        var body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);body.setPadding(dp(22),dp(12),dp(22),dp(8));
        body.addView(text(safe(voucher.title(),"Vé điện tử GreenSteps"),20,true,R.color.gs_text_primary));
        body.addView(text("Mã vé điện tử",13,false,R.color.gs_text_muted));
        var code=text(voucher.code(),25,true,R.color.gs_primary);code.setTypeface(Typeface.MONOSPACE,Typeface.BOLD);code.setTextIsSelectable(true);
        code.setPadding(0,dp(12),0,dp(12));body.addView(code);
        body.addView(text("Mã đơn: "+voucher.orderId()+"\nNgày: "+safe(voucher.date(),"Chưa xác định")+
                (voucher.checkOutDate()==null?"":"\nTrả phòng: "+voucher.checkOutDate())+
                (voucher.guests()==null?"":"\nSố khách: "+voucher.guests()),15,false,R.color.gs_text_primary));
        body.addView(text("Vé máy chủ xác nhận đủ điều kiện vào "+time(voucher.checkedAt())+". Khi mất mạng, đối tác vẫn phải kiểm tra lại hiệu lực.",13,false,R.color.gs_text_muted));
        new MaterialAlertDialogBuilder(this).setTitle("Vé điện tử đã lưu").setView(body)
            .setNegativeButton("Đóng",null).setPositiveButton("Sao chép mã vé",(d,w)->{
                ((ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("Mã vé",voucher.code()));
                Toast.makeText(this,"Đã sao chép mã vé",Toast.LENGTH_SHORT).show();
            }).show();
    }
    private void openOrder(Order row,boolean guest,String capability,String managementCapability){
        String message="Mã đơn: "+row.id()+"\nNgày: "+safe(row.date(),"Chưa xác định")+
                (row.guests()==null?"":"\nSố khách: "+row.guests())+
                (row.amount()==null?"":"\nSố tiền đã ghi nhận: "+FormatUtils.money(row.amount()))+
                "\nTrạng thái đã lưu: "+safe(row.status(),"Chưa xác nhận")+
                "\nCần kết nối mạng để kiểm tra trạng thái mới; đây không phải vé xác nhận thanh toán.";
        var dialog=new MaterialAlertDialogBuilder(this).setTitle(safe(row.title(),"Đơn đặt chỗ")).setMessage(message)
            .setNeutralButton("Nhắc lịch",(d,w)->com.greensteps.mobile.util.TripReminderUi.showOrder(this,row,guest,account))
            .setNegativeButton("Sao chép mã",(d,w)->{
                ((ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("Mã đơn",row.id()));
                Toast.makeText(this,"Đã sao chép mã đơn",Toast.LENGTH_SHORT).show();
            });
        if(online())dialog.setPositiveButton(guest&&TripHubData.validId(managementCapability)?"Quản lý đơn":"Kiểm tra trực tuyến",(d,w)->startActivity(guest?
                (TripHubData.validId(managementCapability)?
                    new Intent(this,GuestOrderManagementActivity.class).putExtra("bookingId",row.id()).putExtra("managementCapability",managementCapability):
                    new Intent(this,BookingResultActivity.class).putExtra("bookingId",row.id()).putExtra("capability",capability).putExtra("guest_checkout",true)):
                new Intent(this,BookingDetailActivity.class).putExtra("bookingId",row.id())));
        dialog.show();
    }
}
