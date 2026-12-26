package com.greensteps.mobile.ui;

final class PostCity {
    private PostCity() {}
    static boolean matches(String city, String address) {
        String key = ExploreFilters.normalize(city);
        if (key.isEmpty() || address == null) return false;
        String[] parts = address.split(",");
        for (int i = parts.length > 1 ? 1 : 0; i < parts.length; i++) {
            String area = ExploreFilters.normalize(parts[i]).replaceFirst("^(thanh pho |tp[.]? )", "");
            if (area.equals(key) || area.endsWith(" - " + key)) return true;
        }
        return false;
    }
}
