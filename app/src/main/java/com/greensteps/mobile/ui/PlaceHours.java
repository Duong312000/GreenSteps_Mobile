package com.greensteps.mobile.ui;

import android.view.View;
import android.widget.TextView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.greensteps.mobile.data.model.FullApiModels.MapPlaceItem;
import java.util.ArrayList;
import java.util.List;

final class PlaceHours {
    private PlaceHours() {}

    static List<String> schedule(MapPlaceItem place) {
        List<String> days = new ArrayList<>();
        if (place.weekdayText != null) for (String line : place.weekdayText) {
            if (line != null && !line.trim().isEmpty()) days.add(line.trim());
        }
        return days;
    }

    static String question(MapPlaceItem place) {
        List<String> lines = schedule(place);
        String question = "Nên ghé " + place.getDisplayName() + " vào buổi nào?";
        if (lines.isEmpty()) return question + " Mình chưa có giờ mở cửa, đừng đoán giờ cụ thể.";
        if (lines.size() == 7) {
            var days = new java.util.HashSet<String>();
            var hours = new java.util.HashSet<String>();
            for (String line : lines) {
                int split = line.indexOf(": ");
                if (split <= 0) continue;
                days.add(line.substring(0,split));
                hours.add(line.substring(split+2));
            }
            if (days.size() == 7 && hours.size() == 1)
                return question + " Theo Google Places, giờ mỗi ngày là " + hours.iterator().next() + ".";
        }
        return question + " Chỉ gợi ý trong giờ mở cửa theo Google Places.\n" + lines.stream().collect(java.util.stream.Collectors.joining("\n"));
    }

    static void bind(TextView link, MapPlaceItem place) {
        List<String> days = schedule(place);
        String status = place.hours == null ? "" : place.hours.trim();
        link.setOnClickListener(null);
        link.setClickable(!days.isEmpty());
        link.setVisibility(days.isEmpty() && status.isEmpty() ? View.GONE : View.VISIBLE);
        if (days.isEmpty()) {
            link.setText(status);
            return;
        }
        link.setText(status.isEmpty() ? "Giờ mở cửa  ›" : status + "  ·  Xem giờ  ›");
        link.setOnClickListener(v -> new MaterialAlertDialogBuilder(v.getContext())
                .setTitle(place.getDisplayName())
                .setMessage(days.stream().collect(java.util.stream.Collectors.joining("\n\n")) + "\n\nNguồn Google Places. Giờ có thể thay đổi vào ngày lễ.")
                .setPositiveButton("Đóng", null).show());
    }
}
