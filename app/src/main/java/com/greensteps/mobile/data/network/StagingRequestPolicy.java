package com.greensteps.mobile.data.network;

import java.util.Locale;

/** Fail closed on staging, independent of the calling screen or authentication state. */
final class StagingRequestPolicy {
    private StagingRequestPolicy(){}
    static boolean sameOrigin(String scheme,String host,int port,String expectedScheme,String expectedHost,int expectedPort){
        return "https".equalsIgnoreCase(scheme)&&"https".equalsIgnoreCase(expectedScheme)
                &&host!=null&&host.equalsIgnoreCase(expectedHost)&&port==expectedPort;
    }
    static boolean isRequestAllowed(boolean configured,boolean sandboxWrites,String method,String path){
        if(!configured||method==null||path==null)return false;
        String verb=method.toUpperCase(Locale.ROOT);
        if("GET".equals(verb)||"HEAD".equals(verb)||"OPTIONS".equals(verb))return true;
        if(sandboxWrites)return true;
        // Existing checkout quote APIs are read-only previews, although their HTTP method is POST.
        return "POST".equals(verb)&&("/api/bookings/quote".equals(path)||"/api/guest-itineraries/quote".equals(path)||"/api/guest-services/quote".equals(path)||"/api/transport/pilot/quote".equals(path)||"/api/guest-bundles/quote".equals(path));
    }
}
