package com.greensteps.mobile.data.model;
import java.util.Locale;
/** Contact fields needed for guest receipts; never sent until an explicit checkout action. */
public record GuestContact(String name,String email,String phone){
 public GuestContact { name=name==null?"":name.trim();email=email==null?"":email.trim().toLowerCase(Locale.ROOT);phone=phone==null?"":phone.trim(); }
 public boolean validName(){return name.length()>=2&&name.length()<=120;}
 public boolean validEmail(){return email.length()<=254&&email.matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+");}
 public boolean validPhone(){return phone.matches("[+0-9 ()-]+")&&phone.replaceAll("[^0-9]","").length()>=8&&phone.replaceAll("[^0-9]","").length()<=15;}
 public boolean valid(){return validName()&&validEmail()&&validPhone();}
}
