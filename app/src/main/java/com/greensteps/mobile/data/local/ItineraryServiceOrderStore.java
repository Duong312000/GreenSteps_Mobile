package com.greensteps.mobile.data.local;

import android.content.Context;

/** The device remembers an order ID only after the server creates it. Payment state always comes from the order screen. */
public final class ItineraryServiceOrderStore {
    public record Link(String bookingId,String actualDate){}
    private final TripHubCache cache;
    private final String scope;
    public ItineraryServiceOrderStore(Context context){
        cache=new TripHubCache(context);
        SessionManager session=new SessionManager(context);
        scope=session.isLoggedIn()?"itinerary-order:"+session.getUserId():"itinerary-order:guest";
    }
    private String key(String tripId,String serviceId,String date){return tripId+"\n"+serviceId+"\n"+date;}
    public Link lookup(String tripId,String serviceId,String date){
        if(tripId==null||tripId.isBlank()||serviceId==null||date==null)return null;
        return cache.read(scope,key(tripId,serviceId,date),Link.class);
    }
    public void remember(String tripId,String serviceId,String date,String bookingId){
        if(tripId==null||tripId.isBlank()||serviceId==null||date==null||bookingId==null||bookingId.isBlank())return;
        cache.write(scope,key(tripId,serviceId,date),new Link(bookingId,date));
    }
}