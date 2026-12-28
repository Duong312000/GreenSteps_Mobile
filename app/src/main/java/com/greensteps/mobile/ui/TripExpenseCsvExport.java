package com.greensteps.mobile.ui;

import android.content.Context;
import android.net.Uri;
import android.os.Bundle;
import android.provider.DocumentsContract;
import android.widget.Toast;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.greensteps.mobile.data.local.TripExpenseSqlite;
import com.greensteps.mobile.data.local.TripWorkspace;
import com.greensteps.mobile.domain.TripExpenseCsv;
import java.io.*;
import java.text.NumberFormat;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.*;

/** Explicit preview and SAF save of aggregate private expense data. Never shares automatically. */
final class TripExpenseCsvExport {
    private static final ExecutorService WORK=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"expense-csv");t.setDaemon(true);return t;});
    private static final String REVISION="csv_export_revision",NONCE="csv_export_nonce";
    private final TripExpensesActivity activity;
    private final TripWorkspace workspace;
    private final ActivityResultLauncher<String> launcher;
    private long pendingRevision=-1;
    private String pendingNonce;
    private boolean working;
    TripExpenseCsvExport(TripExpensesActivity activity,TripWorkspace workspace,Bundle state){
        this.activity=activity;this.workspace=workspace;
        if(state!=null){pendingRevision=state.getLong(REVISION,-1);pendingNonce=state.getString(NONCE);if(pendingNonce==null||!pendingNonce.matches("[A-Za-z0-9_-]{16,80}"))clear();}
        launcher=activity.registerForActivityResult(new ActivityResultContracts.CreateDocument("text/csv"),this::selected);
    }
    void saveState(Bundle b){if(pendingRevision>0&&pendingNonce!=null){b.putLong(REVISION,pendingRevision);b.putString(NONCE,pendingNonce);}}
    private boolean current(){return !activity.isFinishing()&&!activity.isDestroyed()&&workspace.isCurrent(activity);}
    private void clear(){pendingRevision=-1;pendingNonce=null;}
    private void toast(String msg){Toast.makeText(activity,msg,Toast.LENGTH_LONG).show();}
    private String money(long amount){return NumberFormat.getIntegerInstance(new Locale("vi","VN")).format(amount)+" đ";}
    void preview(){
        if(!current()||working||pendingRevision>0)return;
        working=true;Context app=activity.getApplicationContext();
        WORK.execute(()->{
            TripExpenseSqlite.Snapshot source=null;TripExpenseCsv.Preview preview=null;String error=null;
            try{source=TripExpenseSqlite.load(app,workspace);preview=TripExpenseCsv.preview(source.book);if(preview.rows().isEmpty())error="Chưa có khoản chi để xuất CSV.";}
            catch(RuntimeException e){error="Không đọc được sổ chi tiêu. Chưa xuất dữ liệu.";}
            final TripExpenseCsv.Preview result=preview;final long revision=source==null?-1:source.revision;final String problem=error;
            activity.runOnUiThread(()->{working=false;if(!current())return;if(problem!=null){toast(problem);return;}confirm(result,revision);});
        });
    }
    private void confirm(TripExpenseCsv.Preview p,long revision){
        if(!current())return;
        StringBuilder message=new StringBuilder("Bản tổng hợp theo ngày của khoản gốc và nhóm chi. Chỉ lấy sổ riêng trên máy (kể cả khoản nhóm cục bộ), không gộp sổ nhóm trực tuyến hay ví.\n\n");
        message.append("Số dòng: ").append(p.rows().size()).append("\nChi gốc: ").append(money(p.gross())).append("\nĐã ghi hoàn: ").append(money(p.refunded())).append("\nChi ròng: ").append(money(p.net())).append("\n\n");
        message.append("Xem trước (ngày • nhóm • chi gốc / hoàn / chi ròng):\n");
        int max=Math.min(3,p.rows().size());for(int i=0;i<max;i++){TripExpenseCsv.Row r=p.rows().get(i);message.append(r.date()).append(" • ").append(r.category()).append("\n").append(money(r.gross())).append(" / ").append(money(r.refunded())).append(" / ").append(money(r.net())).append("\n");}
        if(p.rows().size()>max)message.append("…\n");
        message.append("\nKhông xuất tên chuyến, tên khoản, ghi chú, hóa đơn, người tham gia hoặc mã đơn. Không tự gửi dữ liệu. Chọn Bộ nhớ thiết bị trong trình chọn tệp nếu muốn giữ ngoại tuyến.");
        new MaterialAlertDialogBuilder(activity).setTitle("Xem trước CSV chi tiêu").setMessage(message.toString()).setNegativeButton("Hủy",null).setPositiveButton("Lưu CSV…",(d,w)->{
            requestPicker(revision);
        }).show();
    }
    private void requestPicker(long revision){
        if(!current()||working||pendingRevision>0)return;working=true;Context app=activity.getApplicationContext();
        WORK.execute(()->{
            boolean ready=false;
            try{buildConfirmed(app,workspace,revision);ready=true;}catch(IOException|RuntimeException ignored){}
            final boolean ok=ready;
            activity.runOnUiThread(()->{
                working=false;if(!current())return;
                if(!ok){toast("Sổ đã thay đổi. Hãy xem trước CSV lại.");return;}
                pendingRevision=revision;pendingNonce=UUID.randomUUID().toString();
                try{launcher.launch("GreenSteps-chi-tieu-"+UUID.randomUUID().toString().substring(0,8)+".csv");}
                catch(RuntimeException e){clear();toast("Không mở được trình chọn tệp.");}
            });
        });
    }
    /** Fresh exact revision only. A changed ledger or session cannot be exported under old consent. */
    static byte[] buildConfirmed(Context context,TripWorkspace ws,long revision)throws IOException{
        if(ws==null||!ws.isCurrent(context)||revision<=0)throw new IOException("Stale session");
        try{
            TripExpenseSqlite.Snapshot source=TripExpenseSqlite.load(context,ws);
            if(source.revision!=revision||!ws.isCurrent(context))throw new IOException("Stale ledger");
            byte[] bytes=TripExpenseCsv.encode(TripExpenseCsv.preview(source.book));
            if(!ws.isCurrent(context)||bytes.length==0||bytes.length>TripExpenseCsv.MAX_BYTES)throw new IOException("Stale or oversized export");
            return bytes;
        }catch(RuntimeException e){throw new IOException("Cannot export ledger",e);}
    }
    private void selected(Uri uri){
        long revision=pendingRevision;String nonce=pendingNonce;clear();
        if(uri==null)return;
        if(!current()||revision<=0||nonce==null){if(!activity.isDestroyed())toast("Phiên xuất đã thay đổi. Hãy xem trước và chọn lại.");return;}
        boolean valid=false;try{valid="content".equals(uri.getScheme())&&DocumentsContract.isDocumentUri(activity,uri);}catch(RuntimeException ignored){}
        if(!valid){
            toast("Tệp đã chọn không hợp lệ. Chưa ghi dữ liệu.");return;
        }
        working=true;Context app=activity.getApplicationContext();
        WORK.execute(()->{
            String message;
            try{
                byte[] bytes=buildConfirmed(app,workspace,revision);
                if(!current())throw new IOException("Stale screen");
                // Recheck after bounded encoding and immediately before opening the selected destination.
                if(TripExpenseSqlite.load(app,workspace).revision!=revision||!workspace.isCurrent(app))throw new IOException("Stale ledger");
                try(OutputStream out=app.getContentResolver().openOutputStream(uri,"w")){
                    if(out==null||!workspace.isCurrent(app)||!current())throw new IOException("Cannot open selected document");
                    out.write(bytes);out.flush();
                }
                message="Đã lưu CSV vào vị trí bạn chọn.";
            }catch(IOException|RuntimeException e){message="Chưa lưu được CSV hoặc sổ đã thay đổi. Hãy xem trước và thử lại. Tệp chọn có thể chưa đầy đủ.";}
            final String result=message;activity.runOnUiThread(()->{working=false;if(current())toast(result);});
        });
    }
}
