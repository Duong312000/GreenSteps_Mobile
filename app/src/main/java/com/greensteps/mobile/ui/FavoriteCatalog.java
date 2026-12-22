package com.greensteps.mobile.ui;

import android.content.Context;
import androidx.annotation.NonNull;
import com.greensteps.mobile.data.model.CustomerModels;
import com.greensteps.mobile.data.network.ApiClient;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

final class FavoriteCatalog {
    private FavoriteCatalog() {}

    static void load(Context context, Consumer<List<CustomerModels.FavoriteItem>> done) {
        page(context.getApplicationContext(), 1, new ArrayList<>(), done);
    }

    private static void page(Context app, int page, List<CustomerModels.FavoriteItem> items,
                             Consumer<List<CustomerModels.FavoriteItem>> done) {
        ApiClient.get(app).favoritePage(page).enqueue(new Callback<>() {
            @Override public void onResponse(@NonNull Call<CustomerModels.FavoritesResponse> call,
                                             @NonNull Response<CustomerModels.FavoritesResponse> response) {
                CustomerModels.FavoritesResponse body = response.body();
                if (!response.isSuccessful() || body == null || body.getList() == null) {
                    done.accept(null);
                    return;
                }
                items.addAll(body.getList());
                if (!body.getList().isEmpty() && items.size() < body.total)
                    page(app, page+1, items, done);
                else done.accept(items);
            }

            @Override public void onFailure(@NonNull Call<CustomerModels.FavoritesResponse> call, @NonNull Throwable t) {
                done.accept(null);
            }
        });
    }
}