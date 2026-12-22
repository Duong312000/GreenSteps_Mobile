package com.greensteps.mobile;

import com.google.gson.Gson;
import com.greensteps.mobile.data.model.CustomerModels.ValidateVoucherResponse;
import com.greensteps.mobile.data.model.FullApiModels.ChallengeResponse;
import com.greensteps.mobile.data.model.FullApiModels.QuoteResponse;
import com.greensteps.mobile.data.model.WalletModels.WalletOverviewResponse;
import org.junit.Test;
import static org.junit.Assert.*;

public class CheckoutAndChallengeTest {
    private final Gson gson = new Gson();

    @Test public void quoteSeparatesTotalFromDeposit() {
        QuoteResponse quote = gson.fromJson("{'success':true,'pricing':{'total':790000,'amountDueNow':237000,'deposit':237000,'remaining':553000}}", QuoteResponse.class);
        assertEquals(237000, quote.amounts().payable(), .01);
        assertEquals(790000, quote.amounts().total, .01);
    }

    @Test public void fullPaymentTakesPrecedenceOverDeposit() {
        QuoteResponse quote = gson.fromJson("{'pricing':{'total':800000,'amountDueNow':800000,'deposit':100000}}", QuoteResponse.class);
        assertEquals(800000, quote.amounts().payable(), .01);
        assertEquals(500000, gson.fromJson("{'total':500000}", QuoteResponse.class).amounts().payable(), .01);
    }

    @Test public void invalidQuoteDoesNotBecomeFreeCheckout() {
        assertNull(new QuoteResponse().amounts().payable());
        assertNull(gson.fromJson("{'pricing':{'total':1000,'amountDueNow':1200}}", QuoteResponse.class).amounts().payable());
    }

    @Test public void calculateFixedOrPercentDiscountOnPayableOnly() {
        assertEquals(23700, gson.fromJson("{'discount':10}", ValidateVoucherResponse.class).estimate(237000), .01);
        assertEquals(15000, gson.fromJson("{'discount_amount':15000}", ValidateVoucherResponse.class).estimate(237000), .01);
        assertEquals(4000, gson.fromJson("{'discountAmount':15000}", ValidateVoucherResponse.class).estimate(4000), .01);
    }

    @Test public void walletDistinguishesAvailableFromReservedFunds() {
        WalletOverviewResponse data = gson.fromJson("{'wallet':{'balance':40000,'total_balance':65000,'reserved_balance':25000,'green_points':20}}", WalletOverviewResponse.class);
        assertEquals(40000, data.wallet.balance, .01);
        assertEquals(20, data.wallet.greenPoints, .01);
    }

    @Test public void weeklyChallengeUsesServerRewardsAndMembership() {
        ChallengeResponse task = gson.fromJson("{'id':'week','badge':'Mầm xanh','hashtag':'#Eco','points':60,'leaderboard':[{'name':'An','points':15}]}", ChallengeResponse.class);
        assertEquals("Eco", task.tag());
        assertTrue(task.canJoin());
        assertEquals("60 điểm · Mầm xanh", task.reward());
        assertTrue(task.standings().contains("An  ·  15 điểm"));
        task.joined = true;
        assertFalse(task.canJoin());
    }

    @Test public void missingRewardsAreNotInvented() {
        ChallengeResponse task = new ChallengeResponse();
        assertEquals("", task.reward());
        assertEquals("", task.standings());
        assertFalse(task.canJoin());
    }
}
