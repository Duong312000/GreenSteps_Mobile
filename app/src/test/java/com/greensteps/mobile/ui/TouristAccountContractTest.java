package com.greensteps.mobile.ui;

import com.google.gson.Gson;
import com.greensteps.mobile.data.model.AuthModels;
import com.greensteps.mobile.data.model.CustomerModels;
import org.junit.Test;
import static org.junit.Assert.*;

public class TouristAccountContractTest {
    @Test public void textEditDoesNotReplaceCommunityAttachments() {
        var json = new Gson().toJsonTree(new CustomerModels.UpdateCommunityPostRequest(" Travel ", "Da Lat", java.util.List.of("nature"))).getAsJsonObject();
        assertEquals("Travel", json.get("text").getAsString());
        assertFalse(json.has("images"));
        assertFalse(json.has("videoUrl"));
        assertFalse(json.has("itineraryId"));
    }

    @Test public void profileReadsAvatarAndPersonalFields() {
        var dto=new Gson().fromJson("{\"id\":\"u1\",\"avatar\":\"https://example.test/photo.jpg\",\"dob\":\"2000-01-01\",\"address\":\"Da Lat\"}",AuthModels.UserDto.class);
        assertEquals("https://example.test/photo.jpg",dto.avatarUrl);
        assertEquals("2000-01-01",dto.dob);
        assertEquals("Da Lat",dto.address);
    }

    @Test public void updateProfileKeepsDateWhenChangingAvatar() {
        var request=new CustomerModels.UpdateProfileRequest("Name","123");
        request.dob="2000-01-01";
        request.avatarUrl="https://example.test/photo.jpg";
        var json=new Gson().toJsonTree(request).getAsJsonObject();
        assertEquals("2000-01-01",json.get("dob").getAsString());
        assertEquals("https://example.test/photo.jpg",json.get("avatarUrl").getAsString());
        assertFalse(json.has("role"));
        assertFalse(json.has("email"));
    }
}
