package com.greensteps.mobile.ui;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.view.Gravity;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.journeyapps.barcodescanner.ScanContract;
import com.journeyapps.barcodescanner.ScanOptions;

/** Explicitly opened by a provider. Reads QR text locally; never checks in a customer,
 * sends data to the network, stores a captured frame, or logs voucher content. */
public final class ProviderVoucherScannerActivity extends AppCompatActivity {
    public static final String EXTRA_VOUCHER_CODE = "provider_voucher_code";
    private TextView message;
    private MaterialButton scan;
    private boolean scanning;

    private final androidx.activity.result.ActivityResultLauncher<ScanOptions> camera =
            registerForActivityResult(new ScanContract(), result -> {
                scanning = false;
                if (isFinishing()) return;
                scan.setEnabled(hasCamera());
                if (result == null || result.getContents() == null) {
                    message.setText("Chưa quét mã. Thử lại hoặc quay về để nhập mã thủ công.");
                    return;
                }
                String code = ProviderVoucherCode.fromScan(result.getContents());
                if (code == null) {
                    message.setText("Mã QR không đúng định dạng E-Voucher. Vui lòng quét mã vé hợp lệ.");
                    return;
                }
                // No automatic verification/check-in. Parent UI fills the field for review.
                setResult(RESULT_OK, new Intent().putExtra(EXTRA_VOUCHER_CODE, code));
                finish();
            });

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setResult(RESULT_CANCELED);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        int padding = (int)(24 * getResources().getDisplayMetrics().density);
        root.setPadding(padding, padding, padding, padding);

        TextView heading = new TextView(this);
        heading.setText("Quét E-Voucher");
        heading.setTextSize(24);
        heading.setGravity(Gravity.CENTER);
        heading.setTypeface(null, android.graphics.Typeface.BOLD);
        root.addView(heading, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        message = new TextView(this);
        message.setGravity(Gravity.CENTER);
        message.setPadding(0, padding, 0, padding);
        message.setTextSize(15);
        message.setText(hasCamera() ? "Đặt mã QR trên vé của khách vào khung quét." :
                "Thiết bị không có camera. Hãy nhập mã vé thủ công.");
        root.addView(message, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        scan = new MaterialButton(this);
        scan.setText("Mở máy ảnh quét mã");
        scan.setEnabled(hasCamera());
        scan.setOnClickListener(v -> startScan());
        root.addView(scan, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        MaterialButton manual = new MaterialButton(this);
        manual.setText("Quay về nhập mã thủ công");
        manual.setOnClickListener(v -> finish());
        root.addView(manual, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        setContentView(root);
        // Opening this activity is the explicit scan action. Do not relaunch after rotation.
        scanning = savedInstanceState != null && savedInstanceState.getBoolean("pending_scan");
        if (scanning) scan.setEnabled(false);
        else if (savedInstanceState == null && hasCamera()) root.post(this::startScan);
    }

    @Override protected void onSaveInstanceState(Bundle bundle) {
        bundle.putBoolean("pending_scan", scanning);
        super.onSaveInstanceState(bundle);
    }

    private boolean hasCamera() {
        return getPackageManager().hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY);
    }

    private void startScan() {
        if (scanning || isFinishing() || !hasCamera()) return;
        scanning = true;
        scan.setEnabled(false);
        ScanOptions options = new ScanOptions()
                .setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                .setPrompt("Quét mã QR E-Voucher")
                .setOrientationLocked(false)
                .setBeepEnabled(false)
                .setBarcodeImageEnabled(false);
        try {
            camera.launch(options);
        } catch (ActivityNotFoundException | SecurityException ex) {
            scanning = false;
            scan.setEnabled(true);
            message.setText("Không mở được camera. Hãy thử lại hoặc nhập mã thủ công.");
        }
    }
}