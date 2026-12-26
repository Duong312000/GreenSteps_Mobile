package com.greensteps.mobile.ui;

import com.greensteps.mobile.data.model.CustomerModels.CommunityPost;
import java.util.*;
import java.util.regex.*;

final class PostTopics {
    private static final Pattern TAG = Pattern.compile("(?<![\\p{L}\\p{N}_])#([\\p{L}\\p{M}\\p{N}_]+)");
    static Map<String,String> of(CommunityPost post) {
        Map<String,String> tags = new LinkedHashMap<>();
        if (post.hashtags != null) for (String value : post.hashtags) {
            if (value != null) add(tags, value);
        }
        Matcher matcher = TAG.matcher(Objects.toString(post.getDisplayText(), ""));
        while (matcher.find()) add(tags, matcher.group(1));
        return tags;
    }

    static String key(String value) {
        return java.text.Normalizer.normalize(value.trim().replaceFirst("^#+", ""), java.text.Normalizer.Form.NFC)
                .toLowerCase(Locale.ROOT);
    }

    private static void add(Map<String,String> tags, String value) {
        String key = key(value);
        if (!key.isEmpty()) tags.putIfAbsent(key, "#" + value.trim().replaceFirst("^#+", ""));
    }
}
