package com.greensteps.mobile.util;
/** Approximately one-meter coordinate buckets, independent of display zoom. */
final class MapPinGroups {
 private MapPinGroups(){}
 static String key(double lat,double lng){return Math.round(lat*100000d)+":"+Math.round(lng*100000d);}
}
