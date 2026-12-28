package com.greensteps.mobile.ui;
import org.junit.Test;
import static org.junit.Assert.*;
public class CheckoutAmountsTest {
    @Test public void normalDeposit(){var a=new CheckoutAmounts(2590000,777000,0);assertEquals(777000,a.due(),0);assertEquals(1813000,a.later(),0);}
    @Test public void fullPaymentHasZeroRemaining(){var a=new CheckoutAmounts(200000,200000,0);assertEquals(0,a.later(),0);assertFalse(a.partial());}
    @Test public void interimVoucherMatchesServerRemainingRule(){var a=new CheckoutAmounts(200000,60000,10000);assertEquals(50000,a.due(),0);assertEquals(150000,a.later(),0);}
    @Test public void discountsNeverExceedDue(){var a=new CheckoutAmounts(200000,60000,90000);assertEquals(0,a.due(),0);assertEquals(200000,a.later(),0);}
}
