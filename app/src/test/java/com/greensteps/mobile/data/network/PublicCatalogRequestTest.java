package com.greensteps.mobile.data.network;
import org.junit.Test;
import static org.junit.Assert.*;
public class PublicCatalogRequestTest {
    @Test public void anonymousOnlyForExplicitPublicGetEndpoints(){
        assertTrue(AuthInterceptor.isPublicCatalog("GET","/api/tours",null));
        assertTrue(AuthInterceptor.isPublicCatalog("GET","/api/services/search",null));
        assertFalse(AuthInterceptor.isPublicCatalog("GET","/api/tours","user"));
        assertFalse(AuthInterceptor.isPublicCatalog("GET","/api/tours/recommendations/user",null));
        assertFalse(AuthInterceptor.isPublicCatalog("POST","/api/services",null));
        assertFalse(AuthInterceptor.isPublicCatalog("GET","/api/bookings",null));
    }
}