package com.greensteps.mobile.ui;

import com.greensteps.mobile.data.model.CustomerModels.CommunityPost;
import java.util.List;

final class FeedChange {
    private FeedChange() {}

    static int apply(List<CommunityPost> all, List<CommunityPost> visible, String id,
                     int commentsAdded, Boolean saved, boolean savedOnly) {
        if (id == null) return -1;
        for (int i = 0; i < all.size(); i++) {
            CommunityPost post = all.get(i);
            if (!id.equals(post.id)) continue;
            int index = visible.indexOf(post);
            if (commentsAdded > 0) post.comments = post.getCommentsCount() + commentsAdded;
            if (saved != null) post.isSaved = saved;
            if (savedOnly && Boolean.FALSE.equals(saved)) {
                all.remove(i);
                if (index >= 0) visible.remove(index);
            }
            return index;
        }
        return -1;
    }
}
