package com.greensteps.mobile;

import androidx.core.content.FileProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.greensteps.mobile.data.local.*;
import com.greensteps.mobile.data.model.FullApiModels;
import com.greensteps.mobile.ui.TripDocumentsActivity;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class TripDocumentStoreDeviceTest {
 @Test public void privateFixtureIsScopedAndOnlyTemporaryViewerPathIsGranted() throws Exception {
  var c=InstrumentationRegistry.getInstrumentation().getTargetContext();var drafts=new LocalTourDraftStore(c);
  String id="qa_docs_"+UUID.randomUUID(),other=id+"_other";
  assertTrue(drafts.save(new FullApiModels.SaveItineraryRequest(id,"QA docs","VN",1,0,0,List.of(List.of()))));
  assertTrue(drafts.save(new FullApiModels.SaveItineraryRequest(other,"QA other","VN",1,0,0,List.of(List.of()))));
  TripDocumentStore s=null;TripDocumentStore.Entry saved=null;File copy=null;
  try{
   var w=TripWorkspace.open(c,TripWorkspace.intent(c,TripDocumentsActivity.class,id,true));
   var w2=TripWorkspace.open(c,TripWorkspace.intent(c,TripDocumentsActivity.class,other,true));
   assertNotNull(w);assertNotNull(w2);s=new TripDocumentStore(c,w);var t=new TripDocumentStore(c,w2);
   byte[] fixture="%PDF-1.4\nsynthetic fixture only\n%%EOF".getBytes(StandardCharsets.US_ASCII);
   saved=s.add(new ByteArrayInputStream(fixture),"../demo.exe","application/pdf",()->true);
   assertNotNull(saved);assertTrue(saved.title.endsWith(".pdf"));assertEquals(1,s.list(()->true).size());assertTrue(t.list(()->true).isEmpty());
   final TripDocumentStore first=s;final String savedId=saved.id;
   assertThrows(IOException.class,()->t.remove(savedId,()->true));
   assertThrows(IOException.class,()->first.add(new ByteArrayInputStream(fixture),"fake.jpg","image/jpeg",()->true));
   copy=s.viewerCopy(saved.id,()->true);assertNotNull(copy);
   var uri=FileProvider.getUriForFile(c,c.getPackageName()+".trip.documents",copy);
   assertEquals("content",uri.getScheme());assertEquals("application/pdf",c.getContentResolver().getType(uri));
   try(InputStream in=c.getContentResolver().openInputStream(uri)){assertArrayEquals(fixture,in.readAllBytes());}
   final File outside=new File(c.getNoBackupFilesDir(),"qa-outside-private.pdf");
   assertThrows(IllegalArgumentException.class,()->FileProvider.getUriForFile(c,c.getPackageName()+".trip.documents",outside));
   TripDocumentStore.discardViewer(c,copy);assertFalse(copy.exists());
   s.remove(saved.id,()->true);saved=null;assertTrue(s.list(()->true).isEmpty());
  }finally{
   TripDocumentStore.discardViewer(c,copy);
   if(s!=null&&saved!=null)try{s.remove(saved.id,()->true);}catch(IOException ignored){}
   drafts.delete(id);drafts.delete(other);
  }
 }
}
