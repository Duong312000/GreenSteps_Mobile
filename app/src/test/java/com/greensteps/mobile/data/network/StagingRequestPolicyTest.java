package com.greensteps.mobile.data.network;

import org.junit.Test;
import static org.junit.Assert.*;

public class StagingRequestPolicyTest {
    @Test public void onlyExplicitHttpsOriginIsAllowed(){
        assertTrue(StagingRequestPolicy.sameOrigin("https","stage.example",443,"https","stage.example",443));
        assertFalse(StagingRequestPolicy.sameOrigin("http","stage.example",443,"https","stage.example",443));
        assertFalse(StagingRequestPolicy.sameOrigin("https","greensteps-backend.vercel.app",443,"https","stage.example",443));
        assertFalse(StagingRequestPolicy.sameOrigin("https","stage.example",444,"https","stage.example",443));
    }
    @Test public void unconfiguredVariantNeverConnects(){
        assertFalse(StagingRequestPolicy.isRequestAllowed(false,false,"GET","/api/tours"));
        assertFalse(StagingRequestPolicy.isRequestAllowed(false,true,"POST","/api/bookings"));
    }
    @Test public void configuredStagingIsReadOnlyExceptQuotes(){
        assertTrue(StagingRequestPolicy.isRequestAllowed(true,false,"GET","/api/tours"));
        assertTrue(StagingRequestPolicy.isRequestAllowed(true,false,"POST","/api/bookings/quote"));
        assertTrue(StagingRequestPolicy.isRequestAllowed(true,false,"POST","/api/guest-itineraries/quote"));
        assertTrue(StagingRequestPolicy.isRequestAllowed(true,false,"POST","/api/guest-services/quote"));
        assertTrue(StagingRequestPolicy.isRequestAllowed(true,false,"POST","/api/transport/pilot/quote"));
        assertTrue(StagingRequestPolicy.isRequestAllowed(true,false,"POST","/api/guest-bundles/quote"));
        assertFalse(StagingRequestPolicy.isRequestAllowed(true,false,"POST","/api/guest-bundles/checkout"));
        assertFalse(StagingRequestPolicy.isRequestAllowed(true,false,"POST","/api/transport/pilot/checkout"));
        for(String endpoint:new String[]{"/api/bookings","/api/guest-itineraries/checkout","/api/guest-services/checkout","/api/payments/sepay/create","/api/wallet/pay","/api/bookings/cancel","/api/bookings/request-refund"}){
            assertFalse(endpoint,StagingRequestPolicy.isRequestAllowed(true,false,"POST",endpoint));
        }
        assertFalse(StagingRequestPolicy.isRequestAllowed(true,false,"DELETE","/api/itineraries/x"));
    }
    @Test public void sandboxWritesAreExplicitlyOptIn(){
        assertTrue(StagingRequestPolicy.isRequestAllowed(true,true,"POST","/api/guest-itineraries/checkout"));
        assertFalse(StagingRequestPolicy.isRequestAllowed(false,true,"POST","/api/guest-itineraries/checkout"));
    }
}
