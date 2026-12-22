package com.greensteps.mobile;

import com.greensteps.mobile.domain.BookingStateMachine;
import com.greensteps.mobile.domain.BookingStateMachine.State;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class BookingStateMachineTest {

    @Test
    public void validTransitions_followPaymentRules() {
        assertTrue(BookingStateMachine.canTransition(State.INIT, State.PENDING));
        assertTrue(BookingStateMachine.canTransition(State.PENDING, State.SUCCESS));
        assertTrue(BookingStateMachine.canTransition(State.PENDING, State.FAILED));
        assertTrue(BookingStateMachine.canTransition(State.PENDING, State.EXPIRED));
        assertTrue(BookingStateMachine.canTransition(State.SUCCESS, State.REFUNDED));
    }

    @Test
    public void invalidTransitions_areBlocked() {
        assertFalse(BookingStateMachine.canTransition(State.INIT, State.SUCCESS));
        assertFalse(BookingStateMachine.canTransition(State.EXPIRED, State.SUCCESS));
        assertFalse(BookingStateMachine.canTransition(State.FAILED, State.PENDING));
        assertFalse(BookingStateMachine.canTransition(State.REFUNDED, State.SUCCESS));
    }

    @Test
    public void backendStatusMapping_matchesSepayController() {
        assertEquals(State.SUCCESS, BookingStateMachine.fromBackend("deposit", "deposit_paid", "succeeded"));
        assertEquals(State.PENDING, BookingStateMachine.fromBackend("pending", "pending", "pending"));
        assertEquals(State.EXPIRED, BookingStateMachine.fromBackend("rejected", "expired", null));
        assertEquals(State.REFUNDED, BookingStateMachine.fromBackend("refunded", "refunded", null));
        assertEquals(State.FAILED, BookingStateMachine.fromBackend("rejected", "failed", "void"));
    }
}
