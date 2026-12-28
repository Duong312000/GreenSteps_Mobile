package com.greensteps.mobile.util;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.os.Build;
import android.provider.Settings;
import android.widget.Toast;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.greensteps.mobile.data.local.TripHubData;
import java.util.List;

/** User-facing explicit opt-in entry points; no notification permission requested until the user opts in. */
public final class TripReminderUi {
    private TripReminderUi(){}
    private static void toast(Activity a,String text){Toast.makeText(a,text,Toast.LENGTH_LONG).show();}
    private static boolean permission(Activity a){
        TripReminders.ensureChannel(a);
        if(TripReminders.canNotify(a))return true;
        if(Build.VERSION.SDK_INT>=33&&a.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED){
            a.requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},39254);
            toast(a,"Sau khi cấp quyền, mở Nhắc lịch một lần nữa để bật.");
        }else new MaterialAlertDialogBuilder(a).setTitle("Thông báo đang tắt")
            .setMessage("Bật thông báo trong cài đặt thiết bị trước khi đặt nhắc lịch.")
            .setPositiveButton("Mở cài đặt",(d,w)->a.startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,a.getPackageName())))
            .setNegativeButton("Đóng",null).show();
        return false;
    }
    public static void showTrip(Activity a,TripHubData.Trip trip,TripHubData.Detail detail,String account){
        int active=TripReminders.tripChoice(a,trip,account);
        boolean nearby=TripReminders.nearbyChoice(a,trip,account);
        var d=new MaterialAlertDialogBuilder(a).setTitle("Nhắc lịch · "+trip.title())
            .setMessage((active<0?"Nhắc trước từng điểm dừng có ngày và giờ rõ ràng.":"Đang nhắc trước "+active+" phút.")
                +"\n\nNhắc gần điểm đến: "+(nearby?"đã bật":"đang tắt")
                +". Chỉ kiểm tra khi màn Đang du lịch mở; trong 10 phút trước mốc nhắc đã chọn, nếu thật sự ở trong 500m và tín hiệu đủ chính xác, thông báo sẽ đến sớm thay cho nhắc giờ. Khi đóng màn đó, mất vị trí hoặc điểm thiếu tọa độ, nhắc giờ vẫn hoạt động."
                +"\n\nGiờ Việt Nam. Không lưu/gửi tọa độ thiết bị. Android có thể giao thông báo trễ khi tiết kiệm pin.");
        d.setPositiveButton(active<0?"Bật nhắc":"Đổi thời gian",(dialog,w)->{
            if(detail==null||TripReminderRules.trip(detail,15,System.currentTimeMillis()).isEmpty()){toast(a,"Chưa có điểm dừng tương lai đủ ngày và giờ. Cập nhật lịch trình trước.");return;}
            final int[] values={15,30,60};
            new MaterialAlertDialogBuilder(a).setTitle("Nhắc trước hoạt động").setItems(new String[]{"15 phút","30 phút","60 phút"},(x,i)->{
                List<TripReminderRules.Event> events=TripReminderRules.trip(detail,values[i],System.currentTimeMillis());
                if(events.isEmpty()){toast(a,"Không còn mốc phù hợp.");return;}
                if(!permission(a))return;
                if(TripReminders.setTrip(a,trip,detail,account,values[i])){
                    toast(a,"Đã bật nhắc theo giờ · Mốc dự kiến đầu: "+TripReminderRules.format(events.get(0).due())+" (giờ Việt Nam).");
                    if(active<0)new MaterialAlertDialogBuilder(a).setTitle("Thêm nhắc theo vị trí?")
                        .setMessage("Tùy chọn. Nhắc gần điểm đến chỉ chạy khi mở màn Đang du lịch và trong 10 phút trước mốc nhắc. Không theo dõi nền.")
                        .setNegativeButton("Chỉ theo giờ",null)
                        .setPositiveButton("Thêm vị trí",(yes,w2)->enableNearby(a,trip,account)).show();
                }else toast(a,"Chưa thể lưu nhắc lịch. Thử lại.");
            }).setNegativeButton("Đóng",null).show();
        });
        if(active>=0)d.setNeutralButton("Tùy chọn",(x,w)->new MaterialAlertDialogBuilder(a).setTitle("Tùy chọn nhắc lịch")
            .setItems(new String[]{nearby?"Tắt nhắc gần điểm đến":"Bật nhắc gần điểm đến","Tắt mọi nhắc lịch chuyến này"},(dialog,i)->{
                if(i==1){toast(a,TripReminders.disableTrip(a,trip,account)?"Đã tắt nhắc lịch.":"Chưa thể lưu. Thử lại.");}
                else if(nearby){toast(a,TripReminders.setNearby(a,trip,account,false)?"Đã tắt nhắc theo vị trí.":"Chưa thể lưu. Thử lại.");}
                else enableNearby(a,trip,account);
            }).setNegativeButton("Đóng",null).show());
        d.setNegativeButton("Đóng",null).show();
    }
    private static void enableNearby(Activity a,TripHubData.Trip trip,String account){
        if(!permission(a))return;
        if(a.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)!=android.content.pm.PackageManager.PERMISSION_GRANTED){
            a.requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION},39259);
            toast(a,"Sau khi cấp vị trí chính xác, mở Nhắc lịch rồi bật nhắc gần điểm đến. Nhắc thời gian vẫn hoạt động.");
            return;
        }
        toast(a,TripReminders.setNearby(a,trip,account,true)?"Đã bật nhắc gần điểm đến khi mở màn Đang du lịch.":"Chưa thể bật nhắc vị trí. Thử lại.");
    }
    public static void showOrder(Activity a,TripHubData.Order order,boolean guest,String account){
        int active=TripReminders.orderChoice(a,order,guest,account);
        var d=new MaterialAlertDialogBuilder(a).setTitle("Nhắc ngày đặt chỗ")
            .setMessage((active>=0?"Đang bật · ":"")+"Nhắc kiểm tra đơn theo ngày đã đặt; không suy đoán giờ khởi hành hoặc nhận phòng. Giờ Việt Nam. Trạng thái đơn mới cần mạng.");
        d.setPositiveButton(active<0?"Bật nhắc":"Đổi thời gian",(x,w)->{
            if(!TripReminderRules.confirmed(order.status())){toast(a,"Chỉ nhắc đơn có trạng thái đã xác nhận.");return;}
            new MaterialAlertDialogBuilder(a).setTitle("Chọn giờ nhắc").setItems(new String[]{"18:00 ngày trước","08:00 ngày đã đặt"},(dialog,i)->{
                var list=TripReminderRules.booking(order,i,System.currentTimeMillis());
                if(list.isEmpty()){toast(a,"Mốc nhắc đã qua hoặc chưa có ngày đặt hợp lệ.");return;}
                if(!permission(a))return;
                if(TripReminders.setOrder(a,order,guest,account,i))toast(a,"Đã bật nhắc lúc "+TripReminderRules.format(list.get(0).due())+" (giờ Việt Nam).");
                else toast(a,"Chưa thể lưu nhắc lịch. Thử lại.");
            }).setNegativeButton("Đóng",null).show();
        });
        if(active>=0)d.setNeutralButton("Tắt nhắc",(x,w)->{TripReminders.disableOrder(a,order,guest,account);toast(a,"Đã tắt nhắc đơn.");});
        d.setNegativeButton("Đóng",null).show();
    }
}
