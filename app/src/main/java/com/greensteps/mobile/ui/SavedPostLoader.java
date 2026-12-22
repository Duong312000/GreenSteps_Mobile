package com.greensteps.mobile.ui;

import android.content.Context;
import androidx.annotation.NonNull;
import com.greensteps.mobile.data.model.CustomerModels.CommunityPost;
import com.greensteps.mobile.data.network.ApiClient;
import java.util.List;
import java.util.function.IntConsumer;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

final class SavedPostLoader {
    private SavedPostLoader() {}

    static void resolve(Context context, CommunityPost saved, List<CommunityPost> rows, IntConsumer changed) {
        ApiClient.get(context).getCommunityPostById(saved.itemId).enqueue(new Callback<>() {
            private void update(CommunityPost post) {
                int index = rows.indexOf(saved);
                if (index < 0) return;
                saved.fetching = false;
                if (post == null || post.id == null) saved.text = "Không tải được bài viết. Chạm để thử lại.";
                else {
                    post.isSaved = true;
                    rows.set(index, post);
                }
                changed.accept(index);
            }

            @Override public void onResponse(@NonNull Call<CommunityPost> call, @NonNull Response<CommunityPost> response) {
                update(response.isSuccessful() ? response.body() : null);
            }

            @Override public void onFailure(@NonNull Call<CommunityPost> call, @NonNull Throwable error) {
                update(null);
            }
        });
    }
}
