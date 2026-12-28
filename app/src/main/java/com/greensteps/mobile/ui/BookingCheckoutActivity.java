package com.greensteps.mobile.ui;

import android.app.DatePickerDialog;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.google.gson.Gson;
import com.greensteps.mobile.R;
import com.greensteps.mobile.data.local.SessionManager;
import com.greensteps.mobile.data.model.BookingModels;
import com.greensteps.mobile.data.model.CatalogItem;
import com.greensteps.mobile.data.model.ServiceInfo;
import com.greensteps.mobile.data.network.ApiClient;
import com.greensteps.mobile.data.network.GuestItineraryApi;
import com.greensteps.mobile.data.network.GuestServiceApi;
import com.greensteps.mobile.data.model.GuestItineraryModels;
import com.greensteps.mobile.data.local.GuestItineraryPendingStore;
import com.greensteps.mobile.databinding.ActivityBookingCheckoutBinding;
import com.greensteps.mobile.util.FormatUtils;
import com.greensteps.mobile.util.NetworkMonitorReceiver;
import com.greensteps.mobile.util.NotificationHelper;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Locale;
import java.util.UUID;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class BookingCheckoutActivity extends AppCompatActivity {

    private ActivityBookingCheckoutBinding binding;
    private CatalogItem item;
    private SessionManager sessionManager;
    private int quoteVersion;
    private int voucherVersion;
    private Double quotedSubtotal;
    private double quotedTotal;
    private boolean sepayAvailable;
    private boolean submitting;
    private boolean needsCheck;
    private boolean checkingVoucher;
    private boolean quoting;

    private int guests = 1;
    private boolean itineraryCheckout,localItinerary,verifyingContact;
    private String originalLocalId;
    private com.greensteps.mobile.data.model.FullApiModels.SaveItineraryRequest localPlan;
    private double localEstimatedPartner;
    private boolean guestLocalItinerary,guestServiceCheckout,itineraryServiceBooking,accountServiceCheckout,pilotTourCheckout;
    private String checkoutOwnerId;
    private String serviceAuthorization(){return accountServiceCheckout?"Bearer "+sessionManager.getToken():null;}
    private String itineraryServiceTrip;
    private boolean dedicatedGuestCheckout(){return guestLocalItinerary||guestServiceCheckout;}
    private GuestItineraryModels.QuoteResponse guestQuote;
    private GuestItineraryPendingStore guestPendingStore;
    private GuestItineraryModels.Pending guestPending;
    private com.greensteps.mobile.data.model.GuestContact contact(){return new com.greensteps.mobile.data.model.GuestContact(binding.etGuestName.getText().toString(),binding.etGuestEmail.getText().toString(),binding.etGuestPhone.getText().toString());}
    private boolean validContact(){var c=contact();if(!c.validName()){binding.etGuestName.setError("Nhập họ và tên");binding.etGuestName.requestFocus();return false;}if(!c.validEmail()){binding.etGuestEmail.setError("Email không hợp lệ");binding.etGuestEmail.requestFocus();return false;}if(!c.validPhone()){binding.etGuestPhone.setError("Số điện thoại không hợp lệ");binding.etGuestPhone.requestFocus();return false;}return true;}
    private void prepareGuestFields(){
        boolean guest=dedicatedGuestCheckout()||!sessionManager.isLoggedIn();
        binding.guestPaymentHint.setVisibility(guest?View.VISIBLE:View.GONE);
        binding.voucherSection.setVisibility(guest?View.GONE:View.VISIBLE);
        binding.rbWallet.setVisibility(guest?View.GONE:View.VISIBLE);
        if(guest&&binding.rbWallet.isChecked())binding.rgPaymentMethod.check(R.id.rbSepay);
        if(!guest){if(binding.etGuestName.length()==0)binding.etGuestName.setText(sessionManager.getUserName());if(binding.etGuestEmail.length()==0)binding.etGuestEmail.setText(sessionManager.getUserEmail());}
        binding.guestCheckoutNote.setText(accountServiceCheckout?"Đơn sẽ được lưu trong tài khoản của bạn. Xem và thanh toán cọc qua SePay.":guestServiceCheckout?"\u0110\u1eb7t d\u1ecbch v\u1ee5 ri\u00eang v\u1edbi t\u01b0 c\u00e1ch kh\u00e1ch, kh\u00f4ng c\u1ea7n t\u1ea1o t\u00e0i kho\u1ea3n. Ch\u1ec9 thu khi m\u00e1y ch\u1ee7 x\u00e1c minh.":guestLocalItinerary?"Thanh to\u00e1n v\u1edbi t\u01b0 c\u00e1ch kh\u00e1ch. Ch\u1ec9 b\u00e1o gi\u00e1 d\u1ecbch v\u1ee5 \u0111\u1ed1i t\u00e1c c\u00f3 m\u00e3 danh m\u1ee5c. Kh\u00f4ng c\u1ea7n t\u00e0i kho\u1ea3n.":localItinerary?"Bản nháp trên máy. Để nhận báo giá chính thức, máy chủ yêu cầu xác minh email (không cần nhập mật khẩu).":guest?"Thanh toán với tư cách khách. Hãy nhập thông tin để nhận mã đơn và liên hệ.":"Thông tin nhận xác nhận đặt chỗ.");
    }
    private String selectedDate;
    private ServiceInfo.Room room;
    private int roomCount = 1;
    private Calendar checkOutSelection;
    private String selectedCheckOutDate;
    private final androidx.activity.result.ActivityResultLauncher<Intent> login =
            registerForActivityResult(new androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RESULT_OK && sessionManager != null && sessionManager.isLoggedIn()) refreshQuote();
            });
    private String appliedVoucherCode = null;
    private double voucherDiscount = 0;
    private String checkoutIdempotencyKey = UUID.randomUUID().toString();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityBookingCheckoutBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        com.greensteps.mobile.util.InsetsHelper.applyTopAndBottomInsets(binding.getRoot());

        sessionManager = new SessionManager(this);
        item = (CatalogItem) getIntent().getSerializableExtra("item");
        if (item == null) {
            finish();
            return;
        }

        itineraryCheckout = getIntent().getBooleanExtra("itinerary_checkout",false) && "itinerary".equals(item.type);
        originalLocalId=getIntent().getBooleanExtra("local_itinerary_checkout",false)?item.id:null;
        localItinerary=itineraryCheckout&&originalLocalId!=null;
        if(savedInstanceState!=null&&originalLocalId!=null){localItinerary=savedInstanceState.getBoolean("localItinerary",true);item.id=savedInstanceState.getString("checkoutTargetId",item.id);}
        if(localItinerary){localPlan=new com.greensteps.mobile.data.local.LocalTourDraftStore(this).load(originalLocalId);if(localPlan==null){finish();return;}}
        itineraryServiceBooking=getIntent().getBooleanExtra("itinerary_service_booking",false)&&!itineraryCheckout&&!item.isTour;
        itineraryServiceTrip=getIntent().getStringExtra("itinerary_service_trip");
        pilotTourCheckout=com.greensteps.mobile.BuildConfig.PILOT_CHECKOUT&&item.isTour&&!itineraryCheckout;
        boolean dedicatedItem=pilotTourCheckout||(!item.isTour&&(item.isLodging()||"attraction".equals(item.type)));
        accountServiceCheckout=com.greensteps.mobile.BuildConfig.PILOT_CHECKOUT&&sessionManager.isLoggedIn()&&!itineraryCheckout&&dedicatedItem;
        checkoutOwnerId=accountServiceCheckout?sessionManager.getUserId():null;
        guestServiceCheckout=!itineraryCheckout&&(!sessionManager.isLoggedIn()||accountServiceCheckout)&&dedicatedItem;
        if(itineraryServiceBooking&&!com.greensteps.mobile.data.model.ItineraryServiceLink.futureOrToday(getIntent().getStringExtra("initial_date"))){android.widget.Toast.makeText(this,"Ng\u00e0y d\u1ecbch v\u1ee5 kh\u00f4ng h\u1ee3p l\u1ec7. Ch\u1ecdn l\u1ea1i ng\u00e0y l\u1ecbch tr\u00ecnh.",android.widget.Toast.LENGTH_LONG).show();finish();return;}
        guestLocalItinerary=localItinerary&&!sessionManager.isLoggedIn();
        if(localItinerary){
            guestPendingStore=new GuestItineraryPendingStore(this,originalLocalId);
            guestPending=guestPendingStore.load();
            if(guestPending!=null||guestPendingStore.exists())guestLocalItinerary=true;
        }
        if(guestServiceCheckout){
            guestPendingStore=new GuestItineraryPendingStore(this,(accountServiceCheckout?"account:"+checkoutOwnerId+":":"")+(itineraryServiceBooking?"service:"+itineraryServiceTrip+":"+item.id+":"+getIntent().getStringExtra("initial_date"):"ordinary-service:"+item.id));
            guestPending=guestPendingStore.load();
        }
        prepareGuestFields();
        room = item.isLodging() ? item.roomById(getIntent().getStringExtra("room_id")) : null;
        if (item.isLodging() && (room == null || !room.bookable() || !item.canBook())) {
            android.widget.Toast.makeText(this,"Vui lòng chọn loại phòng đã xác nhận trên trang chi tiết.",android.widget.Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        Calendar cal = Calendar.getInstance();
        if (savedInstanceState == null) {
            cal.add(Calendar.DAY_OF_MONTH, 2);
            if (itineraryCheckout||itineraryServiceBooking) {
                guests=Math.max(1,Math.min(20,getIntent().getIntExtra("initial_guests",1)));
                try {
                    SimpleDateFormat iso=new SimpleDateFormat("yyyy-MM-dd",Locale.US);iso.setLenient(false);
                    String date=getIntent().getStringExtra("initial_date");
                    if(date!=null && date.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}")) {
                        java.util.Date value=iso.parse(date);
                        if(value!=null && iso.format(value).compareTo(iso.format(new java.util.Date()))>=0) cal.setTime(value);
                    }
                } catch(Exception ignored) {}
            }
        } else {
            cal.setTimeInMillis(savedInstanceState.getLong("date", cal.getTimeInMillis()));
            guests = savedInstanceState.getInt("guests", 1);
            roomCount = Math.max(1, savedInstanceState.getInt("roomCount", 1));
            needsCheck = savedInstanceState.getBoolean("needsCheck");
            checkoutIdempotencyKey = savedInstanceState.getString("bookingKey", checkoutIdempotencyKey);
        }
        if(dedicatedGuestCheckout()&&guestPendingStore!=null&&(guestPending!=null||guestPendingStore.exists())){
            needsCheck=true;
            if(guestPending!=null){
                guests=Math.max(1,Math.min(20,guestPending.guests));
                try{java.util.Date date=new SimpleDateFormat("yyyy-MM-dd",Locale.US).parse(guestPending.bookDate);if(date!=null)cal.setTime(date);}catch(Exception ignored){}
                binding.etGuestName.setText(guestPending.name);binding.etGuestEmail.setText(guestPending.email);binding.etGuestPhone.setText(guestPending.phone);
            }
        }
        if(pilotTourCheckout&&guestPending==null){
            var dates=com.greensteps.mobile.domain.TourDepartureDates.upcoming(item.pilotDepartures);
            if(dates.isEmpty()){android.widget.Toast.makeText(this,"Chưa có ngày khởi hành được xác nhận. Vui lòng quay lại chi tiết tour.",android.widget.Toast.LENGTH_LONG).show();finish();return;}
            String chosen=new SimpleDateFormat("yyyy-MM-dd",Locale.US).format(cal.getTime());
            if(!dates.contains(chosen)){
                try{cal.setTime(new SimpleDateFormat("yyyy-MM-dd",Locale.US).parse(dates.get(0)));}catch(Exception ignored){}
            }
            binding.bookingDateLabel.setText("Ngày khởi hành");
        }
        dateSelection = cal;
        selectedDate = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.getTime());
        if(itineraryServiceBooking&&!getIntent().getStringExtra("initial_date").equals(selectedDate)){android.widget.Toast.makeText(this,"Ng\u00e0y d\u1ecbch v\u1ee5 \u0111\u00e3 thay \u0111\u1ed5i. Quay l\u1ea1i l\u1ecbch tr\u00ecnh.",android.widget.Toast.LENGTH_LONG).show();finish();return;}
        if (room != null) {
            roomCount = Math.min(room.available(),roomCount);
            guests = Math.max(1,Math.min(guests,maxGuests()));
            checkOutSelection = (Calendar)cal.clone();
            checkOutSelection.add(Calendar.DAY_OF_MONTH,1);
            if (savedInstanceState != null) checkOutSelection.setTimeInMillis(
                    savedInstanceState.getLong("checkOut",checkOutSelection.getTimeInMillis()));
            normalizeStayDates();
            binding.lodgingFields.setVisibility(View.VISIBLE);
            binding.bookingDateLabel.setText("Ngày nhận phòng");
            binding.btnPickCheckOut.setOnClickListener(v -> showCheckOutPicker());
            binding.btnRoomMinus.setOnClickListener(v -> {
                if (roomCount > 1 && guests <= room.maxGuests(roomCount-1)) { roomCount--; refreshQuote(); }
            });
            binding.btnRoomPlus.setOnClickListener(v -> {
                if (roomCount < room.available()) { roomCount++; refreshQuote(); }
            });
        }

        binding.btnBack.setOnClickListener(v -> finish());
        binding.tvCheckoutItemTitle.setText(item.getDisplayTitle());
        binding.tvCheckoutUnitPrice.setText(itineraryCheckout ? "Báo giá xác nhận từ GreenSteps" : room == null
                ? (item.getPriceValue()>0 ? FormatUtils.money(item.getPriceValue()) + " / khách (giá tham khảo)" : "Giá theo báo giá")
                : FormatUtils.safeText(room.name,"Phòng đã chọn") + " · " + (room.nightlyPrice()!=null && room.nightlyPrice()>0
                ? FormatUtils.money(room.nightlyPrice()) + " / phòng / đêm" : "Giá theo báo giá"));
        binding.btnPickDate.setText(new SimpleDateFormat("dd/MM/yyyy", Locale.US).format(cal.getTime()));
        updateTotal();

        binding.btnPickDate.setOnClickListener(v -> showDatePicker(cal));
        binding.btnGuestMinus.setOnClickListener(v -> {
            if (guests > 1) {
                guests--;
                refreshQuote();
            }
        });
        binding.btnGuestPlus.setOnClickListener(v -> {
            if (guests < maxGuests()) {
                guests++;
                refreshQuote();
            }
        });

        binding.tvCheckoutError.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        if(com.greensteps.mobile.BuildConfig.PILOT_CHECKOUT&&guestServiceCheckout){
            var add=new com.google.android.material.button.MaterialButton(this);add.setText("Thêm vào đặt gộp");
            var parent=(android.widget.LinearLayout)binding.btnConfirmCheckout.getParent();parent.addView(add,parent.indexOfChild(binding.btnConfirmCheckout));
            add.setOnClickListener(v->{if(submitting||needsCheck||guestQuote==null||!guestQuote.checkoutEnabled||selectedDate==null){showError("Xác nhận báo giá dịch vụ trước khi thêm.");return;}
                var line=com.greensteps.mobile.data.network.BundlePilotApi.Line.service(pilotTourCheckout?"tour":"service",item.id,selectedDate,guests,room==null?null:room.id,room==null?null:roomCount,room==null?null:selectedCheckOutDate);
                var cart=new com.greensteps.mobile.data.local.BundleCartStore(this,com.greensteps.mobile.data.local.BundleCartStore.scope(sessionManager));
                if(!cart.add(new com.greensteps.mobile.data.local.BundleCartStore.Entry(line,item.getDisplayTitle()))){showError("Giỏ đang có yêu cầu chờ kiểm tra hoặc đã đủ 12 dịch vụ.");return;}
                ToastCompatBundle();
            });
        }
        binding.btnConfirmCheckout.setOnClickListener(v -> {
            if (needsCheck) {
            if(dedicatedGuestCheckout()){binding.etGuestName.setEnabled(false);binding.etGuestEmail.setEnabled(false);binding.etGuestPhone.setEnabled(false);}
                if(dedicatedGuestCheckout()){retryGuestOrder();return;}
                if(sessionManager.isLoggedIn())startActivity(new Intent(this, MyBookingsActivity.class));
                else showError("Chưa xác nhận được đơn. Kiểm tra email hoặc mục Cá nhân trước khi tạo đơn khác.");
            } else if(dedicatedGuestCheckout()){
                if(quotedSubtotal==null||guestQuote==null||!guestQuote.checkoutEnabled)refreshQuote();else submitBooking();
            } else if(localItinerary){
                if(!validContact())return;
                if(sessionManager.isLoggedIn())syncLocalForQuote();else verifyContactThen(this::syncLocalForQuote);
            } else if (quotedSubtotal == null) {
                refreshQuote();
            } else submitBooking();
        });
        if (needsCheck) checkOrder();
        var couponPicker = registerForActivityResult(new androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult(), result -> {
            if (result.getResultCode() != RESULT_OK || result.getData() == null) return;
            String code = result.getData().getStringExtra("voucherCode");
            if (code == null || code.isEmpty()) return;
            binding.etVoucherCode.setText(code);
            applyVoucher();
        });
        binding.chooseCoupon.setOnClickListener(v -> couponPicker.launch(
                new android.content.Intent(this, VouchersActivity.class).putExtra("selectVoucher", true)));
        binding.btnApplyVoucher.setOnClickListener(v -> applyVoucher());

        binding.etVoucherCode.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void afterTextChanged(android.text.Editable s) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                resetVoucher();
                updateTotal();
            }
        });
        refreshQuote();
        binding.rgPaymentMethod.setOnCheckedChangeListener((group, checked) -> {
            if (!submitting && checked != View.NO_ID) refreshQuote();
        });
        fetchSepayConfig();
    }

    private Calendar dateSelection;

    @Override protected void onSaveInstanceState(@NonNull Bundle state) {
        super.onSaveInstanceState(state);
        if (dateSelection != null) state.putLong("date", dateSelection.getTimeInMillis());
        if (checkOutSelection != null) state.putLong("checkOut", checkOutSelection.getTimeInMillis());
        state.putInt("roomCount",roomCount);
        state.putInt("guests", guests);
        state.putBoolean("needsCheck", needsCheck || submitting);
        state.putString("bookingKey", checkoutIdempotencyKey);
        state.putBoolean("localItinerary",localItinerary);state.putString("checkoutTargetId",item.id);
    }

    private void ToastCompatBundle(){new com.google.android.material.dialog.MaterialAlertDialogBuilder(this).setTitle("Đã thêm vào đặt gộp").setMessage("Tiếp tục chọn dịch vụ khác hoặc mở giỏ để kiểm tra tổng cọc. Chưa giữ chỗ hoặc thu tiền.").setNegativeButton("Tiếp tục",null).setPositiveButton("Xem giỏ",(d,w)->startActivity(new Intent(this,BundleCartActivity.class))).show();}
    private void resetVoucher() {
        voucherVersion++;
        checkingVoucher = false;
        voucherDiscount = 0;
        appliedVoucherCode = null;
        binding.tvVoucherStatus.setVisibility(View.GONE);
    }

    private void refreshQuote() {
        if (needsCheck || submitting || verifyingContact) return;
        if(guestServiceCheckout){refreshGuestServiceQuote();return;}
        if(guestLocalItinerary){refreshGuestQuote();return;}
        if(localItinerary){
            java.util.List<com.greensteps.mobile.data.model.ItineraryCostPreview.Line> lines=new java.util.ArrayList<>();
            if(localPlan.daysData!=null)for(var day:localPlan.daysData)if(day!=null)for(var a:day){com.google.gson.JsonObject j=new Gson().toJsonTree(a).getAsJsonObject();double cost=0;try{if(j.has("cost"))cost=j.get("cost").getAsDouble();}catch(Exception ignored){}lines.add(com.greensteps.mobile.data.model.ItineraryCostPreview.from("",cost,j));}
            localEstimatedPartner=com.greensteps.mobile.data.model.ItineraryCostPreview.calculate(lines,guests).partnerCost();
            quotedSubtotal=null;quoting=false;updateTotal();return;
        }
        binding.tvCheckoutError.setVisibility(View.GONE);
        int version = ++quoteVersion;
        quotedSubtotal = null;
        resetVoucher();
        if (room != null && !room.validSelection(roomCount, guests)) {
            quoting = false;
            updateTotal();
            binding.tvCheckoutError.setText("Số phòng hoặc số khách vượt quá sức chứa đã công bố.");
            binding.tvCheckoutError.setVisibility(View.VISIBLE);
            return;
        }
        if (room != null) normalizeStayDates();
        quoting = true;
        updateTotal();
        String type = itineraryCheckout ? "itinerary" : item.isTour ? "tour" : "service";
        com.greensteps.mobile.data.model.FullApiModels.QuoteRequest request =
                new com.greensteps.mobile.data.model.FullApiModels.QuoteRequest(type, item.id, selectedDate, guests);
        request.paymentMethod = binding.rbWallet.isChecked() ? "wallet" : "sepay";
        request.flashSaleId = item.flashSaleId();
        if (room != null) {
            request.roomId = room.id;
            request.roomCount = roomCount;
            request.checkOutDate = selectedCheckOutDate;
        }
        ApiClient.get(this).quoteBooking(request)
                .enqueue(new Callback<>() {
                    @Override
                    public void onResponse(@NonNull Call<com.greensteps.mobile.data.model.FullApiModels.QuoteResponse> call,
                                           @NonNull Response<com.greensteps.mobile.data.model.FullApiModels.QuoteResponse> response) {
                        if (version != quoteVersion || isDestroyed()) return;
                        quoting = false;
                        if (response.isSuccessful() && response.body() != null && response.body().success) {
                            com.greensteps.mobile.data.model.FullApiModels.Pricing amounts = response.body().amounts();
                            quotedSubtotal = amounts.payable();
                            if (quotedSubtotal != null) quotedTotal = amounts.total;
                        }
                        if (quotedSubtotal == null) {
                            binding.tvCheckoutError.setText(extractError(response, "Chưa xác nhận được giá hoặc tình trạng còn chỗ. Vui lòng thử lại."));
                            binding.tvCheckoutError.setVisibility(View.VISIBLE);
                        }
                        updateTotal();
                    }

                    @Override
                    public void onFailure(@NonNull Call<com.greensteps.mobile.data.model.FullApiModels.QuoteResponse> call, @NonNull Throwable t) {
                        if (version != quoteVersion || isDestroyed()) return;
                        quoting = false;
                        binding.tvCheckoutError.setText("Không kết nối được máy chủ báo giá. Vui lòng thử lại.");
                        binding.tvCheckoutError.setVisibility(View.VISIBLE);
                        updateTotal();
                    }
                });

    }

    private void fetchSepayConfig() {
        ApiClient.get(this).getSepayConfig().enqueue(new Callback<>() {
            @Override
            public void onResponse(@NonNull Call<com.greensteps.mobile.data.model.FullApiModels.SepayConfigResponse> call,
                                   @NonNull Response<com.greensteps.mobile.data.model.FullApiModels.SepayConfigResponse> response) {
                if (response.isSuccessful() && response.body() != null && response.body().configured) {
                    binding.rbSepay.setText("SePay VietQR");
                    sepayAvailable = true;
                    updateTotal();
                } else {
                    sepayAvailable = false;
                    binding.rbSepay.setText("SePay VietQR (đang bảo trì)");
                    if (binding.rbSepay.isChecked()) binding.rgPaymentMethod.clearCheck();
                    updateTotal();
                }
            }

            @Override
            public void onFailure(@NonNull Call<com.greensteps.mobile.data.model.FullApiModels.SepayConfigResponse> call, @NonNull Throwable t) {
                if (isDestroyed()) return;
                binding.rbSepay.setText("Chưa kết nối được SePay");
                if (binding.rbSepay.isChecked()) binding.rgPaymentMethod.clearCheck();
                com.google.android.material.snackbar.Snackbar.make(binding.getRoot(),"Không kiểm tra được SePay.",
                        com.google.android.material.snackbar.Snackbar.LENGTH_LONG).setAction("Thử lại",v -> fetchSepayConfig()).show();
            }
        });

    }

    private void applyVoucher() {
        String code = binding.etVoucherCode.getText() == null ? "" : binding.etVoucherCode.getText().toString().trim();
        if (code.isEmpty()) { binding.etVoucherCode.setError("Nhập hoặc chọn mã giảm giá."); return; }
        double subtotal = subtotal();
        int version = ++voucherVersion;
        checkingVoucher = true;
        updateTotal();
        ApiClient.get(this).validateVoucher(new com.greensteps.mobile.data.model.CustomerModels.ValidateVoucherRequest(code, subtotal))
                .enqueue(new Callback<>() {
                    @Override
                    public void onResponse(@NonNull Call<com.greensteps.mobile.data.model.CustomerModels.ValidateVoucherResponse> call,
                                           @NonNull Response<com.greensteps.mobile.data.model.CustomerModels.ValidateVoucherResponse> response) {
                        if (version != voucherVersion || isDestroyed()) return;
                        checkingVoucher = false;
                        if (response.isSuccessful() && response.body() != null && (response.body().valid || response.body().success)) {
                            appliedVoucherCode = code;
                            voucherDiscount = response.body().estimate(subtotal);
                            binding.tvVoucherStatus.setText("Mã " + code + (voucherDiscount > 0 ? " · Tạm giảm " + FormatUtils.formatVnd(voucherDiscount) : " · Kiểm tra điều kiện khi đặt"));
                            binding.tvVoucherStatus.setVisibility(View.VISIBLE);
                            updateTotal();
                        } else {
                            appliedVoucherCode = null;
                            voucherDiscount = 0;
                            binding.tvVoucherStatus.setText(extractError(response, "Mã ưu đãi không hợp lệ."));
                            binding.tvVoucherStatus.setVisibility(View.VISIBLE);
                            updateTotal();
                        }
                    }

                    @Override
                    public void onFailure(@NonNull Call<com.greensteps.mobile.data.model.CustomerModels.ValidateVoucherResponse> call, @NonNull Throwable t) {
                        if (version != voucherVersion || isDestroyed()) return;
                        checkingVoucher = false;
                        binding.tvVoucherStatus.setText("Chưa kiểm tra được mã. Thử lại khi có mạng.");
                        binding.tvVoucherStatus.setVisibility(View.VISIBLE);
                        updateTotal();
                    }
                });
    }

    private void showDatePicker(Calendar cal) {
        if(pilotTourCheckout){
            var dates=com.greensteps.mobile.domain.TourDepartureDates.upcoming(item.pilotDepartures);
            if(dates.isEmpty()){showError("Tour chưa có ngày khởi hành được xác nhận.");return;}
            String[] labels=dates.stream().map(d->d.substring(8)+"/"+d.substring(5,7)+"/"+d.substring(0,4)).toArray(String[]::new);
            new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                .setTitle("Chọn ngày khởi hành")
                .setItems(labels,(dialog,index)->{selectedDate=dates.get(index);try{cal.setTime(new SimpleDateFormat("yyyy-MM-dd",Locale.US).parse(selectedDate));}catch(Exception ignored){}binding.btnPickDate.setText(labels[index]);refreshQuote();})
                .setNegativeButton("Quay lại",null).show();
            return;
        }
        DatePickerDialog dialog = new DatePickerDialog(this, (view, y, m, d) -> {
            cal.set(y, m, d);
            selectedDate = String.format(Locale.US, "%04d-%02d-%02d", y, m + 1, d);
            binding.btnPickDate.setText(new SimpleDateFormat("dd/MM/yyyy", Locale.US).format(cal.getTime()));
            if (room != null) normalizeStayDates();
            refreshQuote();
        }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH));
        dialog.getDatePicker().setMinDate(System.currentTimeMillis());
        dialog.show();
    }

    private void normalizeStayDates() {
        if (checkOutSelection == null || dateSelection == null) return;
        String checkOut = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(checkOutSelection.getTime());
        if (checkOut.compareTo(selectedDate) <= 0) {
            checkOutSelection = (Calendar)dateSelection.clone();
            checkOutSelection.add(Calendar.DAY_OF_MONTH,1);
        }
        selectedCheckOutDate = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(checkOutSelection.getTime());
        binding.btnPickCheckOut.setText(new SimpleDateFormat("dd/MM/yyyy", Locale.US).format(checkOutSelection.getTime()));
        binding.tvStayNights.setText(stayNights() + " đêm · " + room.capacity() + " khách/phòng");
    }

    private long stayNights() {
        try {
            SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd",Locale.US);
            f.setTimeZone(java.util.TimeZone.getTimeZone("UTC"));
            f.setLenient(false);
            return Math.max(1,(f.parse(selectedCheckOutDate).getTime()-f.parse(selectedDate).getTime())/86400000L);
        } catch (Exception error) { return 1; }
    }

    private void showCheckOutPicker() {
        normalizeStayDates();
        Calendar min = (Calendar)dateSelection.clone();
        min.add(Calendar.DAY_OF_MONTH,1);
        DatePickerDialog dialog = new DatePickerDialog(this,(view,y,m,d) -> {
            checkOutSelection.set(y,m,d);
            normalizeStayDates();
            refreshQuote();
        },checkOutSelection.get(Calendar.YEAR),checkOutSelection.get(Calendar.MONTH),checkOutSelection.get(Calendar.DAY_OF_MONTH));
        dialog.getDatePicker().setMinDate(min.getTimeInMillis());
        dialog.show();
    }

    private int maxGuests() { return room == null ? 20 : room.maxGuests(roomCount); }

    private double subtotal() {
        return quotedSubtotal == null ? (room == null && !itineraryCheckout ? item.getPriceValue() * guests : 0) : quotedSubtotal;
    }

    private void updateTotal() {
        if (needsCheck) {
            if(dedicatedGuestCheckout()){binding.etGuestName.setEnabled(false);binding.etGuestEmail.setEnabled(false);binding.etGuestPhone.setEnabled(false);}
            for (View control : new View[]{binding.btnGuestMinus, binding.btnGuestPlus, binding.btnPickDate,
                    binding.btnPickCheckOut, binding.btnRoomMinus,binding.btnRoomPlus, binding.etVoucherCode, binding.chooseCoupon, binding.rbWallet, binding.rbSepay, binding.btnApplyVoucher})
                control.setEnabled(false);
            binding.btnConfirmCheckout.setEnabled(true);
            binding.btnConfirmCheckout.setText(dedicatedGuestCheckout()&&guestPending!=null&&guestPending.complete()?"M\u1edf \u0111\u01a1n \u0111\u00e3 t\u1ea1o":dedicatedGuestCheckout()?"Ki\u1ec3m tra / th\u1eed l\u1ea1i \u0111\u00fang \u0111\u01a1n":getString(R.string.checkout_verify));
            binding.tvGuestCount.setText(guests + " khách");
            binding.totalLabel.setText(R.string.order_status);
            binding.tvCheckoutTotal.setText(R.string.order_unverified);
            binding.quoteSummary.setVisibility(View.GONE);binding.checkoutBottomBreakdown.setVisibility(View.GONE);
            return;
        }
        binding.etGuestName.setEnabled(!submitting&&!verifyingContact);binding.etGuestEmail.setEnabled(!submitting&&!verifyingContact);binding.etGuestPhone.setEnabled(!submitting&&!verifyingContact);
        binding.btnGuestMinus.setEnabled(!submitting && guests > 1);
        binding.btnGuestPlus.setEnabled(!submitting && guests < maxGuests());
        binding.btnPickDate.setEnabled(!submitting&&!itineraryServiceBooking);
        if (room != null) {
            binding.btnPickCheckOut.setEnabled(!submitting);
            binding.btnRoomMinus.setEnabled(!submitting && roomCount > 1 && guests <= room.maxGuests(roomCount-1));
            binding.btnRoomPlus.setEnabled(!submitting && roomCount < room.available());
            binding.tvRoomCount.setText(roomCount + " phòng");
        }
        binding.etVoucherCode.setEnabled(sessionManager.isLoggedIn()&&!submitting);
        binding.chooseCoupon.setEnabled(sessionManager.isLoggedIn() && quotedSubtotal != null && !submitting && !quoting && !checkingVoucher);
        binding.rbWallet.setEnabled(sessionManager.isLoggedIn()&&!submitting);
        binding.rbSepay.setEnabled(!submitting && sepayAvailable);
        binding.btnApplyVoucher.setEnabled(sessionManager.isLoggedIn()&&quotedSubtotal != null && !submitting && !checkingVoucher && !quoting);
        binding.btnConfirmCheckout.setEnabled(!submitting && !checkingVoucher && !quoting && !verifyingContact && (!localItinerary||guestLocalItinerary||localEstimatedPartner>0));
        binding.btnConfirmCheckout.setText(submitting ? R.string.checkout_pending : quoting ? R.string.quote_loading
                : checkingVoucher ? R.string.coupon_loading : quotedSubtotal == null ? R.string.quote_retry : R.string.review_booking);
        boolean hasQuote = quotedSubtotal != null;
        if(localItinerary&&!guestLocalItinerary){binding.btnConfirmCheckout.setText(verifyingContact?"Đang xác minh…":localEstimatedPartner<=0?"Không có dịch vụ đối tác cần cọc":sessionManager.isLoggedIn()?"Lấy báo giá chính thức":"Xác minh email và xem báo giá");}
        else if(hasQuote&&!sessionManager.isLoggedIn()&&!submitting&&!quoting&&!checkingVoucher)binding.btnConfirmCheckout.setText("Tiếp tục thanh toán");
        if(dedicatedGuestCheckout()&&hasQuote&&guestQuote!=null&&!guestQuote.checkoutEnabled)binding.btnConfirmCheckout.setText("Ki\u1ec3m tra thanh to\u00e1n l\u1ea1i");
        CheckoutAmounts amounts = hasQuote ? new CheckoutAmounts(quotedTotal,quotedSubtotal,voucherDiscount) : null;
        boolean partial = hasQuote && amounts.partial();
        boolean estimated = hasQuote && appliedVoucherCode != null;
        binding.checkoutBottomBreakdown.setVisibility(hasQuote ? View.VISIBLE : View.GONE);
        binding.quoteSummary.setVisibility(hasQuote ? View.VISIBLE : View.GONE);
        if (hasQuote) {
            binding.checkoutBottomBreakdown.setText("Tổng " + FormatUtils.money(amounts.total()) + " · Còn "
                    + FormatUtils.money(amounts.later()) + (estimated ? " (dự kiến)" : ""));
            binding.quoteSummary.setText("Tổng giá đơn: " + FormatUtils.money(amounts.total())
                    + (room == null ? "" : "\n" + roomCount + " phòng × " + stayNights() + " đêm")
                    + (estimated ? "\nCọc/trả ngay trước mã: " + FormatUtils.money(amounts.dueBeforeVoucher())
                                      + "\nTạm giảm khi trả trước: " + FormatUtils.money(amounts.discount()) : "")
                    + "\n" + (partial ? "Cọc hôm nay: " : "Trả ngay: ") + FormatUtils.money(amounts.due())
                    + "\nCòn lại: " + FormatUtils.money(amounts.later())
                    + (estimated ? "\nSố tiền sau mã sẽ được xác nhận khi tạo đơn." : ""));
        }
        binding.totalLabel.setText(localItinerary&&!guestLocalItinerary?"Cọc dự kiến (chưa báo giá)":quoting ? "Đang tính giá…" : !hasQuote ? "Chờ báo giá"
                : estimated ? "Trả ngay (dự kiến)" : partial ? "Cọc hôm nay" : "Tổng thanh toán");
        binding.tvGuestCount.setText(guests + " khách");
        String displayedTotal = localItinerary&&!guestLocalItinerary ? FormatUtils.money(Math.round(localEstimatedPartner*.30))
                : !hasQuote ? "Chưa có báo giá" : FormatUtils.money(amounts.due());
        if (!displayedTotal.contentEquals(binding.tvCheckoutTotal.getText())) {
            binding.tvCheckoutTotal.setText(displayedTotal);
            Motion.rise(binding.tvCheckoutTotal);
        }
    }

    private void submitBooking() {
        binding.tvCheckoutError.setVisibility(View.GONE);
        if (!NetworkMonitorReceiver.isConnected(this)) {
            showError("Không có kết nối mạng. Vui lòng bật 4G hoặc Wi-Fi trước khi đặt chỗ.");
            return;
        }

        if (!validContact()) return;
        if(dedicatedGuestCheckout()&&(guestQuote==null||!guestQuote.checkoutEnabled)){showError("Ch\u01b0a h\u1ed7 tr\u1ee3 thanh to\u00e1n l\u1ecbch tr\u00ecnh n\u00e0y. B\u1ea3n b\u00e1o gi\u00e1 v\u1eabn c\u00f2n.");return;}
        if(!sessionManager.isLoggedIn()&&binding.rbWallet.isChecked()){showError("Ví cá nhân cần tài khoản. Vui lòng chọn SePay VietQR.");return;}
        if (room != null && !room.validSelection(roomCount, guests)) {
            showError("Số phòng hoặc số khách vượt quá sức chứa.");
            return;
        }
        int selected = binding.rgPaymentMethod.getCheckedRadioButtonId();
        if (selected != R.id.rbWallet && (selected != R.id.rbSepay || !sepayAvailable)) {
            showError("Chọn phương thức thanh toán khả dụng.");
            return;
        }
        if (quotedSubtotal == null) {
            showError("Chưa có báo giá. Đang tải lại báo giá.");
            refreshQuote();
            return;
        }
        String typedCode = binding.etVoucherCode.getText().toString().trim();
        if (!typedCode.isEmpty() && !typedCode.equals(appliedVoucherCode)) {
            binding.etVoucherCode.setError("Áp dụng mã hoặc xóa mã trước khi đặt.");
            binding.etVoucherCode.requestFocus();
            return;
        }
        if (submitting || needsCheck || quoting || checkingVoucher) return;
        if(sessionManager.getPendingBookingId()!=null&&!sessionManager.getPendingBookingId().isBlank()){
            new com.google.android.material.dialog.MaterialAlertDialogBuilder(this).setTitle("Còn đơn đang chờ thanh toán")
                .setMessage("Kiểm tra đơn trước khi tạo đơn mới, tránh thanh toán trùng.")
                .setNegativeButton("Quay lại",null).setPositiveButton("Kiểm tra",(d,w)->{Intent i=new Intent(this,SepayPaymentActivity.class);i.putExtra("bookingId",sessionManager.getPendingBookingId());i.putExtra("capability",sessionManager.getPendingCapability());startActivity(i);}).show();return;
        }
        boolean wallet = selected == R.id.rbWallet;
        CheckoutAmounts amounts = new CheckoutAmounts(quotedTotal,quotedSubtotal,voucherDiscount);
        double due = amounts.due(), later = amounts.later();
        String summary = item.getDisplayTitle() + "\n" + binding.btnPickDate.getText() + " · " + guests + " khách"
                + (room == null ? "" : "\n" + FormatUtils.safeText(room.name,"Phòng đã chọn") + " · " + roomCount
                        + " phòng · " + stayNights() + " đêm\nNgày trả phòng: " + binding.btnPickCheckOut.getText())
                + "\n\n" + (wallet ? "Ví GreenSteps" : "Chuyển khoản SePay")
                + "\nTổng giá đơn: " + FormatUtils.money(amounts.total())
                + (appliedVoucherCode == null ? "" : "\nMã " + appliedVoucherCode + "  −" + FormatUtils.money(amounts.discount()) + " (dự kiến)")
                + "\nTrả ngay: " + FormatUtils.money(due)
                + "\nCòn lại: " + FormatUtils.money(later)
                + (appliedVoucherCode == null ? "" : "\nSố tiền sau mã sẽ được xác nhận khi tạo đơn.");
        if(dedicatedGuestCheckout())summary += guestQuoteSummary();
        int version = quoteVersion;
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                .setTitle("Xác nhận đặt chỗ")
                .setMessage(summary)
                .setNegativeButton("Chỉnh sửa", null)
                .setPositiveButton(wallet ? "Đặt và trả bằng ví" : "Đặt và mở QR", (d, which) -> {
                    if (version == quoteVersion && !submitting && !needsCheck
                            && selected == binding.rgPaymentMethod.getCheckedRadioButtonId()) createOrder();
                }).show();
    }

    private void checkOrder() {
        submitting = false;
        needsCheck = true;
        updateTotal();
        showError("Chưa nhận được kết quả. Kiểm tra danh sách đơn trước khi đặt lại.");
    }

    private void createOrder() {
        if(dedicatedGuestCheckout()){createGuestOrder(false);return;}
        submitting = true;
        updateTotal();
        String paymentMethod = binding.rgPaymentMethod.getCheckedRadioButtonId() == R.id.rbWallet ? "wallet" : "sepay";
        String type = itineraryCheckout ? "itinerary" : item.isTour ? "tour" : "service";

        BookingModels.CreateBookingRequest req = new BookingModels.CreateBookingRequest(
                type,
                item.id,
                selectedDate,
                guests,
                paymentMethod,
                contact().name(),
                contact().phone(),
                contact().email()
        );
        req.voucherCode = appliedVoucherCode;
        req.flashSaleId = item.flashSaleId();
        if (room != null) {
            req.roomId = room.id;
            req.roomCount = roomCount;
            req.checkOutDate = selectedCheckOutDate;
        }

        ApiClient.get(this).createBooking(checkoutIdempotencyKey, req)
                .enqueue(new Callback<>() {
                    @Override
                    public void onResponse(@NonNull Call<BookingModels.CreateBookingResponse> call,
                                           @NonNull Response<BookingModels.CreateBookingResponse> response) {
                        if (isDestroyed() || isFinishing()) return;
                        if (response.code() >= 500 || response.code() == 408 || (response.isSuccessful()
                                && (response.body() == null || (response.body().success
                                && android.text.TextUtils.isEmpty(response.body().bookingId))))) {
                            checkOrder();
                            return;
                        }
                        if (response.isSuccessful() && response.body() != null && response.body().success) {
                            BookingModels.CreateBookingResponse res = response.body();
                            rememberItineraryOrder(res.bookingId);
                            if ("sepay".equals(paymentMethod)) {
                                sessionManager.savePendingPayment(res.bookingId, res.sepayPaymentCapability);
                                if(!sessionManager.isLoggedIn())new com.greensteps.mobile.data.local.GuestReceiptStore(BookingCheckoutActivity.this)
                                        .remember(res.bookingId,res.sepayPaymentCapability,item.getDisplayTitle(),selectedDate,
                                                res.payment==null?null:res.payment.amount,"Chưa xác nhận thanh toán",res.guestManagementCapability);
                                Intent pay = new Intent(BookingCheckoutActivity.this, SepayPaymentActivity.class);
                                pay.putExtra("bookingId", res.bookingId);
                                pay.putExtra("capability", res.sepayPaymentCapability);
                                pay.putExtra("guest_checkout",!sessionManager.isLoggedIn());
                                startActivity(pay);
                                finish();
                            } else {
                                NotificationHelper.showBookingNotification(
                                        BookingCheckoutActivity.this,
                                        "Đặt chỗ thành công",
                                        "Đơn " + res.bookingId + " đã được thanh toán qua Ví GreenSteps."
                                );
                                Intent result = new Intent(BookingCheckoutActivity.this, BookingResultActivity.class);
                                result.putExtra("bookingId", res.bookingId);
                                result.putExtra("status", "SUCCESS");
                                startActivity(result);
                                finish();
                            }
                        } else {
                            submitting=false;updateTotal();
                            if(response.code()==401&&!sessionManager.isLoggedIn()){
                                showError("D\u1ecbch v\u1ee5 n\u00e0y ch\u01b0a h\u1ed7 tr\u1ee3 thanh to\u00e1n kh\u00e1ch. Vui l\u00f2ng ch\u1ecdn d\u1ecbch v\u1ee5 kh\u00e1c ho\u1eb7c \u0111\u0103ng nh\u1eadp ch\u1ee7 \u0111\u1ed9ng.");return;
                            }
                            showError(extractError(response, "Không thể tạo đơn đặt chỗ."));
                        }
                    }

                    @Override
                    public void onFailure(@NonNull Call<BookingModels.CreateBookingResponse> call, @NonNull Throwable t) {
                        if (!isDestroyed() && !isFinishing()) checkOrder();
                    }
                });
    }

    private void rememberItineraryOrder(String bookingId){
        if(itineraryServiceBooking&&itineraryServiceTrip!=null)
            new com.greensteps.mobile.data.local.ItineraryServiceOrderStore(this)
                    .remember(itineraryServiceTrip,item.id,selectedDate,bookingId);
    }

    private void refreshGuestServiceQuote(){
        int version=++quoteVersion;guestQuote=null;quotedSubtotal=null;quotedTotal=0;resetVoucher();
        binding.tvCheckoutError.setVisibility(View.GONE);quoting=true;updateTotal();
        if(room!=null)normalizeStayDates();
        GuestItineraryModels.ServiceQuoteRequest request=new GuestItineraryModels.ServiceQuoteRequest(item.id,selectedDate,guests,
            room==null?null:room.id,room==null?null:roomCount,room==null?null:selectedCheckOutDate,pilotTourCheckout?"tour":null);
        GuestServiceApi.get().quote(serviceAuthorization(),request).enqueue(new Callback<>(){
            public void onResponse(Call<GuestItineraryModels.QuoteResponse> c,Response<GuestItineraryModels.QuoteResponse> r){
                if(version!=quoteVersion||isDestroyed()||isFinishing())return;
                quoting=false;var value=r.body();
                if(r.isSuccessful()&&value!=null&&value.success&&value.quoteToken!=null&&!value.quoteToken.isBlank()
                        &&value.pricing!=null&&value.pricing.payable()!=null&&value.pricing.payable()>0
                        &&value.pricing.partnerLines!=null&&!value.pricing.partnerLines.isEmpty()){
                    guestQuote=value;quotedSubtotal=value.pricing.payable();quotedTotal=value.pricing.total;
                }
                updateTotal();
                if(guestQuote==null)showError(extractError(r,r.code()==404?"M\u00e1y ch\u1ee7 ch\u01b0a h\u1ed7 tr\u1ee3 \u0111\u1eb7t ri\u00eang d\u00e0nh cho kh\u00e1ch. Ch\u01b0a t\u1ea1o \u0111\u01a1n.":"Ch\u01b0a x\u00e1c minh \u0111\u01b0\u1ee3c gi\u00e1 v\u00e0 ch\u1ed7."));
                else if(!guestQuote.checkoutEnabled)showError("D\u1ecbch v\u1ee5 ch\u01b0a \u0111\u01b0\u1ee3c m\u1edf thanh to\u00e1n th\u00ed \u0111i\u1ec3m. B\u1ea3n b\u00e1o gi\u00e1 v\u1eabn c\u00f2n; ch\u01b0a t\u1ea1o \u0111\u01a1n.");
            }
            public void onFailure(Call<GuestItineraryModels.QuoteResponse> c,Throwable t){
                if(version!=quoteVersion||isDestroyed()||isFinishing())return;
                quoting=false;updateTotal();showError("Ch\u01b0a k\u1ebft n\u1ed1i \u0111\u01b0\u1ee3c b\u00e1o gi\u00e1 d\u1ecbch v\u1ee5. Th\u1eed l\u1ea1i khi c\u00f3 m\u1ea1ng.");
            }
        });
    }

    private void refreshGuestQuote(){
        int version=++quoteVersion;guestQuote=null;quotedSubtotal=null;quotedTotal=0;resetVoucher();
        binding.tvCheckoutError.setVisibility(View.GONE);
        GuestItineraryModels.QuoteRequest request=GuestItineraryModels.QuoteRequest.from(localPlan,selectedDate,guests);
        if(request.lines().isEmpty()){
            quoting=false;updateTotal();showError("L\u1ecbch tr\u00ecnh ch\u01b0a c\u00f3 d\u1ecbch v\u1ee5 \u0111\u01b0\u1ee3c li\u00ean k\u1ebft danh m\u1ee5c. Ch\u1ecdn d\u1ecbch v\u1ee5 t\u1eeb \u1ee9ng d\u1ee5ng \u0111\u1ec3 \u0111\u1eb7t.");return;
        }
        quoting=true;updateTotal();
        GuestItineraryApi.get().quote(request).enqueue(new Callback<>(){
            public void onResponse(Call<GuestItineraryModels.QuoteResponse> c,Response<GuestItineraryModels.QuoteResponse> r){
                if(version!=quoteVersion||isDestroyed()||isFinishing())return;
                quoting=false;GuestItineraryModels.QuoteResponse value=r.body();
                if(r.isSuccessful()&&value!=null&&value.success&&value.quoteToken!=null&&!value.quoteToken.isBlank()
                        &&value.pricing!=null&&value.pricing.payable()!=null&&value.pricing.payable()>0
                        &&value.pricing.partnerLines!=null&&!value.pricing.partnerLines.isEmpty()){
                    guestQuote=value;quotedSubtotal=value.pricing.payable();quotedTotal=value.pricing.total;
                }
                updateTotal();
                if(guestQuote==null)showError(extractError(r,r.code()==404?"M\u00e1y ch\u1ee7 ch\u01b0a h\u1ed7 tr\u1ee3 b\u00e1o gi\u00e1 kh\u00e1ch cho l\u1ecbch tr\u00ecnh. B\u1ea3n nh\u00e1p v\u1eabn c\u00f2n.":"Ch\u01b0a x\u00e1c minh \u0111\u01b0\u1ee3c gi\u00e1 d\u1ecbch v\u1ee5."));
                else {
                    if(!value.checkoutEnabled)showError("M\u00e1y ch\u1ee7 ch\u01b0a h\u1ed7 tr\u1ee3 thanh to\u00e1n g\u1ed9p l\u1ecbch tr\u00ecnh. C\u00f3 th\u1ec3 \u0111\u1eb7t ri\u00eang d\u1ecbch v\u1ee5 c\u1ea7n thi\u1ebft; ch\u01b0a t\u1ea1o \u0111\u01a1n.");
                    binding.quoteSummary.append("\n"+value.pricing.partnerLines.size()+" d\u1ecbch v\u1ee5 \u0111\u1ed1i t\u00e1c; chi ph\u00ed t\u1ef1 t\u00fac kh\u00f4ng thu qua app.");
                }
            }
            public void onFailure(Call<GuestItineraryModels.QuoteResponse> c,Throwable t){
                if(version!=quoteVersion||isDestroyed()||isFinishing())return;
                quoting=false;updateTotal();showError("Ch\u01b0a k\u1ebft n\u1ed1i \u0111\u01b0\u1ee3c m\u00e1y ch\u1ee7 b\u00e1o gi\u00e1. Th\u1eed l\u1ea1i khi c\u00f3 m\u1ea1ng.");
            }
        });
    }

    private String guestQuoteSummary(){
        if(guestQuote==null||guestQuote.pricing==null)return "";
        StringBuilder text=new StringBuilder("\n\nD\u1ecbch v\u1ee5 \u0111\u1eb7t qua app (ch\u1edd x\u00e1c nh\u1eadn ch\u1ed7):");
        for(var line:guestQuote.pricing.partnerLines)text.append("\nNg\u00e0y ").append(line.day).append(" ").append(line.time).append(" \u00b7 ").append(line.name).append(": ").append(FormatUtils.money(line.total));
        if(guestQuote.pricing.excludedLines!=null&&!guestQuote.pricing.excludedLines.isEmpty()){
            text.append("\n\nKh\u00f4ng thu ti\u1ec1n qua app:");
            for(var line:guestQuote.pricing.excludedLines)text.append("\n").append(line.name).append(" (").append("free".equals(line.reason)?"mi\u1ec5n ph\u00ed":"kh\u00f4ng ph\u1ea3i \u0111\u1ed1i t\u00e1c").append(")");
        }
        return text.toString();
    }

    private void retryGuestOrder(){
        if(submitting)return;
        if(guestPending==null){showError("Kh\u00f4ng \u0111\u1ecdc \u0111\u01b0\u1ee3c th\u00f4ng tin \u0111\u01a1n ch\u1edd. Ki\u1ec3m tra m\u00e3 \u0111\u01a1n trong Chuy\u1ebfn \u0111i c\u1ee7a t\u00f4i ho\u1eb7c li\u00ean h\u1ec7 h\u1ed7 tr\u1ee3.");return;}
        if(guestPending.complete()){openGuestOrder(guestPending);return;}
        if(guestPending.retryable())createGuestOrder(true);
    }

    private void createGuestOrder(boolean retry){
        if(submitting||guestPendingStore==null)return;
        if(accountServiceCheckout&&(!sessionManager.isLoggedIn()||!java.util.Objects.equals(checkoutOwnerId,sessionManager.getUserId()))){showError("Vui lòng mở lại đơn bằng đúng tài khoản.");return;}
        if(!NetworkMonitorReceiver.isConnected(this)){showError("Kh\u00f4ng c\u00f3 m\u1ea1ng. Th\u1eed l\u1ea1i \u0111\u00fang \u0111\u01a1n khi k\u1ebft n\u1ed1i.");return;}
        if(!retry){
            if(guestQuote==null||!guestQuote.checkoutEnabled||guestQuote.quoteToken==null||!validContact())return;
            guestPending=new GuestItineraryModels.Pending(guestQuote.quoteToken,selectedDate,item.getDisplayTitle(),guests,contact());
            if(!guestPendingStore.save(guestPending)){guestPending=null;showError("Ch\u01b0a l\u01b0u \u0111\u01b0\u1ee3c tr\u1ea1ng th\u00e1i \u0111\u01a1n. Ch\u01b0a g\u1eedi y\u00eau c\u1ea7u.");return;}
        }
        if(guestPending==null||!guestPending.retryable())return;
        submitting=true;needsCheck=false;updateTotal();
        GuestItineraryModels.Pending attempt=guestPending;
        Call<BookingModels.CreateBookingResponse> bookingCall=guestServiceCheckout?GuestServiceApi.get().checkout(serviceAuthorization(),attempt.checkout()):GuestItineraryApi.get().checkout(attempt.checkout());
        bookingCall.enqueue(new Callback<>(){
            public void onResponse(Call<BookingModels.CreateBookingResponse> c,Response<BookingModels.CreateBookingResponse> r){
                if(isDestroyed()||isFinishing())return;
                BookingModels.CreateBookingResponse value=r.body();
                if(r.isSuccessful()&&value!=null&&value.success&&value.bookingId!=null&&!value.bookingId.isBlank()
                        &&value.sepayPaymentCapability!=null&&!value.sepayPaymentCapability.isBlank()
                        &&value.guestManagementCapability!=null&&!value.guestManagementCapability.isBlank()){
                    GuestItineraryModels.Pending completed=new GuestItineraryModels.Pending();
                    completed.bookDate=attempt.bookDate;completed.title=attempt.title;completed.guests=attempt.guests;completed.finish(value);
                    // Store confirmed booking before clearing replay data.
                    if(guestPendingStore.save(completed)){guestPending=completed;openGuestOrder(completed);}
                    else{checkOrder();showError("Ch\u01b0a l\u01b0u \u0111\u01b0\u1ee3c m\u00e3 \u0111\u01a1n. Ki\u1ec3m tra l\u1ea1i \u0111\u00fang \u0111\u01a1n, kh\u00f4ng \u0111\u1eb7t m\u1edbi.");}
                    return;
                }
                String code=null,message=null;
                try{if(r.errorBody()!=null){var error=new Gson().fromJson(r.errorBody().string(),BookingModels.BasicResponse.class);if(error!=null){code=error.code;message=error.message;}}}catch(Exception ignored){}
                if("QUOTE_REFRESH_REQUIRED".equals(code)||"GUEST_CHECKOUT_DISABLED".equals(code)||(!retry&&r.code()==400&&("GUEST_ITINERARY_INVALID".equals(code)||"GUEST_SERVICE_INVALID".equals(code)))){
                    guestPendingStore.clear();guestPending=null;submitting=false;needsCheck=false;refreshQuote();return;
                }
                checkOrder();showError(message!=null?message:"Ch\u01b0a x\u00e1c nh\u1eadn \u0111\u01b0\u1ee3c \u0111\u01a1n. Ki\u1ec3m tra l\u1ea1i \u0111\u00fang \u0111\u01a1n.");
            }
            public void onFailure(Call<BookingModels.CreateBookingResponse> c,Throwable t){if(!isDestroyed()&&!isFinishing())checkOrder();}
        });
    }

    private void openGuestOrder(GuestItineraryModels.Pending pending){
        if(!pending.complete())return;
        rememberItineraryOrder(pending.bookingId);
        sessionManager.savePendingPayment(pending.bookingId,pending.paymentCapability);
        if(!accountServiceCheckout)new com.greensteps.mobile.data.local.GuestReceiptStore(this).remember(pending.bookingId,pending.paymentCapability,pending.title,pending.bookDate,pending.amount,"Ch\u01b0a x\u00e1c nh\u1eadn thanh to\u00e1n",pending.managementCapability);
        if(guestServiceCheckout&&!itineraryServiceBooking&&new com.greensteps.mobile.data.local.GuestReceiptStore(this).list().stream()
                .anyMatch(receipt->pending.bookingId.equals(receipt.id())&&pending.paymentCapability.equals(receipt.capability())))guestPendingStore.clear();
        if(accountServiceCheckout)guestPendingStore.clear();
        Intent pay=new Intent(this,SepayPaymentActivity.class).putExtra("bookingId",pending.bookingId).putExtra("capability",pending.paymentCapability).putExtra("guest_checkout",!accountServiceCheckout);
        startActivity(pay);finish();
    }

    private void verifyContactThen(Runnable after){
        if(verifyingContact||isFinishing()||!validContact())return;
        var c=contact();
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(this).setTitle("X\u00e1c minh email")
            .setMessage("M\u00e1y ch\u1ee7 c\u1ea7n x\u00e1c minh email "+c.email()+" \u0111\u1ec3 ti\u1ebfp t\u1ee5c. M\u00e3 OTP s\u1ebd \u0111\u01b0\u1ee3c g\u1eedi v\u00e0 c\u00f3 th\u1ec3 t\u1ea1o t\u00e0i kho\u1ea3n theo email. Kh\u00f4ng c\u1ea7n nh\u1eadp m\u1eadt kh\u1ea9u, ch\u01b0a thanh to\u00e1n.")
            .setNegativeButton("H\u1ee7y",null).setPositiveButton("G\u1eedi m\u00e3",(d,w)->{
                verifyingContact=true;updateTotal();var request=new com.greensteps.mobile.data.model.FullApiModels.EmailRequest(c.email());request.fullname=c.name();
                ApiClient.get(this).requestCheckoutOtp(request).enqueue(new Callback<>(){
                    public void onResponse(Call<BookingModels.BasicResponse> call,Response<BookingModels.BasicResponse> r){if(isDestroyed()||isFinishing())return;verifyingContact=false;updateTotal();if(r.isSuccessful()&&r.body()!=null&&r.body().success)enterCheckoutOtp(c,after);else showError(extractError(r,"Ch\u01b0a g\u1eedi \u0111\u01b0\u1ee3c m\u00e3 x\u00e1c minh."));}
                    public void onFailure(Call<BookingModels.BasicResponse> call,Throwable t){if(isDestroyed()||isFinishing())return;verifyingContact=false;updateTotal();showError("Kh\u00f4ng k\u1ebft n\u1ed1i \u0111\u01b0\u1ee3c m\u00e1y ch\u1ee7 x\u00e1c minh.");}
                });
            }).show();
    }
    private void enterCheckoutOtp(com.greensteps.mobile.data.model.GuestContact c,Runnable after){
        android.widget.EditText input=new android.widget.EditText(this);input.setHint("6 ch\u1eef s\u1ed1");input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(6)});
        var dialog=new com.google.android.material.dialog.MaterialAlertDialogBuilder(this).setTitle("Nh\u1eadp m\u00e3 x\u00e1c minh").setMessage("M\u00e3 \u0111\u01b0\u1ee3c g\u1eedi t\u1edbi "+c.email()).setView(input).setNegativeButton("H\u1ee7y",null).setPositiveButton("X\u00e1c minh",null).create();
        dialog.show();dialog.getButton(-1).setOnClickListener(v->{String otp=input.getText().toString();if(!otp.matches("[0-9]{6}")){input.setError("Nh\u1eadp \u0111\u1ee7 6 ch\u1eef s\u1ed1");return;}dialog.getButton(-1).setEnabled(false);
            var request=new com.greensteps.mobile.data.model.FullApiModels.CheckoutOtpRequest(c.email(),otp);request.fullname=c.name();request.phone=c.phone();
            ApiClient.get(this).verifyCheckoutOtp(request).enqueue(new Callback<>(){
                public void onResponse(Call<com.greensteps.mobile.data.model.AuthModels.AuthResponse> call,Response<com.greensteps.mobile.data.model.AuthModels.AuthResponse> r){if(isDestroyed()||isFinishing()||!dialog.isShowing())return;var body=r.body();if(r.isSuccessful()&&body!=null&&body.success&&body.user!=null&&body.token!=null&&!body.token.isBlank()){sessionManager.saveSession(body.token,body.user.id,body.user.fullname,body.user.email);dialog.dismiss();prepareGuestFields();after.run();}else{dialog.getButton(-1).setEnabled(true);input.setError(extractError(r,"M\u00e3 ch\u01b0a h\u1ee3p l\u1ec7 ho\u1eb7c h\u1ebft h\u1ea1n."));}}
                public void onFailure(Call<com.greensteps.mobile.data.model.AuthModels.AuthResponse> call,Throwable t){if(dialog.isShowing()){dialog.getButton(-1).setEnabled(true);input.setError("Th\u1eed l\u1ea1i khi c\u00f3 m\u1ea1ng.");}}
            });});
    }
    private void syncLocalForQuote(){
        if(!localItinerary||localPlan==null||!sessionManager.isLoggedIn()||verifyingContact)return;
        verifyingContact=true;updateTotal();
        final String syncOwner=sessionManager.getUserId();
        ApiClient.get(this).saveItinerary(localPlan).enqueue(new Callback<>(){
            public void onResponse(Call<BookingModels.BasicResponse> call,Response<BookingModels.BasicResponse> r){if(isDestroyed()||isFinishing())return;verifyingContact=false;if(r.isSuccessful()&&r.body()!=null&&r.body().success){if(r.body().itineraryId!=null&&!r.body().itineraryId.isBlank())item.id=r.body().itineraryId;if(!sessionManager.isLoggedIn()||!java.util.Objects.equals(syncOwner,sessionManager.getUserId())){updateTotal();showError("Tài khoản đã thay đổi. Bản nháp vẫn lưu trên máy.");return;}if(!new com.greensteps.mobile.data.local.LocalTourDraftStore(BookingCheckoutActivity.this).markCheckoutSynced(originalLocalId,item.id,syncOwner)){updateTotal();showError("Lịch đã nhận trên máy chủ nhưng chưa lưu được liên kết trên thiết bị. Bản nháp vẫn còn; vui lòng thử lại.");return;}localItinerary=false;prepareGuestFields();refreshQuote();}else{updateTotal();showError(extractError(r,"Ch\u01b0a \u0111\u1ed3ng b\u1ed9 \u0111\u01b0\u1ee3c l\u1ecbch tr\u00ecnh. B\u1ea3n nh\u00e1p v\u1eabn c\u00f2n tr\u00ean m\u00e1y."));}}
            public void onFailure(Call<BookingModels.BasicResponse> call,Throwable t){if(isDestroyed()||isFinishing())return;verifyingContact=false;updateTotal();showError("Ch\u01b0a \u0111\u1ed3ng b\u1ed9 \u0111\u01b0\u1ee3c l\u1ecbch tr\u00ecnh. Th\u1eed l\u1ea1i khi c\u00f3 m\u1ea1ng.");}
        });
    }

    private void showError(String msg) {
        binding.tvCheckoutError.setText(msg);
        binding.tvCheckoutError.setVisibility(View.VISIBLE);
        binding.tvCheckoutError.post(() -> binding.tvCheckoutError.requestRectangleOnScreen(new android.graphics.Rect(0,0,binding.tvCheckoutError.getWidth(),binding.tvCheckoutError.getHeight())));
    }

    private String extractError(Response<?> response, String fallback) {
        try {
            if (response.errorBody() != null) {
                BookingModels.BasicResponse err = new Gson().fromJson(response.errorBody().string(), BookingModels.BasicResponse.class);
                if (err != null && err.message != null && !err.message.isEmpty()) return err.message;
            }
        } catch (Exception ignored) {}
        return fallback;
    }
}
