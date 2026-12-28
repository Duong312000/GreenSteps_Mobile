package com.greensteps.mobile;
import android.content.Intent;
import android.graphics.pdf.PdfRenderer;
import android.os.ParcelFileDescriptor;
import androidx.core.content.FileProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.greensteps.mobile.data.local.*;
import com.greensteps.mobile.data.model.FullApiModels;
import com.greensteps.mobile.ui.TripOverviewActivity;
import com.greensteps.mobile.util.TripPdfExporter;
import java.io.File;
import java.util.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class TripPdfExportDeviceTest {
    @Test public void exportsMultiPagePrivateTripAndGrantsOneReadOnlyUri()throws Exception{
        var c=InstrumentationRegistry.getInstrumentation().getTargetContext();
        var store=new LocalTourDraftStore(c);String id="qa_pdf_"+UUID.randomUUID();
        List<Map<String,Object>> stops=new ArrayList<>();
        for(int i=0;i<44;i++)stops.add(Map.of("name","Điểm thử "+i,"time","08:30","address","Địa chỉ thử nghiệm dài có tiếng Việt "+i+" đường thử phường thử thành phố thử","note","PRIVATE_QA_NOTE"));
        var d=new FullApiModels.SaveItineraryRequest(id,"Chuyến thử PDF","Đà Lạt",1,99999,0,List.of(stops));
        assertTrue(store.save(d));File file=null;
        try{
            TripWorkspace ws=TripWorkspace.open(c,TripWorkspace.intent(c,TripOverviewActivity.class,id,true));assertNotNull(ws);
            file=TripPdfExporter.create(c,ws);assertTrue(file.length()>1000);
            Intent share=TripPdfExporter.shareIntent(c,file);
            assertEquals(Intent.ACTION_SEND,share.getAction());assertEquals("application/pdf",share.getType());
            assertTrue((share.getFlags()&Intent.FLAG_GRANT_READ_URI_PERMISSION)!=0);assertEquals(0,share.getFlags()&Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            var uri=share.getClipData().getItemAt(0).getUri();assertEquals("content",uri.getScheme());assertEquals(c.getPackageName()+".trip.exports",uri.getAuthority());
            var provider=c.getPackageManager().resolveContentProvider(uri.getAuthority(),0);assertNotNull(provider);assertFalse(provider.exported);assertTrue(provider.grantUriPermissions);
            try(var in=c.getContentResolver().openInputStream(uri)){assertNotNull(in);byte[] prefix=new byte[4];assertEquals(4,in.read(prefix));assertEquals("%PDF",new String(prefix,java.nio.charset.StandardCharsets.US_ASCII));}
            try(ParcelFileDescriptor fd=c.getContentResolver().openFileDescriptor(uri,"r");PdfRenderer pdf=new PdfRenderer(fd)){assertTrue("Multiple pages expected",pdf.getPageCount()>1);}
            try{FileProvider.getUriForFile(c,uri.getAuthority(),new File(c.getCacheDir(),"unrelated.dat"));fail("Unrelated paths must not be shareable");}catch(IllegalArgumentException expected){}
            assertTrue(store.delete(id));assertFalse(ws.isCurrent(c));
            try{TripPdfExporter.create(c,ws);fail("Deleted workspace cannot export");}catch(java.io.IOException expected){}
        }finally{TripPdfExporter.discard(c,file);store.delete(id);}
    }
}
