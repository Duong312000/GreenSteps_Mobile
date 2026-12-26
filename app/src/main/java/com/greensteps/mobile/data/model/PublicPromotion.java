package com.greensteps.mobile.data.model;
import java.util.*;
public class PublicPromotion {
 public String id,offer_id,campaign_id,name,type,code,discount_type,start_at,end_at;
 public double discount_value; public int used_count,claimed_count,usage_limit; public Service service;
 public static class Service {public String id,name,destination,type,image; public double cost;}
 public static class Response {public List<PublicPromotion> items;}
 public String key(){return offer_id!=null?offer_id:id;}
 public String campaign(){return campaign_id!=null?campaign_id:id;}
 public int remaining(){return Math.max(0,usage_limit-Math.max(used_count,"voucher".equals(type)?claimed_count:0));}
 public boolean current(long now){if(service==null||service.id==null||service.cost<=0||discount_value<=0||remaining()==0||!("voucher".equals(type)||"flash_sale".equals(type)))return false;try{return dateMillis(end_at)>now&&(start_at==null||dateMillis(start_at)<=now);}catch(Exception e){return false;}}
 private static long dateMillis(String value) throws java.text.ParseException { for(String pattern:new String[]{"yyyy-MM-dd'T'HH:mm:ss.SSSXXX","yyyy-MM-dd'T'HH:mm:ssXXX"}){java.text.SimpleDateFormat f=new java.text.SimpleDateFormat(pattern,Locale.US);f.setLenient(false);try{return f.parse(value).getTime();}catch(Exception ignored){}}throw new java.text.ParseException("Invalid date",0);}
 public double price(){return Math.max(0,"fixed".equals(discount_type)?service.cost-discount_value:service.cost*(1-discount_value/100));}
 public String category(){String t=service==null||service.type==null?"":service.type.toLowerCase(Locale.ROOT);return t.matches(".*(stay|lodg|accommodation).*")?"stay":t.matches(".*(transport|vehicle).*")?"transport":"trip";}
 public boolean matches(String category,String destination,String type,long now){return current(now)&&(category.isEmpty()||category().equals(category))&&(type.isEmpty()||type.equals(this.type))&&(destination.isEmpty()||destination.equals(service.destination));}
}
