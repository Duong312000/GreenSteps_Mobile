package com.greensteps.mobile.data.model;

import com.google.gson.annotations.SerializedName;

public final class WalletModels {
    public static class WalletOverviewResponse {
        public boolean success;
        public WalletDto wallet;
        public Double balance;
        public Double points;
    }

    public static class WalletDto {
        public Boolean registered;
        @SerializedName("available_balance") public Double availableBalance;
        public Double balance;
        @SerializedName("green_points")
        public Double greenPoints;
        public String status;
    }
}
