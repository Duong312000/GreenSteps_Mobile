package com.greensteps.mobile.ui;

import android.os.Bundle;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;


import com.greensteps.mobile.data.model.FullApiModels;
import com.greensteps.mobile.data.network.ApiClient;
import com.greensteps.mobile.databinding.ActivityTransportDetailBinding;
import com.greensteps.mobile.util.FormatUtils;


import java.util.Calendar;
import java.util.Locale;
import java.util.Date;
import android.view.View;
import android.content.Intent;
import com.greensteps.mobile.data.local.SessionManager;
import com.greensteps.mobile.data.model.FullApiModels.*;
import com.google.android.material.chip.Chip;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class TransportDetailActivity extends AppCompatActivity {

    private ActivityTransportDetailBinding binding;
    private String id;
    private String kind;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityTransportDetailBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        com.greensteps.mobile.util.InsetsHelper.applyTopAndBottomInsets(binding.getRoot());

        id = getIntent().getStringExtra("id");
        kind = getIntent().getStringExtra("kind");
        String title = getIntent().getStringExtra("title");
        double price = getIntent().getDoubleExtra("price", 0);

        binding.btnBack.setOnClickListener(v -> finish());
        binding.tvTransTitle.setText(FormatUtils.safeText(title, "Phương tiện xanh"));
        binding.tvTransMeta.setText(FormatUtils.formatVnd(price));

        rental = "rental".equals(kind);
        session = new SessionManager(this);
        if(com.greensteps.mobile.BuildConfig.PILOT_CHECKOUT)pilotUi=new TransportPilotUi(this,getIntent().getBooleanExtra("guest_mode",false));
        Calendar tomorrow = Calendar.getInstance(RidePlan.VN);
        tomorrow.add(Calendar.DAY_OF_MONTH, 1);
        binding.etTransDate.setText(RidePlan.format("yyyy-MM-dd").format(tomorrow.getTime()));
        ReservationFields.date(binding.etTransDate, tomorrow);
        binding.pickupDate.setVisibility(rental ? View.VISIBLE : View.GONE);
        binding.pickupTime.setVisibility(rental ? View.VISIBLE : View.GONE);
        binding.passengerField.setVisibility(rental ? View.GONE : View.VISIBLE);
        binding.etTransSeats.setText("1");
        binding.pickupTime.setOnClickListener(v -> new android.app.TimePickerDialog(this, (picker,h,m) -> {
            hour = h;
            minute = m;
            update();
        },hour,minute,true).show());
        if (rental) for (int count : new int[]{1,3,6,24,48,72}) {
            Chip chip = new Chip(this);
            chip.setId(View.generateViewId());
            chip.setCheckable(true);
            chip.setText(count < 24 ? count + " giờ" : count / 24 + " ngày");
            binding.hours.addView(chip);
            chip.setChecked(count == duration);
            chip.setOnClickListener(v -> { duration = count; update(); });
        }
        binding.hours.addOnLayoutChangeListener((view,l,t,r,b,ol,ot,or,ob) -> {
            if (r-l == or-ol) return;
            int width = (r-l-2*binding.hours.getChipSpacingHorizontal())/3;
            for (int i=0;i<binding.hours.getChildCount();i++) {
                Chip chip = (Chip)binding.hours.getChildAt(i);
                chip.setGravity(android.view.Gravity.CENTER_VERTICAL | android.view.Gravity.START);
                chip.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);
                chip.setWidth(width);
            }
        });
        android.text.TextWatcher watcher = new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s,int a,int b,int c) {}
            public void onTextChanged(CharSequence s,int a,int b,int c) {}
            public void afterTextChanged(android.text.Editable e) { update(); }
        };
        binding.etTransDate.addTextChangedListener(watcher);
        binding.etTransSeats.addTextChangedListener(watcher);
        ReservationFields.photo(binding.reservationPhoto, getIntent().getStringExtra("image"));
        loadDetail();
    }

    private TransportPilotUi pilotUi;
    private int duration = 24, hour = 8, minute;
    private boolean rental;
    private SessionManager session;
    private TransportItem item;
    private TransportStop pickup,dropoff;
    private android.widget.LinearLayout detailsPanel;
    private int galleryIndex;
    private final androidx.activity.result.ActivityResultLauncher<Intent> login = registerForActivityResult(
        new androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult(), result -> {
            if (session.isLoggedIn() && item != null) { update(); confirm(); }
        });

    private void loadDetail() {
        binding.btnBookTransport.setEnabled(false);
        binding.btnBookTransport.setText("Đang tải thông tin…");
        update();
        Call<TransportDetailResponse> call = rental ? ApiClient.get(this).getTransportRentalDetail(id)
                : ApiClient.get(this).getTransportTripDetail(id);
        call.enqueue(new Callback<>() {
            public void onResponse(Call<TransportDetailResponse> c, Response<TransportDetailResponse> r) {
                if (isFinishing() || isDestroyed()) return;
                TransportItem data = r.isSuccessful() && r.body() != null ? r.body().data : null;
                if (data == null || !data.getId().equals(id) || data.getPriceValue() <= 0
                        || rental && (data.pricePerDay == null || data.pricePerHour == null)) {
                    retry();
                    return;
                }
                item = data;
                installTransportDetails();
                binding.tvTransTitle.setText(item.getDisplayTitle());
                binding.tvTransMeta.setText(item.getDisplaySubtitle() + "  ·  " + money(item.getPriceValue())
                        + (rental ? "/ngày  ·  " + money(item.pricePerHour) + "/giờ" : "/vé"));
                if (binding.reservationPhoto.getTag() == null) ReservationFields.photo(binding.reservationPhoto,item.getDisplayImage());
                binding.notice.setText((rental && item.rental_conditions != null ? item.rental_conditions + "\n" : "")
                        + "Giữ chỗ nội bộ GreenSteps. Không trừ tiền thật hoặc gửi đơn đến nhà xe.");
                binding.btnBookTransport.setOnClickListener(v -> confirm());
                update();
            }
            public void onFailure(Call<TransportDetailResponse> c, Throwable t) { retry(); }
        });
    }

    private void installTransportDetails() {
        if(detailsPanel!=null)return;
        android.widget.LinearLayout parent=(android.widget.LinearLayout)binding.tvTransMeta.getParent();
        detailsPanel=new android.widget.LinearLayout(this); detailsPanel.setOrientation(android.widget.LinearLayout.VERTICAL);
        parent.addView(detailsPanel,parent.indexOfChild(binding.tvTransMeta)+1);
        if(item.vehicle!=null && item.vehicle.images!=null) {
            java.util.List<String> photos=new java.util.ArrayList<>();for(String photo:item.vehicle.images)if(photo!=null&&!photo.isBlank()&&photos.size()<6)photos.add(photo);
            if(!photos.isEmpty()) {
                var gallery=new com.google.android.material.button.MaterialButton(this); gallery.setText("Xem \u1ea3nh xe ("+photos.size()+")"); detailsPanel.addView(gallery);
                gallery.setOnClickListener(v->{galleryIndex=0;var image=new android.widget.ImageView(this);image.setAdjustViewBounds(true);image.setMinimumHeight(300);image.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
                    Runnable show=()->com.bumptech.glide.Glide.with(this).load(com.greensteps.mobile.config.AppConfig.resolveImageUrl(photos.get(galleryIndex))).into(image);
                    var dialog=new MaterialAlertDialogBuilder(this).setTitle(item.getDisplayTitle()).setView(image).setNegativeButton("Tr\u01b0\u1edbc",null).setPositiveButton("Sau",null).setNeutralButton("\u0110\u00f3ng",null).create();dialog.show();show.run();dialog.getButton(-2).setOnClickListener(x->{galleryIndex=(galleryIndex+photos.size()-1)%photos.size();show.run();});dialog.getButton(-1).setOnClickListener(x->{galleryIndex=(galleryIndex+1)%photos.size();show.run();});});
            }
        }
        if(rental){
            var emissions=new com.google.android.material.button.MaterialButton(this); emissions.setText("T\u00ednh ph\u00e1t th\u1ea3i CO2e");detailsPanel.addView(emissions);
            emissions.setOnClickListener(v->{var distance=new android.widget.EditText(this);distance.setInputType(android.text.InputType.TYPE_CLASS_NUMBER|android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);distance.setHint("Qu\u00e3ng \u0111\u01b0\u1eddng (km)");
            var d=new MaterialAlertDialogBuilder(this).setTitle("\u01af\u1edbc t\u00ednh ph\u00e1t th\u1ea3i").setView(distance).setNegativeButton("H\u1ee7y",null).setPositiveButton("T\u00ednh",null).create();d.show();d.getButton(-1).setOnClickListener(x->{double km;try{km=Double.parseDouble(distance.getText().toString());}catch(Exception e){distance.setError("Nh\u1eadp s\u1ed1 km");return;}if(!Double.isFinite(km)||km<0||km>5000){distance.setError("0 - 5000 km");return;}d.dismiss();compareEmissions(km);});});
        }else{
            var picks=TransportStops.pickups(item.stops);
            var pickupView=new android.widget.Spinner(this);var dropoffView=new android.widget.Spinner(this);
            var label=new android.widget.TextView(this);label.setText("\u0110i\u1ec3m \u0111\u00f3n");detailsPanel.addView(label);detailsPanel.addView(pickupView);
            var label2=new android.widget.TextView(this);label2.setText("\u0110i\u1ec3m tr\u1ea3");detailsPanel.addView(label2);detailsPanel.addView(dropoffView);
            java.util.List<TransportStop> drops=new java.util.ArrayList<>();
            pickupView.setAdapter(new android.widget.ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,picks.stream().map(a->a.name).toArray(String[]::new)));
            pickupView.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){public void onItemSelected(android.widget.AdapterView<?> p,View v,int pos,long i){pickup=picks.get(pos);drops.clear();drops.addAll(TransportStops.dropoffs(item.stops,pickup));dropoff=drops.isEmpty()?null:drops.get(0);dropoffView.setAdapter(new android.widget.ArrayAdapter<String>(TransportDetailActivity.this,android.R.layout.simple_spinner_dropdown_item,drops.stream().map(a->a.name).toArray(String[]::new)));update();} public void onNothingSelected(android.widget.AdapterView<?> p){pickup=null;dropoff=null;update();}});
            dropoffView.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){public void onItemSelected(android.widget.AdapterView<?> p,View v,int pos,long i){if(pos<drops.size())dropoff=drops.get(pos);update();}public void onNothingSelected(android.widget.AdapterView<?> p){dropoff=null;update();}});
        }
    }

    private void compareEmissions(double km){
        ApiClient.get(this).compareRentalEmissions(id,km).enqueue(new Callback<java.util.Map<String,Object>>(){
            public void onResponse(Call<java.util.Map<String,Object>> call,Response<java.util.Map<String,Object>> response){if(isFinishing()||isDestroyed())return; Object data=response.isSuccessful()&&response.body()!=null?response.body().get("data"):null;if(data instanceof java.util.Map){java.util.Map<?,?> values=(java.util.Map<?,?>)data;Object amount=values.get("estimated_co2e");if(amount instanceof Number){new MaterialAlertDialogBuilder(TransportDetailActivity.this).setTitle("\u01af\u1edbc t\u00ednh ph\u00e1t th\u1ea3i").setMessage(amount+" kg CO2e / "+km+" km\n"+java.util.Objects.toString(values.get("scope"),"")+"\n"+java.util.Objects.toString(values.get("source"),"")).setPositiveButton("OK",null).show();return;}}onFailure(call,null);}
            public void onFailure(Call<java.util.Map<String,Object>> call,Throwable error){if(!isFinishing()&&!isDestroyed())Toast.makeText(TransportDetailActivity.this,"Ch\u01b0a c\u00f3 k\u1ebft qu\u1ea3 ph\u00e1t th\u1ea3i.",Toast.LENGTH_SHORT).show();}
        });
    }

    private void retry() {
        if (isFinishing() || isDestroyed()) return;
        binding.estimate.setText("Chưa tải được thông tin phương tiện.");
        binding.btnBookTransport.setEnabled(true);
        binding.btnBookTransport.setText("Thử lại");
        binding.btnBookTransport.setOnClickListener(v -> loadDetail());
    }

    private String money(double n) { return FormatUtils.formatVnd(n); }

    private TransportBookingRequest update() {
        String clock = String.format(Locale.US,"%02d:%02d",hour,minute);
        binding.pickupTime.setText("Nhận lúc " + clock + "  ·  Đổi giờ");
        if (item == null || locked) return null;
        binding.btnBookTransport.setEnabled(false);
        binding.btnBookTransport.setText(session.isLoggedIn() ? "Xem lại yêu cầu" : "Đăng nhập để giữ chỗ");
        TransportBookingRequest request;
        if (rental) {
            Date start;
            try { start = RidePlan.format("yyyy-MM-dd HH:mm").parse(binding.etTransDate.getText() + " " + clock); }
            catch (Exception e) { return null; }
            if (!start.after(new Date())) {
                binding.estimate.setText("Chọn giờ nhận xe sau thời điểm hiện tại.");
                return null;
            }
            request = RidePlan.rental(id,start,duration);
            binding.estimate.setText("Trả xe  ·  " + RidePlan.display(request.rental_end)
                    + "\nTiền thuê  ·  " + money(RidePlan.price(item,duration))
                    + (item.deposit == null ? "" : "\nTiền cọc riêng  ·  " + money(item.deposit)));
        } else {
            int seats;
            try { seats = Integer.parseInt(binding.etTransSeats.getText().toString()); }
            catch (NumberFormatException e) { seats = 0; }
            int limit = item.available_seats == null ? 100 : Math.min(100,item.available_seats);
            if (seats < 1 || seats > limit) {
                binding.estimate.setText(limit == 0 ? "Đã hết chỗ" : "Chọn từ 1 đến " + limit + " hành khách.");
                return null;
            }
            request = new TransportBookingRequest();
            request.trip_id = id;
            request.passenger_count = seats;
            String stops = "";
            if (!TransportStops.valid(pickup,dropoff)) {
                binding.estimate.setText("Ch\u1ecdn \u0111i\u1ec3m \u0111\u00f3n v\u00e0 tr\u1ea3 h\u1ee3p l\u1ec7.");return null;
            }
            request.pickup_stop_id=pickup.id;request.dropoff_stop_id=dropoff.id;
            stops=pickup.name+" - "+dropoff.name+"\n";
            binding.estimate.setText(stops + RidePlan.display(item.departureTime) + "\n" + seats + " vé  ·  " + money(item.getPriceValue()*seats));
        }
        if(pilotUi!=null){binding.btnBookTransport.setText("Kiểm tra chỗ và báo giá");binding.notice.setText("Giá và số chỗ được xác nhận trước khi giữ chỗ. Không cần đăng nhập.");}
        binding.btnBookTransport.setEnabled(true);
        return request;
    }

    private boolean quotingRental;
    private void confirm() {
        TransportBookingRequest request = update();
        if (request == null) return;
        if(pilotUi!=null){String change=getIntent().getStringExtra("changeBookingId");if(change!=null)pilotUi.quoteChange(request,change,getIntent().getStringExtra("changeCapability"));else pilotUi.quote(request,item.getDisplayTitle());return;}
        if(rental){quoteRental(request);return;}
        showBookingConfirmation(request);
    }
    private void quoteRental(TransportBookingRequest request){
        if(quotingRental)return;quotingRental=true;binding.btnBookTransport.setEnabled(false);
        ApiClient.get(this).quoteTransportRental(id,request.rental_start,request.rental_end).enqueue(new Callback<TransportDetailResponse>(){
          public void onResponse(Call<TransportDetailResponse> c,Response<TransportDetailResponse> r){if(isFinishing()||isDestroyed())return;quotingRental=false;TransportBookingRequest current=update();if(current==null||!request.rental_start.equals(current.rental_start)||!request.rental_end.equals(current.rental_end))return;var detail=r.isSuccessful()&&r.body()!=null?r.body().data:null;if(detail==null||detail.quote==null||detail.quote.total_price==null||!Double.isFinite(detail.quote.total_price)){onFailure(c,null);return;}if(!Boolean.TRUE.equals(detail.available)){binding.estimate.setText("Xe kh\u00f4ng c\u00f2n tr\u1ed1ng trong kho\u1ea3ng th\u1eddi gian n\u00e0y.");return;}binding.estimate.setText("Tr\u1ea3 xe: "+RidePlan.display(request.rental_end)+"\nGi\u00e1 thu\u00ea: "+money(detail.quote.total_price)+(detail.quote.deposit==null?"":"\nTi\u1ec1n c\u1ecdc ri\u00eang: "+money(detail.quote.deposit)));showBookingConfirmation(request);}
          public void onFailure(Call<TransportDetailResponse> c,Throwable t){if(isFinishing()||isDestroyed())return;quotingRental=false;update();Toast.makeText(TransportDetailActivity.this,"Ch\u01b0a x\u00e1c nh\u1eadn \u0111\u01b0\u1ee3c gi\u00e1 v\u00e0 xe tr\u1ed1ng.",Toast.LENGTH_SHORT).show();}
        });
    }
    private void showBookingConfirmation(TransportBookingRequest request){
        if (!session.isLoggedIn()) {
            login.launch(new Intent(this,AuthActivity.class));
            return;
        }
        new MaterialAlertDialogBuilder(this).setTitle(item.getDisplayTitle())
            .setMessage((rental ? "Nhận xe  ·  " + RidePlan.display(request.rental_start) + "\n" : "")
                    + binding.estimate.getText() + "\n" + binding.notice.getText())
            .setNegativeButton("Sửa",null).setPositiveButton("Giữ chỗ", (dialog,w) -> send(request)).show();
    }

    private boolean locked;
    private void send(TransportBookingRequest request) {
        if (locked) return;
        locked = true;
        binding.btnBookTransport.setEnabled(false);
        binding.btnBookTransport.setText("Đang gửi…");
        ApiClient.get(this).createTransportBooking(request).enqueue(new Callback<>() {
            public void onResponse(Call<TransportBookingResult> c, Response<TransportBookingResult> r) {
                if (isFinishing() || isDestroyed()) return;
                if (r.code() >= 400 && r.code() < 500) {
                    locked = false;
                    update();
                    if (r.code() == 401) login.launch(new Intent(TransportDetailActivity.this,AuthActivity.class));
                    else Toast.makeText(TransportDetailActivity.this, r.code() == 409 ? "Dịch vụ không còn chỗ vào thời gian này." : "Chưa giữ được chỗ. Kiểm tra lựa chọn.",Toast.LENGTH_LONG).show();
                    return;
                }
                done(r.isSuccessful() && r.body() != null ? r.body().data : null);
            }
            public void onFailure(Call<TransportBookingResult> c, Throwable t) { done(null); }
        });
    }

    private void done(TransportBookingItem booking) {
        if (isFinishing() || isDestroyed()) return;
        Toast.makeText(this, booking != null && booking.id != null ? "Đã gửi yêu cầu · " + RidePlan.status(booking.status)
                : "Chưa rõ kết quả. Kiểm tra đơn trước khi gửi lại.",Toast.LENGTH_LONG).show();
        startActivity(new Intent(this,TransportActivity.class).putExtra("orders",true).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP));
        finish();
    }
}
