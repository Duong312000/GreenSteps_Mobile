package com.greensteps.mobile;

import com.google.gson.Gson;
import com.greensteps.mobile.data.model.CustomerModels;
import com.greensteps.mobile.data.model.FullApiModels;
import com.greensteps.mobile.data.model.ItineraryModels;
import com.greensteps.mobile.domain.BookingStateMachine;

import org.junit.Test;

import java.util.Collections;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class FullModulesDtoTest {
    private final Gson gson = new Gson();

    @Test
    public void transportItem_parsesPriceAndTitle() {
        String json = "{\"id\":\"tr1\",\"route\":\"Đà Lạt - Nha Trang\",\"price\":180000,\"vehicleType\":\"Xe điện\"}";
        FullApiModels.TransportItem item = gson.fromJson(json, FullApiModels.TransportItem.class);
        assertEquals("Đà Lạt - Nha Trang", item.getDisplayTitle());
        assertEquals(180000.0, item.getPriceValue(), 0.01);
    }

    @Test
    public void foodPlaceItem_parsesFallbackTitle() {
        String json = "{\"id\":\"f1\",\"name\":\"Bếp Xanh\",\"destination\":\"Đà Lạt\"}";
        FullApiModels.FoodPlaceItem food = gson.fromJson(json, FullApiModels.FoodPlaceItem.class);
        assertEquals("Bếp Xanh", food.getDisplayName());
    }

    @Test
    public void mapPlaceItem_parsesCoordinates() {
        String json = "{\"id\":\"m1\",\"title\":\"Hồ Xuân Hương\",\"lat\":11.94,\"lng\":108.44}";
        FullApiModels.MapPlaceItem place = gson.fromJson(json, FullApiModels.MapPlaceItem.class);
        assertEquals("Hồ Xuân Hương", place.getDisplayName());
        assertEquals(11.94, place.lat, 0.001);
    }

    @Test
    public void aiChatResponse_extractsBestReply() {
        ItineraryModels.AiChatResponse res = new ItineraryModels.AiChatResponse();
        res.reply = "Gợi ý lịch trình 2N1Đ Đà Lạt";
        assertEquals("Gợi ý lịch trình 2N1Đ Đà Lạt", res.getBestReply());
    }

    @Test
    public void aiChatRequest_carriesHistory() {
        ItineraryModels.AiChatRequest req = new ItineraryModels.AiChatRequest(
                "Xin lịch trình", Collections.singletonList(Collections.singletonMap("role", "user")));
        assertEquals(1, req.history.size());
    }

    @Test
    public void communityPost_parsesAuthorFallback() {
        String json = "{\"id\":\"p1\",\"title\":\"Hành trình xanh\",\"fullname\":\"Minh Anh\",\"likes_count\":5}";
        CustomerModels.CommunityPost post = gson.fromJson(json, CustomerModels.CommunityPost.class);
        assertEquals("Minh Anh", post.getAuthorName());
        assertEquals(Integer.valueOf(5), post.likesCount);
    }

    @Test
    public void securityOverview_parsesActiveSessions() {
        String json = "{\"success\":true,\"email\":\"a@b.com\",\"emailVerified\":true,\"activeSessionsCount\":2}";
        FullApiModels.SecurityOverviewResponse ov = gson.fromJson(json, FullApiModels.SecurityOverviewResponse.class);
        assertTrue(ov.emailVerified);
        assertEquals(2, ov.activeSessionsCount);
    }

    @Test
    public void notificationItem_parsesReadState() {
        String json = "{\"id\":\"n1\",\"title\":\"Xác nhận\",\"message\":\"Đơn đã duyệt\",\"read\":false}";
        FullApiModels.NotificationItem n = gson.fromJson(json, FullApiModels.NotificationItem.class);
        assertFalse(n.read);
    }

    @Test
    public void favoriteItem_parsesDisplayTitle() {
        String json = "{\"id\":\"fv1\",\"type\":\"tour\",\"name\":\"Tour Hội An\"}";
        CustomerModels.FavoriteItem fav = gson.fromJson(json, CustomerModels.FavoriteItem.class);
        assertEquals("Tour Hội An", fav.getDisplayTitle());
    }

    @Test
    public void bookingStateMachine_handlesNullInputsSafely() {
        assertEquals(BookingStateMachine.State.INIT, BookingStateMachine.fromBackend(null, null, null));
        assertFalse(BookingStateMachine.canTransition(null, BookingStateMachine.State.PENDING));
    }
}
