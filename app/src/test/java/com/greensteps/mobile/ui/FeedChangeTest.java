package com.greensteps.mobile.ui;

import com.greensteps.mobile.data.model.CustomerModels.CommunityPost;
import java.util.ArrayList;
import java.util.Arrays;
import org.junit.Test;
import static org.junit.Assert.*;

public class FeedChangeTest {
    @Test public void updatesFilteredRowWithoutLosingOtherPosts() {
        CommunityPost a = new CommunityPost(), b = new CommunityPost();
        a.id="a"; b.id="b"; b.commentsCount=4;
        var all = new ArrayList<>(Arrays.asList(a,b));
        var filtered = new ArrayList<>(Arrays.asList(b));
        assertEquals(0,FeedChange.apply(all,filtered,"b",2,true,false));
        assertEquals(6,b.getCommentsCount());
        assertTrue(b.isSaved);
        assertEquals(0,FeedChange.apply(all,filtered,"b",0,false,true));
        assertTrue(filtered.isEmpty());
        assertEquals(1,all.size());
        assertSame(a,all.get(0));
    }
    @Test public void unsaveDoesNotRemoveFromPublicFeed() {
        CommunityPost a = new CommunityPost();
        a.id="a"; a.isSaved=true;
        var all = new ArrayList<>(Arrays.asList(a));
        var visible = new ArrayList<>(all);
        FeedChange.apply(all,visible,"a",0,false,false);
        assertFalse(a.isSaved);
        assertEquals(1,visible.size());
        assertEquals(1,all.size());
    }
    @Test public void albumPreservesOrderSkippingDuplicatesAndBlanks() {
        CommunityPost p = new CommunityPost();
        p.image = "https://example.org/first";
        p.images = Arrays.asList(null,"",p.image,"https://example.org/second",p.image);
        assertEquals(Arrays.asList(p.image,"https://example.org/second"),p.photoUrls());
    }
}
