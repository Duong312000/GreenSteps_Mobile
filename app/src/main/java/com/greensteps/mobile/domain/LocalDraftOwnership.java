package com.greensteps.mobile.domain;

/** A linked local draft belongs to the linking account even in legacy rows
 * written before private_owner was persisted. Conflicting/blank claims deny. */
public final class LocalDraftOwnership {
    private LocalDraftOwnership(){}
    public static boolean allows(String privateOwner,String linkedOwner,String activeAccount){
        if(privateOwner!=null&&privateOwner.trim().isEmpty()||linkedOwner!=null&&linkedOwner.trim().isEmpty())return false;
        if(privateOwner!=null&&linkedOwner!=null&&!privateOwner.equals(linkedOwner))return false;
        String owner=privateOwner!=null?privateOwner:linkedOwner;
        return owner==null||owner.equals(activeAccount);
    }
    public static boolean firstGuestLink(String privateOwner,String linkedOwner){
        return privateOwner==null&&linkedOwner==null;
    }
}
