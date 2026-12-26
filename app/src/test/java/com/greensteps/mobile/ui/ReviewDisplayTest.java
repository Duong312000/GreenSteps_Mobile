package com.greensteps.mobile.ui;

import com.google.gson.Gson;
import com.greensteps.mobile.data.model.CustomerModels.ReviewItem;
import org.junit.Test;
import static org.junit.Assert.*;

public class ReviewDisplayTest {
    @Test public void displaysServerFields() {
        var review = new Gson().fromJson("{'user':{'fullname':'An'},'rating':4,'text':'Đi bộ quanh hồ'}",ReviewItem.class);
        assertEquals("An",review.getAuthor());
        assertEquals("Đi bộ quanh hồ",review.getBody());
    }

    @Test public void supportsOlderResponses() {
        var review = new Gson().fromJson("{'user':null,'username':'Minh','text':' ','comment':'Khá đẹp'}",ReviewItem.class);
        assertEquals("Minh",review.getAuthor());
        assertEquals("Khá đẹp",review.getBody());
    }
}
