package com.greensteps.mobile.ui;

import java.math.BigDecimal;
import java.net.URLEncoder;
import java.io.UnsupportedEncodingException;
import java.util.*;

/** Universal Google Maps URL projection of an already-selected route; no network or saved URL. */
final class RouteExportLogic {
    static final int MAX_POINTS=5; // Mobile browser: three waypoints plus origin and destination.
    private static final String BASE="https://www.google.com/maps/dir/?api=1";
    record Point(double lat,double lng){boolean valid(){return MapResultsLogic.coordinates(lat,lng);}}
    record Segment(int startIndex,int endIndex,List<Point> points){Segment{points=com.greensteps.mobile.util.CompatCollections.immutableList(points);}}
    static String travelMode(String mode){
        if(mode==null)return null;
        return switch(mode){case "DRIVE"->"driving";case "WALK"->"walking";case "TWO_WHEELER"->"two-wheeler";case "BICYCLE"->"bicycling";default->null;};
    }
    static List<Segment> split(List<Point> points){
        if(points==null||points.size()<2)throw new IllegalArgumentException("At least two selected points required");
        for(Point point:points)if(point==null||!point.valid())throw new IllegalArgumentException("Invalid coordinate");
        List<Segment> out=new ArrayList<>();
        for(int start=0;start<points.size()-1;){int end=Math.min(start+MAX_POINTS-1,points.size()-1);out.add(new Segment(start,end,points.subList(start,end+1)));start=end;}
        return Collections.unmodifiableList(out);
    }
    private static String coordinate(Point point){return BigDecimal.valueOf(point.lat()).stripTrailingZeros().toPlainString()+","+BigDecimal.valueOf(point.lng()).stripTrailingZeros().toPlainString();}
    private static String encode(String value){try{return URLEncoder.encode(value,"UTF-8");}catch(UnsupportedEncodingException impossible){throw new IllegalStateException(impossible);}}
    static String url(Segment segment,String apiMode){
        String mode=travelMode(apiMode);if(mode==null)throw new IllegalArgumentException("Unsupported travel mode");
        if(segment==null||segment.points().size()<2||segment.points().size()>MAX_POINTS||segment.startIndex()<0||segment.endIndex()-segment.startIndex()!=segment.points().size()-1)throw new IllegalArgumentException("Invalid segment");
        for(Point p:segment.points())if(p==null||!p.valid())throw new IllegalArgumentException("Invalid coordinate");
        List<Point> points=segment.points();StringBuilder out=new StringBuilder(BASE).append("&origin=").append(encode(coordinate(points.get(0))))
            .append("&destination=").append(encode(coordinate(points.get(points.size()-1)))).append("&travelmode=").append(encode(mode));
        if(points.size()>2){StringJoiner waypoints=new StringJoiner("|");for(int i=1;i<points.size()-1;i++)waypoints.add(coordinate(points.get(i)));out.append("&waypoints=").append(encode(waypoints.toString()));}
        if(out.length()>2048)throw new IllegalArgumentException("Maps URL exceeds maximum length");
        return out.toString();
    }
}