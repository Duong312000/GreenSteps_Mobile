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
    private boolean itineraryCheckout;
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
        room = item.isLodging() ? item.roomById(getIntent().getStringExtra("room_id")) : null;
        if (item.isLodging() && (room == null || !room.bookable() || !item.canBook())) {
            android.widget.Toast.makeText(this,"Vui lòng chọn loại phòng đã xác nhận trên trang chi tiết.",android.widget.Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        Calendar cal = Calendar.getInstance();
        if (savedInstanceState == null) {
            cal.add(Calendar.DAY_OF_MONTH, 2);
            if (itineraryCheckout) {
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
        dateSelection = cal;
        selectedDate = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.getTime());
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
                ? FormatUtils.formatVnd(item.getPriceValue()) + " / khách"
                : FormatUtils.safeText(room.name,"Phòng đã chọn") + " · " + FormatUtils.money(room.nightlyPrice()) + " / đêm");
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
        binding.btnConfirmCheckout.setOnClickListener(v -> {
            if (needsCheck) {
                startActivity(new Intent(this, MyBookingsActivity.class));
                finish();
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
    }

    private void resetVoucher() {
        voucherVersion++;
        checkingVoucher = false;
        voucherDiscount = 0;
        appliedVoucherCode = null;
        binding.tvVoucherStatus.setVisibility(View.GONE);
    }

    private void refreshQuote() {
        if (needsCheck || submitting) return;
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
            for (View control : new View[]{binding.btnGuestMinus, binding.btnGuestPlus, binding.btnPickDate,
                    binding.btnPickCheckOut, binding.btnRoomMinus,binding.btnRoomPlus, binding.etVoucherCode, binding.chooseCoupon, binding.rbWallet, binding.rbSepay, binding.btnApplyVoucher})
                control.setEnabled(false);
            binding.btnConfirmCheckout.setEnabled(true);
            binding.btnConfirmCheckout.setText(R.string.checkout_verify);
            binding.tvGuestCount.setText(guests + " khách");
            binding.totalLabel.setText(R.string.order_status);
            binding.tvCheckoutTotal.setText(R.string.order_unverified);
            binding.quoteSummary.setVisibility(View.GONE);
            return;
        }
        binding.btnGuestMinus.setEnabled(!submitting && guests > 1);
        binding.btnGuestPlus.setEnabled(!submitting && guests < maxGuests());
        binding.btnPickDate.setEnabled(!submitting);
        if (room != null) {
            binding.btnPickCheckOut.setEnabled(!submitting);
            binding.btnRoomMinus.setEnabled(!submitting && roomCount > 1 && guests <= room.maxGuests(roomCount-1));
            binding.btnRoomPlus.setEnabled(!submitting && roomCount < room.available());
            binding.tvRoomCount.setText(roomCount + " phòng");
        }
        binding.etVoucherCode.setEnabled(!submitting);
        binding.chooseCoupon.setEnabled(quotedSubtotal != null && !submitting && !quoting && !checkingVoucher);
        binding.rbWallet.setEnabled(!submitting);
        binding.rbSepay.setEnabled(!submitting && sepayAvailable);
        binding.btnApplyVoucher.setEnabled(quotedSubtotal != null && !submitting && !checkingVoucher && !quoting);
        binding.btnConfirmCheckout.setEnabled(!submitting && !checkingVoucher && !quoting);
        binding.btnConfirmCheckout.setText(submitting ? R.string.checkout_pending : quoting ? R.string.quote_loading
                : checkingVoucher ? R.string.coupon_loading : quotedSubtotal == null ? R.string.quote_retry : R.string.review_booking);
        boolean hasQuote = quotedSubtotal != null;
        if (hasQuote && !sessionManager.isLoggedIn()) binding.btnConfirmCheckout.setText(itineraryCheckout ? "Đăng nhập để đặt lịch trình" : "Đăng nhập để đặt phòng");
        boolean partial = hasQuote && quotedTotal > quotedSubtotal;
        binding.quoteSummary.setVisibility(partial ? View.VISIBLE : View.GONE);
        if (partial) {
            binding.quoteSummary.setText("Tổng giá chuyến đi: " + FormatUtils.formatVnd(quotedTotal)
                    + "\nCần thanh toán trước ưu đãi: " + FormatUtils.money(quotedSubtotal)
                    + "\nCòn lại: " + FormatUtils.money(quotedTotal - quotedSubtotal));
        }
        binding.totalLabel.setText(quoting ? "Đang tính giá…" : !hasQuote || appliedVoucherCode != null
                ? "Tạm tính" : partial ? "Trả ngay" : "Tổng thanh toán");
        binding.tvGuestCount.setText(guests + " khách");
        double total = Math.max(0, subtotal() - voucherDiscount);
        String displayedTotal = (room != null || itineraryCheckout) && !hasQuote ? "Chưa có báo giá"
                : total == 0 && (hasQuote || subtotal() > 0) ? "0 ₫" : FormatUtils.formatVnd(total);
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

        if (!sessionManager.isLoggedIn()) {
            login.launch(new Intent(this, AuthActivity.class));
            return;
        }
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
        boolean wallet = selected == R.id.rbWallet;
        double due = Math.max(0, quotedSubtotal - voucherDiscount);
        double later = Math.max(0, quotedTotal - quotedSubtotal);
        String summary = item.getDisplayTitle() + "\n" + binding.btnPickDate.getText() + " · " + guests + " khách"
                + (room == null ? "" : "\n" + FormatUtils.safeText(room.name,"Phòng đã chọn") + " · " + roomCount
                        + " phòng · " + stayNights() + " đêm\nNgày trả phòng: " + binding.btnPickCheckOut.getText())
                + "\n\n" + (wallet ? "Ví GreenSteps" : "Chuyển khoản SePay")
                + (appliedVoucherCode == null ? "" : "\nMã " + appliedVoucherCode + "  −" + FormatUtils.money(voucherDiscount))
                + "\nTrả ngay: " + FormatUtils.money(due)
                + (later > 0 ? "\nCòn lại: " + FormatUtils.money(later) : "");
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
                sessionManager.getUserName(),
                "",
                sessionManager.getUserEmail()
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
                            if ("sepay".equals(paymentMethod)) {
                                sessionManager.savePendingPayment(res.bookingId, res.sepayPaymentCapability);
                                Intent pay = new Intent(BookingCheckoutActivity.this, SepayPaymentActivity.class);
                                pay.putExtra("bookingId", res.bookingId);
                                pay.putExtra("capability", res.sepayPaymentCapability);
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
                            submitting = false;
                        updateTotal();
                            showError(extractError(response, "Không thể tạo đơn đặt chỗ."));
                        }
                    }

                    @Override
                    public void onFailure(@NonNull Call<BookingModels.CreateBookingResponse> call, @NonNull Throwable t) {
                        if (!isDestroyed() && !isFinishing()) checkOrder();
                    }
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
