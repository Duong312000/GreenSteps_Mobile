package com.greensteps.mobile.ui;

import android.annotation.SuppressLint;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.greensteps.mobile.config.AppConfig;
import com.greensteps.mobile.data.local.SessionManager;
import com.greensteps.mobile.data.model.SepayModels;
import com.greensteps.mobile.data.network.ApiClient;
import com.greensteps.mobile.databinding.ActivitySepayPaymentBinding;
import com.greensteps.mobile.domain.BookingStateMachine;
import com.greensteps.mobile.util.NotificationHelper;

import java.util.Map;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class SepayPaymentActivity extends AppCompatActivity {

    private ActivitySepayPaymentBinding binding;
    private SessionManager sessionManager;
    private String bookingId;
    private String capability;

    private final Handler pollHandler = new Handler(Looper.getMainLooper());
    private boolean isPollingActive = false;
    private boolean isSettled = false;

    private final Runnable pollTask = new Runnable() {
        @Override
        public void run() {
            if (!isPollingActive || isSettled) return;
            checkServerStatus();
            pollHandler.postDelayed(this, AppConfig.SEPAY_POLL_INTERVAL_MS);
        }
    };

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivitySepayPaymentBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        com.greensteps.mobile.util.InsetsHelper.applyTopAndBottomInsets(binding.getRoot());

        sessionManager = new SessionManager(this);
        bookingId = getIntent().getStringExtra("bookingId");
        capability = getIntent().getStringExtra("capability");
        if (bookingId == null || bookingId.isEmpty()) {
            bookingId = sessionManager.getPendingBookingId();
            capability = sessionManager.getPendingCapability();
        }
        if (bookingId == null || bookingId.isEmpty()) {
            finish();
            return;
        }

        binding.btnBack.setOnClickListener(v -> finish());
        binding.btnCheckStatusNow.setOnClickListener(v -> checkServerStatus());

        binding.webSepay.getSettings().setJavaScriptEnabled(true);
        binding.webSepay.setWebViewClient(new WebViewClient());
        binding.webSepay.setWebChromeClient(new android.webkit.WebChromeClient() {
            @Override public void onProgressChanged(android.webkit.WebView view, int progress) {
                if (isDestroyed() || isFinishing()) return;
                binding.pageProgress.setVisibility(progress < 100 ? android.view.View.VISIBLE : android.view.View.GONE);
                binding.pageProgress.setProgress(progress);
            }
        });

        createSepayCheckoutSession();
    }

    private void createSepayCheckoutSession() {
        ApiClient.get(this).createSepayCheckout(capability, new SepayModels.CreateSepayRequest(bookingId))
                .enqueue(new Callback<>() {
                    @Override
                    public void onResponse(@NonNull Call<SepayModels.CreateSepayResponse> call,
                                           @NonNull Response<SepayModels.CreateSepayResponse> response) {
                        if (response.isSuccessful() && response.body() != null && response.body().success) {
                            SepayModels.CreateSepayResponse res = response.body();
                            loadAutoPostForm(res.checkoutUrl, res.fields);
                            startPolling();
                        } else {
                            binding.tvSepayPollStatus.setText("Không khởi tạo được phiên SePay. Đang kiểm tra trạng thái đơn…");
                            startPolling();
                        }
                    }

                    @Override
                    public void onFailure(@NonNull Call<SepayModels.CreateSepayResponse> call, @NonNull Throwable t) {
                        binding.tvSepayPollStatus.setText("Mạng chập chờn. Vui lòng bấm Kiểm tra trạng thái khi có mạng.");
                    }
                });
    }

    private void loadAutoPostForm(String checkoutUrl, Map<String, String> fields) {
        if (checkoutUrl == null || checkoutUrl.isEmpty()) return;
        StringBuilder html = new StringBuilder();
        html.append("<html><body onload=\"document.forms[0].submit();\">");
        html.append("<form method=\"POST\" action=\"").append(TextUtils.htmlEncode(checkoutUrl)).append("\">");
        if (fields != null) {
            for (Map.Entry<String, String> e : fields.entrySet()) {
                html.append("<input type=\"hidden\" name=\"")
                        .append(TextUtils.htmlEncode(e.getKey()))
                        .append("\" value=\"")
                        .append(TextUtils.htmlEncode(e.getValue() == null ? "" : e.getValue()))
                        .append("\"/>");
            }
        }
        html.append("</form><p style='font-family:sans-serif;text-align:center;margin-top:40px;'>Đang chuyển tới cổng thanh toán SePay…</p></body></html>");
        binding.webSepay.loadDataWithBaseURL(checkoutUrl, html.toString(), "text/html", "UTF-8", null);
    }

    private void startPolling() {
        if (isPollingActive) return;
        isPollingActive = true;
        pollHandler.postDelayed(pollTask, AppConfig.SEPAY_POLL_INTERVAL_MS);
    }

    private boolean checking;
    private void checkServerStatus() {
        if (checking || isSettled || isFinishing() || isDestroyed()) return;
        checking = true;
        binding.btnCheckStatusNow.setEnabled(false);
        ApiClient.get(this).getSepayStatus(bookingId, capability)
                .enqueue(new Callback<>() {
                    @Override
                    public void onResponse(@NonNull Call<SepayModels.SepayStatusResponse> call,
                                           @NonNull Response<SepayModels.SepayStatusResponse> response) {
                        if (isDestroyed() || isFinishing() || isSettled) return;
                        checking = false;
                        binding.btnCheckStatusNow.setEnabled(true);
                        if (!response.isSuccessful() || response.body() == null || !response.body().success) {
                            binding.tvSepayPollStatus.setText("Chưa đọc được trạng thái đơn. Nếu đã chuyển khoản, đừng chuyển lần nữa.");
                            return;
                        }
                        binding.tvSepayPollStatus.setText("Đang chờ xác nhận từ ngân hàng. Chỉ chuyển khoản một lần.");
                        SepayModels.SepayStatusResponse res = response.body();
                        String bStatus = res.booking != null ? res.booking.status : null;
                        String pStatus = res.booking != null ? res.booking.paymentStatus : null;
                        String aStatus = res.payment != null ? res.payment.status : null;

                        if((bookingId.startsWith("BTR-G-")||bookingId.startsWith("BKI-G-"))&&"reconciliation_required".equals(aStatus)){
                            binding.tvSepayPollStatus.setText("Giao dịch cần đối soát. Không thanh toán lại; xem trạng thái trong đơn xe.");
                            return;
                        }
                        BookingStateMachine.State state = BookingStateMachine.fromBackend(bStatus, pStatus, aStatus);
                        if (state == BookingStateMachine.State.SUCCESS
                                || state == BookingStateMachine.State.FAILED
                                || state == BookingStateMachine.State.EXPIRED) {
                            isSettled = true;
                            isPollingActive = false;
                            pollHandler.removeCallbacks(pollTask);
                            if(!bookingId.startsWith("BTR-G-")&&!bookingId.startsWith("BKI-G-"))sessionManager.clearPendingPayment();

                            if (state == BookingStateMachine.State.SUCCESS) {
                                NotificationHelper.showBookingNotification(
                                        SepayPaymentActivity.this,
                                        "Thanh toán đã được xác nhận",
                                        "Đơn " + bookingId + " đã được xác nhận thanh toán."
                                );
                            }

                            if(bookingId.startsWith("BKI-G-")){startActivity(new Intent(SepayPaymentActivity.this,BundleCartActivity.class).putExtra("bundleId",bookingId).putExtra("guest_mode",getIntent().getBooleanExtra("guest_checkout",false)).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP));finish();return;}
                            if(bookingId.startsWith("BTR-G-")){
                                var transportStore=new com.greensteps.mobile.data.local.TransportPilotStore(SepayPaymentActivity.this,getIntent().getBooleanExtra("guest_checkout",!sessionManager.isLoggedIn())?null:sessionManager.getUserId());
                                for(var o:transportStore.list())if(bookingId.equals(o.id)){o.status=bStatus;o.paymentStatus=pStatus;if("deposit".equals(bStatus))o.bookingStatus="deposit";transportStore.remember(o);break;}
                                startActivity(new Intent(SepayPaymentActivity.this,TransportActivity.class).putExtra("orders",true).putExtra("guest_mode",getIntent().getBooleanExtra("guest_checkout",false)).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP));
                                finish();return;
                            }
                            Intent result = new Intent(SepayPaymentActivity.this, BookingResultActivity.class);
                            result.putExtra("bookingId", bookingId);
                            result.putExtra("status", state.name());
                            result.putExtra("capability",capability);
                            result.putExtra("guest_checkout",getIntent().getBooleanExtra("guest_checkout",!sessionManager.isLoggedIn()));
                            if(!sessionManager.isLoggedIn())new com.greensteps.mobile.data.local.GuestReceiptStore(SepayPaymentActivity.this).save(bookingId,capability);
                            startActivity(result);
                            finish();
                        }
                    }

                    @Override
                    public void onFailure(@NonNull Call<SepayModels.SepayStatusResponse> call, @NonNull Throwable t) {
                        if (isDestroyed() || isFinishing() || isSettled) return;
                        checking = false;
                        binding.btnCheckStatusNow.setEnabled(true);
                        binding.tvSepayPollStatus.setText("Mất kết nối. Kiểm tra lại khi có mạng. Đừng chuyển khoản lần nữa.");
                    }
                });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        isPollingActive = false;
        pollHandler.removeCallbacks(pollTask);
    }
}
