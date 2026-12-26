package com.greensteps.mobile.ui;

import com.greensteps.mobile.data.model.CustomerModels.*;
import com.google.gson.Gson;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class ReviewStatsTest {
    @Test public void countsOnlyValidScores() {
        List<ReviewItem> reviews = new ArrayList<>();
        for (Integer rating : new Integer[]{1,5,4,5,null,0,6}) {
            ReviewItem r = new ReviewItem();
            r.rating = rating;
            reviews.add(r);
        }
        ReviewStats stats = new ReviewStats(reviews);
        assertTrue(stats.canFilter(reviews.size()));
        assertFalse(new ReviewStats(Arrays.asList(reviews.get(1),reviews.get(3))).canFilter(2));
        assertEquals(4,stats.rated());
        assertEquals(2,stats.count(5));
        assertEquals("3,75",stats.average());
        assertEquals("",new ReviewStats(Collections.emptyList()).average());
    }

    @Test public void sendsTextForBothTargets() {
        for (PostReviewRequest request : new PostReviewRequest[]{
                new PostReviewRequest("T",null,4,"Tốt"),
                new PostReviewRequest(null,"S",5,"Tốt")}) {
            var json = new Gson().toJsonTree(request).getAsJsonObject();
            assertEquals("Tốt",json.get("text").getAsString());
            assertFalse(json.has("comment"));
        }
    }
}
