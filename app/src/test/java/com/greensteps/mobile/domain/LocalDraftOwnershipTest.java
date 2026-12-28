package com.greensteps.mobile.domain;
import org.junit.Test;
import static org.junit.Assert.*;
public class LocalDraftOwnershipTest {
    @Test public void guestBeforeLinkAndExactLinkedOwnerOnly(){
        assertTrue(LocalDraftOwnership.allows(null,null,null));assertTrue(LocalDraftOwnership.allows(null,null,"A"));
        assertTrue(LocalDraftOwnership.allows(null,"A","A"));assertFalse(LocalDraftOwnership.allows(null,"A",null));assertFalse(LocalDraftOwnership.allows(null,"A","B"));
        assertTrue(LocalDraftOwnership.allows("A","A","A"));assertFalse(LocalDraftOwnership.allows("A","A","B"));
    }
    @Test public void malformedOrConflictingClaimsDenyEveryone(){
        assertFalse(LocalDraftOwnership.allows("A","B","A"));assertFalse(LocalDraftOwnership.allows("A","B","B"));assertFalse(LocalDraftOwnership.allows("","A","A"));
        assertFalse(LocalDraftOwnership.allows(null," ",null));assertFalse(LocalDraftOwnership.allows("A",null,null));
    }
    @Test public void provenanceIsNeverGuessedForHistoricalLinkOrPrivateSource(){
        assertTrue(LocalDraftOwnership.firstGuestLink(null,null));
        assertFalse(LocalDraftOwnership.firstGuestLink("A",null));assertFalse(LocalDraftOwnership.firstGuestLink(null,"A"));assertFalse(LocalDraftOwnership.firstGuestLink("A","A"));
    }
}
