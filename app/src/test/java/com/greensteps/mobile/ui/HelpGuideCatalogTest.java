package com.greensteps.mobile.ui;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;
public class HelpGuideCatalogTest {
 @Test public void mirroredWebArticlesAndTopics(){
   assertEquals(6,HelpGuideCatalog.TOPICS.length);
   Set<String> expected=Set.of("dat-tour-tren-greensteps","tra-cuu-booking","thanh-toan-booking","huy-booking-va-hoan-tien","tao-lich-trinh-ai-planner","chinh-sua-lich-trinh","cap-nhat-thong-tin-tai-khoan","kiem-tra-diem-xanh","doi-diem-xanh-lay-uu-dai");
   Set<String> unique=new HashSet<>();
   for(var article:HelpGuideCatalog.ARTICLES){assertTrue(unique.add(article.slug));assertTrue(article.sections.length>0);assertTrue(Arrays.stream(HelpGuideCatalog.TOPICS).anyMatch(t->t.id.equals(article.topicId)));}
   assertTrue(unique.containsAll(expected));assertEquals(18,unique.size());
 }
 @Test public void topicAndVietnameseSearch(){assertEquals(2,HelpGuideCatalog.search("","booking").size());assertTrue(HelpGuideCatalog.search("tra cuu","booking").stream().anyMatch(a->a.slug.equals("tra-cuu-booking")));assertTrue(HelpGuideCatalog.search("impossible123","").isEmpty());}
 private void finds(String query,String slug){assertTrue(query,HelpGuideCatalog.search(query,"").stream().anyMatch(a->a.slug.equals(slug)));}
 @Test public void nativeToolsDiscoverableWithoutDiacritics(){
   finds("toi uu hoan tac","toi-uu-tuyen-lich-trinh");finds("ban kinh","danh-sach-ban-do-ban-kinh");finds("la ban","la-ban-tu-tinh");
   finds("tai lieu dat cho ben ngoai","tai-lieu-dat-cho-ben-ngoai");finds("pdf ics","xuat-lich-pdf-ics");finds("phan tich chi tieu","phan-tich-chi-tieu-co2");
   finds("bo suu tap tim kiem da luu","bo-suu-tap-va-tim-kiem-da-luu");finds("doi may luu du lieu rieng","tai-lieu-dat-cho-ben-ngoai");finds("nhac moc du toan","phan-tich-chi-tieu-co2");finds("DU BAO THOI TIET","du-bao-thoi-tiet");finds("widget","widget-lich-khach");
   assertTrue(HelpGuideCatalog.search("ban kinh","booking").isEmpty());
 }
}