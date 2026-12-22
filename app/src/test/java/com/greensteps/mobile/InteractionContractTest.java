package com.greensteps.mobile;

import com.google.gson.Gson;
import com.greensteps.mobile.data.model.BookingModels;
import com.greensteps.mobile.data.model.FullApiModels;
import com.greensteps.mobile.domain.WalletForm;
import org.junit.Test;
import static org.junit.Assert.*;

public class InteractionContractTest {
    private final Gson gson = new Gson();

    @Test public void bankLinkHasNoMoneyAndPreservesLeadingZero() {
        var body = WalletForm.parse("add_bank", "", "00123456", "Bank A", "Nguyen A");
        assertEquals("00123456", body.bankAccount);
        assertEquals("Bank A", body.bankName);
        assertEquals("Nguyen A", body.accountHolder);
        assertFalse(gson.toJson(body).contains("amount"));
        assertFalse(gson.toJson(body).contains("points"));
    }

    @Test public void transferHasOnlyAmountAndEmail() {
        var body = WalletForm.parse("transfer", "10000", " test@example.org ", "", "");
        assertEquals("test@example.org", body.email);
        assertEquals(Integer.valueOf(10000), body.amount);
        assertNull(body.points);
        assertTrue(WalletForm.review(body).contains(body.email));
    }

    @Test public void pointsAreNotMoney() {
        var body = WalletForm.parse("transfer_pts", "3", "recipient@example.org", "", "");
        assertNull(body.amount);
        assertEquals(Integer.valueOf(3), body.points);
        assertTrue(WalletForm.review(body).contains("3 điểm"));
        assertEquals(Integer.valueOf(1000), WalletForm.parse("redeem","1000","","","").points);
    }

    @Test public void rejectInvalidInputs() {
        for (String[] row : new String[][] {
            {"deposit","49999",""}, {"deposit","20000001",""}, {"transfer","10000","bad"},
            {"transfer","9999","a@b.vn"}, {"withdraw","80000","123"}, {"redeem","999",""},
            {"transfer_pts","0","a@b.vn"}, {"redeem","1.2",""}, {"deposit","",""},
            {"add_bank","","00001234"}, {"deposit","9999999999999",""}
        }) {
            try {
                WalletForm.parse(row[0],row[1],row[2],"","");
                fail(row[0]);
            } catch (IllegalArgumentException expected) { assertNotNull(expected.getMessage()); }
        }
    }

    @Test public void requestUsesServerDateChangeFields() {
        var detail = gson.fromJson("{'success':true,'booking':{'id':'B1','type':'tour','tour_name':'Da Lat','booking_date':'2027-01-10'}}",BookingModels.DetailResponse.class);
        assertEquals("Da Lat", detail.booking.getDisplayTitle());
        var req = new FullApiModels.ChangeRequestCreate(detail.booking,"2027-01-15","move");
        assertEquals("B1",req.booking_id);
        assertEquals("tour",req.booking_type);
        assertEquals("date_change",req.type);
        assertEquals("2027-01-15",req.new_content.get("date"));
        assertEquals("2027-01-10",req.old_content.get("date"));
    }

    @Test public void lookupRequiresAnExactMatch() {
        var item = gson.fromJson("{'success':true,'bookings':[{'id':'B1','phone':'01234567','email':'a@example.org'}]}",BookingModels.LookupResponse.class).bookings.get(0);
        assertTrue(item.matches("B1"));
        assertTrue(item.matches("A@example.org"));
        assertTrue(item.matches("012 345 67"));
        assertFalse(item.matches("012"));
        assertFalse(item.matches(""));
    }

    @Test public void cancelledDepositCannotAppearConfirmed() {
        var b = new BookingModels.BookingItem();
        b.status = "rejected";
        b.paymentStatus = "deposit_paid";
        b.escrowStatus = "refunded";
        assertEquals("Đã hoàn tiền",b.displayStatus());
        b.escrowStatus = "released";
        assertFalse(b.displayStatus().equals("Đã xác nhận"));
        b.status = "deposit";
        b.operationStatus = "completed";
        assertFalse(b.editable());
        assertEquals("Hoàn thành",b.displayStatus());
    }

    @Test public void finalAndReleasedOrdersCannotBeCancelled() {
        var item = new BookingModels.BookingItem();
        item.status = "pending";
        assertTrue(item.canCancel());
        item.status = "deposit";
        item.escrowStatus = "holding";
        assertTrue(item.canCancel());
        item.escrowStatus = "released";
        assertFalse(item.canCancel());
        for (String state : new String[]{"rejected","completed","refunded","cancelled"}) {
            item.status = state;
            assertFalse(item.editable());
            assertFalse(item.canCancel());
        }
    }
}
