package com.greensteps.mobile.domain;

import com.greensteps.mobile.data.model.FullApiModels;
import java.text.NumberFormat;
import java.util.Locale;

public final class WalletForm {
    private WalletForm() {}

    public static FullApiModels.WalletActionRequest parse(String action, String value,
            String target, String bank, String holder) {
        FullApiModels.WalletActionRequest body = new FullApiModels.WalletActionRequest();
        if (!"add_bank".equals(action)) {
            int amount;
            try {
                amount = Integer.parseInt(value.trim());
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("Nhập số nguyên dương hợp lệ.");
            }
            switch (action) {
                case "redeem":
                case "transfer_pts":
                    if (amount <= 0) throw new IllegalArgumentException("Số điểm phải lớn hơn 0.");
                    if ("redeem".equals(action) && amount < 1000)
                        throw new IllegalArgumentException("Đổi voucher từ 1.000 điểm.");
                    body.points = amount;
                    break;
                case "deposit":
                case "withdraw":
                case "transfer":
                    int min = "transfer".equals(action) ? 10000 : 50000;
                    if (amount < min || amount > 20000000)
                        throw new IllegalArgumentException("Số tiền từ " + format(min) + " đến 20.000.000 ₫.");
                    body.amount = amount;
                    break;
                default: throw new IllegalArgumentException("Thao tác không hợp lệ.");
            }
        }
        if ("withdraw".equals(action) || "add_bank".equals(action)) {
            body.bankName = bank.trim();
            body.accountHolder = holder.trim();
            body.bankAccount = target.trim();
            if (!body.bankAccount.matches("[0-9]{6,30}"))
                throw new IllegalArgumentException("Số tài khoản cần từ 6 đến 30 chữ số.");
            if (body.bankName.length() < 2 || body.accountHolder.length() < 2 ||
                    body.bankName.length() > 120 || body.accountHolder.length() > 120)
                throw new IllegalArgumentException("Nhập tên ngân hàng và chủ tài khoản từ 2 đến 120 ký tự.");
        } else if ("transfer".equals(action) || "transfer_pts".equals(action)) {
            body.email = target.trim();
            if (!body.email.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+"))
                throw new IllegalArgumentException("Kiểm tra email người nhận.");
        }
        return body;
    }

    private static String format(int n) {
        return NumberFormat.getIntegerInstance(new Locale("vi", "VN")).format(n);
    }

    public static String review(FullApiModels.WalletActionRequest body) {
        String text = body.amount != null ? format(body.amount) + " ₫"
                : body.points != null ? format(body.points) + " điểm" : "";
        if (body.email != null) text += "\nNgười nhận: " + body.email;
        if (body.bankAccount != null) text += "\n" + body.bankName + "\n" + body.bankAccount + "\n" + body.accountHolder;
        return text.trim();
    }
}
