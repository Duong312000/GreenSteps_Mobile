package com.greensteps.mobile.ui;

import com.greensteps.mobile.data.model.CustomerModels.CommunityPost;
import java.util.Arrays;
import org.junit.Test;
import static org.junit.Assert.*;

public class PostTopicsTest {
    @Test public void includesAllTopicsOnce() {
        var post = new CommunityPost();
        post.hashtags = Arrays.asList("#ĐàLạt", "Cafe", "Phố", "XeĐạp", null);
        post.content = "Đi #đàlạt, #Cafe và #Biển!";
        var tags = PostTopics.of(post);
        assertEquals(5, tags.size());
        assertTrue(tags.containsKey("xeđạp"));
        assertTrue(tags.containsKey("biển"));
    }

    @Test public void excludesPartialMatchesAndUrlFragments() {
        var post = new CommunityPost();
        post.content = "https://example.org/page#section #DuLichXanh";
        assertFalse(PostTopics.of(post).containsKey("dulich"));
        assertFalse(PostTopics.of(post).containsKey("section"));
    }
}
