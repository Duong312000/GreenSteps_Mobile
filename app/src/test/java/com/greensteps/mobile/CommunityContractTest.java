package com.greensteps.mobile;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.greensteps.mobile.data.model.CustomerModels;
import com.greensteps.mobile.data.model.FullApiModels;
import org.junit.Test;
import static org.junit.Assert.*;

public class CommunityContractTest {
    private final Gson gson = new Gson();

    @Test public void commentsAreAnArrayWithNestedAuthorAndReplies() {
        String payload = "[{'user':{'fullname':'An'},'text':'Xin chào','replies':[{'text':'Chào An'}]}]";
        FullApiModels.CommentItem[] rows = gson.fromJson(payload, FullApiModels.CommentItem[].class);
        assertEquals("An", rows[0].displayAuthor());
        assertEquals("Xin chào", rows[0].content);
        assertEquals("Chào An", rows[0].replies.get(0).content);
    }

    @Test public void newCommentIncludesParentOnlyForReplies() {
        JsonObject root = gson.toJsonTree(new FullApiModels.AddCommentRequest("Bài hay")).getAsJsonObject();
        assertEquals("Bài hay", root.get("text").getAsString());
        assertFalse(root.has("parentCommentId"));
        JsonObject reply = gson.toJsonTree(new FullApiModels.AddCommentRequest("Cảm ơn", "abc")).getAsJsonObject();
        assertEquals("abc", reply.get("parentCommentId").getAsString());
    }

    @Test public void communityPostKeepsMediaSeparateFromBody() {
        JsonObject post = gson.toJsonTree(new CustomerModels.CreatePostRequest("Đà Lạt","Một ngày đẹp trời","/photo.jpg")).getAsJsonObject();
        assertEquals("Đà Lạt\nMột ngày đẹp trời", post.get("text").getAsString());
        assertEquals("/photo.jpg", post.get("image").getAsString());
    }

    @Test public void savedPostReferencesTheOriginalId() {
        CustomerModels.CommunityPost ref = gson.fromJson("{'id':'save1','type':'post','itemId':'original'}", CustomerModels.CommunityPost.class);
        assertEquals("original", ref.itemId);
    }
}
