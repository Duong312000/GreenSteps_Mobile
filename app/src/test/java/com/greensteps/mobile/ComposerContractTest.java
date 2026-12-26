package com.greensteps.mobile;
import com.greensteps.mobile.data.model.CustomerModels.CreatePostRequest;
import com.google.gson.Gson;
import java.util.List;
import java.util.Collections;
import org.junit.Test;
import static org.junit.Assert.*;
public class ComposerContractTest{
 @Test public void itineraryPostUsesBackendKeys(){var p=new CreatePostRequest("","Trip");p.setMedia("post",List.of("https://example.com/a.png","https://example.com/b.png"),null);p.itineraryId="iti_demo";p.allowClone=true;p.allowCollab=false;var j=new Gson().toJsonTree(p).getAsJsonObject();assertEquals("post",j.get("postType").getAsString());assertEquals(2,j.getAsJsonArray("images").size());assertEquals("iti_demo",j.get("itineraryId").getAsString());assertFalse(j.get("allowCollab").getAsBoolean());}
 @Test(expected=IllegalArgumentException.class) public void rejectNineImages(){new CreatePostRequest("","x").setMedia("post",Collections.nCopies(9,"https://example.com/a"),null);}
 @Test(expected=IllegalArgumentException.class) public void requireDurableVideo(){new CreatePostRequest("","x").setMedia("reel",List.of(),"/uploads/ephemeral.mp4");}
 @Test public void reelAcceptsSecureVideo(){var p=new CreatePostRequest("","x");p.setMedia("reel",List.of(),"https://example.com/video.mp4");assertEquals("reel",p.postType);assertNotNull(p.videoUrl);}
}
