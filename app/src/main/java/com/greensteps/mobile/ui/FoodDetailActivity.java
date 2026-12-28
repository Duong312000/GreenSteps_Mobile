package com.greensteps.mobile.ui;

import android.os.Bundle;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import android.content.Intent;
import android.view.View;
import com.greensteps.mobile.data.local.SessionManager;
import com.greensteps.mobile.data.model.FullApiModels;
import com.greensteps.mobile.data.network.ApiClient;
import com.greensteps.mobile.databinding.ActivityFoodDetailBinding;
import com.greensteps.mobile.util.FormatUtils;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Locale;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class FoodDetailActivity extends AppCompatActivity {

    private ActivityFoodDetailBinding binding;
    private String id;
    private FullApiModels.FoodPlaceItem pricing;
    private SessionManager session;
    private boolean enabled, sending;
    private com.greensteps.mobile.data.local.FoodReservationState tableStore;
    private com.greensteps.mobile.data.local.FoodReservationState.Entry tableEntry;
    private String tableScope;
    private boolean pilotFood(){return com.greensteps.mobile.BuildConfig.PILOT_CHECKOUT;}
    private int capacity = 1000;
    private String contactName = "", contactPhone = "";
    private final androidx.activity.result.ActivityResultLauncher<Intent> picker =
            registerForActivityResult(new androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    Intent data = result.getData();
                    if (pricing != null && pricing.destination != null && ExploreFilters.normalize(data.getStringExtra("placeAddress"))
                            .contains(ExploreFilters.normalize(pricing.destination))) data.putExtra("foodCity",pricing.destination);
                    setResult(RESULT_OK,data);
                    finish();
                }
            });
    private final androidx.activity.result.ActivityResultLauncher<Intent> login =
            registerForActivityResult(new androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult(), result -> {
                configureBooking();
                if (result.getResultCode() == RESULT_OK && session.isLoggedIn() && enabled) reserveTable();
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityFoodDetailBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        com.greensteps.mobile.util.InsetsHelper.applyTopAndBottomInsets(binding.getRoot());

        id = getIntent().getStringExtra("id");
        String name = getIntent().getStringExtra("name");

        binding.btnBack.setOnClickListener(v -> finish());
        binding.tvFoodName.setText(FormatUtils.safeText(name, "Quán ăn địa phương"));

        session = new SessionManager(this);
        if(pilotFood()&&id!=null){tableScope=session.isLoggedIn()?"account:"+session.getUserId():"guest";tableStore=new com.greensteps.mobile.data.local.FoodReservationState(this,tableScope,id);tableEntry=tableStore.load();}
        Calendar cal = Calendar.getInstance(MealBooking.VIETNAM);
        cal.add(Calendar.DAY_OF_MONTH, 1);
        var dayFormat = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        dayFormat.setTimeZone(MealBooking.VIETNAM);
        binding.etFoodDate.setText(dayFormat.format(cal.getTime()));

        ReservationFields.photo(binding.reservationPhoto, getIntent().getStringExtra("image"));
        ReservationFields.date(binding.etFoodDate, cal);
        binding.etFoodTime.setFocusable(false);
        binding.etFoodTime.setOnClickListener(v -> {
            if(pilotFood()){
                var choices=pricing==null?null:pricing.reservationSlots;
                if(choices==null||choices.isEmpty()){Toast.makeText(this,"Quán chưa có giờ nhận khách đã xác minh.",Toast.LENGTH_SHORT).show();return;}
                String[] times=choices.toArray(new String[0]);
                new com.google.android.material.dialog.MaterialAlertDialogBuilder(this).setTitle("Chọn giờ đến").setItems(times,(d,i)->binding.etFoodTime.setText(times[i])).setNegativeButton("Quay lại",null).show();return;
            }
            String[] parts = binding.etFoodTime.getText().toString().split(":");
            new android.app.TimePickerDialog(this, (view, hour, minute) ->
                    binding.etFoodTime.setText(String.format(Locale.US, "%02d:%02d", hour, minute)),
                    Integer.parseInt(parts[0]), Integer.parseInt(parts[1]), true).show();
        });
        String cached = getIntent().getStringExtra("foodPrice");
        if (cached != null) pricing = new com.google.gson.Gson().fromJson(cached, FullApiModels.FoodPlaceItem.class);
        binding.lessGuests.setOnClickListener(v -> changeGuests(-1));
        binding.moreGuests.setOnClickListener(v -> changeGuests(1));
        binding.etFoodGuests.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s,int start,int count,int after) {}
            public void onTextChanged(CharSequence s,int start,int before,int count) { updateEstimate(); }
            public void afterTextChanged(android.text.Editable value) {}
        });
        updateEstimate();
        loadDetail();
        if (pricing != null) binding.tvFoodMeta.setText(FormatUtils.safeText(pricing.address, pricing.destination));
        configureBooking();
        installFoodActions();
        binding.btnReserveFood.setOnClickListener(v -> {
            if(pilotFood()&&tableEntry!=null){if(tableEntry.id!=null)refreshReservation();else if(tableEntry.request!=null)sendReservation(tableEntry.request);return;}
            if (enabled) reserveTable();
            else {
                String query = binding.tvFoodName.getText() + " " + binding.tvFoodMeta.getText();
                picker.launch(new Intent(this,InteractiveMapActivity.class)
                        .putExtra("foodAddress", pricing == null ? null : pricing.address)
                        .putExtra("placeSearch",query.substring(0,Math.min(200,query.length()))));
            }
        });
    }


    private void installFoodActions() {
        android.widget.LinearLayout parent=(android.widget.LinearLayout)binding.tvFoodDesc.getParent();
        android.widget.LinearLayout actions=new android.widget.LinearLayout(this);actions.setOrientation(android.widget.LinearLayout.VERTICAL);
        parent.addView(actions,parent.indexOfChild(binding.tvFoodDesc)+1);
        var save=new com.google.android.material.button.MaterialButton(this,null,com.google.android.material.R.attr.materialButtonOutlinedStyle);
        var share=new com.google.android.material.button.MaterialButton(this,null,com.google.android.material.R.attr.materialButtonOutlinedStyle);
        var add=new com.google.android.material.button.MaterialButton(this);
        final var prefs=getSharedPreferences("greensteps_food_saved",MODE_PRIVATE);
        Runnable refresh=()->save.setText(prefs.getBoolean(id,false)?"\u0110\u00e3 l\u01b0u qu\u00e1n":"L\u01b0u qu\u00e1n");
        if(id==null || id.isEmpty())return;
        refresh.run();save.setOnClickListener(v->{boolean ok=prefs.edit().putBoolean(id,!prefs.getBoolean(id,false)).commit();if(ok)refresh.run();});
        share.setText("Chia s\u1ebb qu\u00e1n");share.setOnClickListener(v->{
            String query=binding.tvFoodName.getText()+" "+binding.tvFoodMeta.getText();
            Intent send=new Intent(Intent.ACTION_SEND).setType("text/plain");
            send.putExtra(Intent.EXTRA_TEXT,query+"\nhttps://www.google.com/maps/search/?api=1&query="+android.net.Uri.encode(query));
            startActivity(Intent.createChooser(send,"Chia s\u1ebb"));
        });
        add.setText("Th\u00eam v\u00e0o l\u1ecbch tr\u00ecnh");add.setOnClickListener(v->chooseFoodDraft());
        actions.addView(save);actions.addView(share);actions.addView(add);
    }

    private void chooseFoodDraft() {
        if(pricing==null || pricing.id==null){Toast.makeText(this,"Vui l\u00f2ng ch\u1edd t\u1ea3i th\u00f4ng tin qu\u00e1n.",Toast.LENGTH_SHORT).show();return;}
        var store=new com.greensteps.mobile.data.local.LocalTourDraftStore(this);
        var drafts=store.list(); java.util.List<String> titles=new java.util.ArrayList<>();
        for(var draft:drafts) titles.add(draft.title+" - "+draft.destination);
        titles.add("T\u1ea1o l\u1ecbch tr\u00ecnh m\u1edbi");
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(this).setTitle("Ch\u1ecdn l\u1ecbch tr\u00ecnh tr\u00ean m\u00e1y").setItems(titles.toArray(new String[0]),(dialog,index)->{
            if(index==drafts.size()) {
                var data=new java.util.ArrayList<java.util.List<java.util.Map<String,Object>>>();data.add(new java.util.ArrayList<>());
                var draft=new FullApiModels.SaveItineraryRequest("iti_"+java.util.UUID.randomUUID(),pricing.getDisplayName(),FormatUtils.safeText(pricing.destination,pricing.address),1,0,0,data);
                saveFoodStop(store,draft,1);return;
            }
            var draft=store.load(drafts.get(index).id);if(draft==null || draft.days<1)return;
            String[] days=new String[draft.days];for(int n=0;n<days.length;n++) days[n]="Ng\u00e0y "+(n+1);
            new com.google.android.material.dialog.MaterialAlertDialogBuilder(this).setTitle("Ch\u1ecdn ng\u00e0y").setItems(days,(d,n)->saveFoodStop(store,draft,n+1)).setNegativeButton("H\u1ee7y",null).show();
        }).setNegativeButton("H\u1ee7y",null).show();
    }

    private void saveFoodStop(com.greensteps.mobile.data.local.LocalTourDraftStore store,FullApiModels.SaveItineraryRequest draft,int day) {
        if(!FoodDraftEntry.append(draft,day,pricing)){Toast.makeText(this,"Qu\u00e1n \u0111\u00e3 c\u00f3 trong ng\u00e0y n\u00e0y ho\u1eb7c l\u1ecbch kh\u00f4ng h\u1ee3p l\u1ec7.",Toast.LENGTH_SHORT).show();return;}
        if(!store.save(draft)){Toast.makeText(this,"Ch\u01b0a l\u01b0u \u0111\u01b0\u1ee3c l\u1ecbch tr\u00ecnh.",Toast.LENGTH_SHORT).show();return;}
        startActivity(new Intent(this,ScheduleEditorActivity.class).putExtra("id",draft.id).putExtra("title",draft.name).putExtra("local_draft",true).putExtra("source_tour_id",store.sourceTourFor(draft.id)));
    }

    private void configureBooking() {
        boolean estimate = !FoodCatalog.estimate(pricing,1).isEmpty();
        binding.arrivalFields.setVisibility(enabled ? View.VISIBLE : View.GONE);
        binding.guestFields.setVisibility(enabled || estimate ? View.VISIBLE : View.GONE);
        binding.bookingTitle.setText(enabled ? "Đặt bàn · Giờ Việt Nam" : estimate ? "Dự tính chi phí" : "Giá tham khảo");
        binding.bookingHint.setText(enabled ? "Quán sẽ xác nhận sau khi nhận yêu cầu."
                : "Chưa hỗ trợ đặt bàn trực tuyến. Bạn có thể tìm địa chỉ và đường đi trên bản đồ.");
        binding.btnReserveFood.setText(enabled ? session.isLoggedIn() ? "Tiếp tục đặt bàn" : "Đăng nhập để đặt bàn" : "Tìm quán trên bản đồ  ↗");
        if(pilotFood()){
            if(pricing!=null&&pricing.reservationSlots!=null&&!pricing.reservationSlots.isEmpty()&&!pricing.reservationSlots.contains(binding.etFoodTime.getText().toString()))binding.etFoodTime.setText(pricing.reservationSlots.get(0));
            if(enabled)binding.btnReserveFood.setText("Gửi yêu cầu đặt bàn");
            if(tableEntry!=null)binding.btnReserveFood.setText(tableEntry.id==null?"Thử lại yêu cầu đã lưu":"Xem hoặc hủy đặt bàn");
        }
        updateEstimate();
    }

    private int guests() {
        try { return Integer.parseInt(binding.etFoodGuests.getText().toString()); }
        catch (NumberFormatException ignored) { return 0; }
    }

    private void changeGuests(int delta) {
        int n = guests();
        if (delta > 0 && n == Integer.MAX_VALUE) return;
        binding.etFoodGuests.setText(String.valueOf(Math.max(1, n + delta)));
        binding.etFoodGuests.setSelection(binding.etFoodGuests.length());
    }

    private void updateEstimate() {
        int n = guests();
        binding.moreGuests.setEnabled(n < capacity);
        binding.moreGuests.setAlpha(n < capacity ? 1f : .4f);
        binding.lessGuests.setEnabled(n > 1);
        binding.lessGuests.setAlpha(n > 1 ? 1f : .4f);
        if (pricing == null) return;
        String estimate = FoodCatalog.estimate(pricing,n);
        binding.mealPrice.setText(estimate.isEmpty() ? FoodCatalog.price(pricing).replace("\nMỗi ", " / ") : estimate);
        binding.mealPrice.setVisibility(android.view.View.VISIBLE);
    }

    private void loadDetail() {
        if (id == null) return;
        ApiClient.get(this).getFoodPlaceDetail(id).enqueue(new Callback<>() {
            @Override
            public void onResponse(@NonNull Call<FullApiModels.FoodPlaceItem> call,
                                   @NonNull Response<FullApiModels.FoodPlaceItem> response) {
                if (response.isSuccessful() && response.body() != null) {
                    FullApiModels.FoodPlaceItem p = response.body();
                    if (pricing == null || p.priceMin != null || p.avgPrice != null) pricing = p;
                    enabled = Boolean.TRUE.equals(p.bookingEnabled);
                    capacity = p.capacity == null ? 1000 : p.capacity;
                    configureBooking();
                    if (binding.reservationPhoto.getTag() == null) ReservationFields.photo(binding.reservationPhoto, p.getDisplayImage());
                    binding.tvFoodName.setText(p.getDisplayName());
                    binding.tvFoodMeta.setText(FormatUtils.safeText(p.address, FormatUtils.safeText(p.destination, "")));
                    binding.tvFoodDesc.setText(FormatUtils.safeText(p.description, "Chưa có mô tả chi tiết."));
                }
            }

            @Override
            public void onFailure(@NonNull Call<FullApiModels.FoodPlaceItem> call, @NonNull Throwable t) { Toast.makeText(FoodDetailActivity.this, "Chưa tải được thông tin mới nhất.", Toast.LENGTH_SHORT).show(); }
        });
    }

    private void reserveTable() {
        if (id == null) return;
        String date = binding.etFoodDate.getText() == null ? "" : binding.etFoodDate.getText().toString().trim();
        String time = binding.etFoodTime.getText() == null ? "18:30" : binding.etFoodTime.getText().toString().trim();
        int guests = ReservationFields.quantity(binding.etFoodGuests);
        if (guests == 0 || !enabled || sending) return;
        if (guests > capacity) { binding.etFoodGuests.setError("Tối đa " + capacity + " khách"); return; }
        if (!MealBooking.validArrival(date,time,System.currentTimeMillis())) {
            Toast.makeText(this,"Chọn giờ đến trong tương lai, tối đa 365 ngày.",Toast.LENGTH_LONG).show();
            return;
        }
        if (!session.isLoggedIn()&&!pilotFood()) {
            login.launch(new Intent(this,AuthActivity.class));
            return;
        }

        String estimate = FoodCatalog.estimate(pricing, guests);
        var fields = new android.widget.LinearLayout(this);
        fields.setOrientation(android.widget.LinearLayout.VERTICAL);
        int pad = Math.round(22 * getResources().getDisplayMetrics().density);
        fields.setPadding(pad,0,pad,pad);
        var name = new android.widget.EditText(this);
        name.setHint("Tên liên hệ");
        name.setSingleLine(true);
        name.setText(contactName.isEmpty() ? session.getUserName() : contactName);
        var phone = new android.widget.EditText(this);
        phone.setHint("Số điện thoại");
        phone.setInputType(android.text.InputType.TYPE_CLASS_PHONE);
        phone.setText(contactPhone);
        fields.addView(name);
        fields.addView(phone);
        var dialog = new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                .setTitle("Kiểm tra yêu cầu đặt bàn")
                .setView(fields)
                .setMessage(binding.tvFoodName.getText() + "\n" + binding.tvFoodMeta.getText()
                        + "\n" + date + " · " + time + " · " + guests + " khách" + (estimate.isEmpty() ? "" : "\n" + estimate))
                .setNegativeButton("Chỉnh sửa", null)
                .setPositiveButton("Gửi yêu cầu", null).show();
        dialog.setOnDismissListener(d -> {
            contactName = name.getText().toString().trim();
            contactPhone = phone.getText().toString().trim();
        });
        dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).setOnClickListener(v -> {
            String who = name.getText().toString().trim();
            String number = MealBooking.cleanPhone(phone.getText().toString());
            if (who.isEmpty() || who.length() > 100) { name.setError("Nhập tên từ 1 đến 100 ký tự"); return; }
            if (number.isEmpty()) { phone.setError("Nhập số điện thoại Việt Nam"); return; }
            dialog.dismiss();
            if (!MealBooking.validArrival(date,time,System.currentTimeMillis())) {
                Toast.makeText(this,"Giờ đến đã qua. Vui lòng chọn lại.",Toast.LENGTH_LONG).show();
                return;
            }
            sendReservation(new FullApiModels.FoodReservationRequest(date,time,guests,who,number));
        });
    }

    private void sendReservation(FullApiModels.FoodReservationRequest request) {
        if ((!enabled&&!(pilotFood()&&tableEntry!=null)) || sending) return;
        if(pilotFood()){
            String currentScope=session.isLoggedIn()?"account:"+session.getUserId():"guest";
            if(!java.util.Objects.equals(currentScope,tableScope)){Toast.makeText(this,"Mở lại địa điểm bằng đúng tài khoản.",Toast.LENGTH_LONG).show();return;}
            if(tableEntry==null){
                request.idempotencyKey=java.util.UUID.randomUUID().toString();tableEntry=new com.greensteps.mobile.data.local.FoodReservationState.Entry();tableEntry.request=request;
                if(!tableStore.save(tableEntry)){tableEntry=null;Toast.makeText(this,"Chưa lưu được yêu cầu; chưa gửi.",Toast.LENGTH_LONG).show();return;}
            }
        }
        sending = true;
        binding.btnReserveFood.setEnabled(false);
        binding.btnReserveFood.setText("Đang gửi…");
        ApiClient.get(this).reserveFoodPlace(id,request).enqueue(new Callback<>() {
            @Override public void onResponse(@NonNull Call<FullApiModels.FoodReservationResult> call,
                                             @NonNull Response<FullApiModels.FoodReservationResult> response) {
                if (isFinishing() || isDestroyed()) return;
                var result = response.body();
                if (response.isSuccessful() && result != null && result.id != null && !result.id.trim().isEmpty()) {
                    if(pilotFood()){
                        tableEntry.id=result.id;tableEntry.capability=result.managementCapability;
                        if(!tableStore.save(tableEntry)){tableEntry.id=null;unknown();return;}
                        sending=false;binding.btnReserveFood.setEnabled(true);renderReservation(result);return;
                    }
                    boolean confirmed = "confirmed".equals(result.status);
                    binding.btnReserveFood.setText(confirmed ? "Quán đã xác nhận" : "Đã gửi yêu cầu");
                    binding.bookingHint.setText((confirmed ? "Đã xác nhận" : "Đang chờ quán xác nhận") + " · "
                            + request.date + " · " + request.time + " · " + request.guests + " khách\nMã yêu cầu " + result.id);
                    binding.arrivalFields.setVisibility(View.GONE);
                    binding.guestFields.setVisibility(View.GONE);
                    binding.bookingTitle.setText("Yêu cầu đặt bàn");
                    binding.mealPrice.setVisibility(View.GONE);
                    return;
                }
                if (response.isSuccessful() || response.code() >= 500) { unknown(); return; }
                sending = false;
                if(pilotFood()&&(response.code()==400||response.code()==409||response.code()==404)){tableStore.clear();tableEntry=null;}
                enabled = response.code() != 404;
                binding.btnReserveFood.setEnabled(true);
                configureBooking();
                if (response.code() == 401) login.launch(new Intent(FoodDetailActivity.this,AuthActivity.class));
                else if (enabled) binding.bookingHint.setText(response.code() == 409
                        ? "Thời gian này không còn chỗ. Chọn giờ khác." : "Quán chưa nhận yêu cầu. Kiểm tra lại thông tin.");
            }
            private void unknown() {
                if(pilotFood()){sending=false;binding.btnReserveFood.setEnabled(true);binding.btnReserveFood.setText("Thử lại yêu cầu đã lưu");binding.bookingHint.setText("Chưa nhận được phản hồi. Thử lại đúng yêu cầu, không tạo trùng.");return;}
                binding.btnReserveFood.setText("Chưa rõ kết quả");
                binding.bookingHint.setText("Kiểm tra với quán trước khi đặt lại để tránh gửi trùng.");
            }
            @Override public void onFailure(@NonNull Call<FullApiModels.FoodReservationResult> call, @NonNull Throwable t) {
                if (!isDestroyed() && !isFinishing()) unknown();
            }
        });
    }
    private void renderReservation(FullApiModels.FoodReservationResult r){
        if(isFinishing()||isDestroyed())return;
        String state=switch(r.status==null?"":r.status){case "confirmed"->"Đã xác nhận";case "cancelled"->"Đã hủy";case "expired"->"Yêu cầu đã hết hạn";case "completed"->"Đã hoàn thành";default->"Đang chờ nhà hàng xác nhận";};
        binding.bookingHint.setText(state+" · "+FormatUtils.safeText(r.date,"")+" "+FormatUtils.safeText(r.time,"")+" · thanh toán tại quán, không thu cọc.\nMã: "+r.id);
        binding.btnReserveFood.setText("Xem hoặc hủy đặt bàn");binding.btnReserveFood.setEnabled(true);
    }
    private void refreshReservation(){
        if(sending||tableEntry==null||tableEntry.id==null)return;
        sending=true;
        ApiClient.get(this).getFoodReservation(tableEntry.id,tableEntry.capability).enqueue(new Callback<FullApiModels.FoodReservationResult>(){
            @Override public void onResponse(Call<FullApiModels.FoodReservationResult> call,Response<FullApiModels.FoodReservationResult> response){
                if(isFinishing()||isDestroyed())return;sending=false;
                var result=response.body();if(!response.isSuccessful()||result==null){Toast.makeText(FoodDetailActivity.this,"Không kiểm tra được trạng thái. Vui lòng thử lại.",Toast.LENGTH_LONG).show();return;}
                renderReservation(result);
                var dialog=new com.google.android.material.dialog.MaterialAlertDialogBuilder(FoodDetailActivity.this).setTitle("Yêu cầu đặt bàn").setMessage(binding.bookingHint.getText()).setNegativeButton("Đóng",null);
                if("pending".equals(result.status)||"confirmed".equals(result.status))dialog.setPositiveButton("Hủy đặt bàn",(d,w)->cancelReservation());
                else dialog.setPositiveButton("Đặt bàn mới",(d,w)->{tableStore.clear();tableEntry=null;configureBooking();});
                dialog.show();
            }
            @Override public void onFailure(Call<FullApiModels.FoodReservationResult> call,Throwable t){sending=false;if(!isFinishing())Toast.makeText(FoodDetailActivity.this,"Chưa kết nối được. Yêu cầu vẫn lưu.",Toast.LENGTH_LONG).show();}
        });
    }
    private void cancelReservation(){
        if(tableEntry==null||sending)return;sending=true;
        ApiClient.get(this).cancelFoodReservation(tableEntry.id,tableEntry.capability,java.util.Collections.emptyMap()).enqueue(new Callback<FullApiModels.FoodReservationResult>(){
            @Override public void onResponse(Call<FullApiModels.FoodReservationResult> call,Response<FullApiModels.FoodReservationResult> response){sending=false;if(isFinishing()||isDestroyed())return;if(response.isSuccessful()&&response.body()!=null){renderReservation(response.body());}else Toast.makeText(FoodDetailActivity.this,"Chưa hủy được. Kiểm tra lại trạng thái.",Toast.LENGTH_LONG).show();}
            @Override public void onFailure(Call<FullApiModels.FoodReservationResult> call,Throwable t){sending=false;if(!isFinishing())Toast.makeText(FoodDetailActivity.this,"Chưa nhận được xác nhận hủy.",Toast.LENGTH_LONG).show();}
        });
    }
}
