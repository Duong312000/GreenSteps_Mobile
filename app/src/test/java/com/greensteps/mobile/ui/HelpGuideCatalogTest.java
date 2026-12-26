package com.greensteps.mobile.ui;
import org.junit.Test;
import static org.junit.Assert.*;
public class HelpGuideCatalogTest {
 @Test public void mirroredWebArticlesAndTopics(){assertEquals(6,HelpGuideCatalog.TOPICS.length);assertEquals(9,HelpGuideCatalog.ARTICLES.length);}
 @Test public void topicAndVietnameseSearch(){assertEquals(2,HelpGuideCatalog.search("","booking").size());assertTrue(HelpGuideCatalog.search("tra cuu","booking").stream().anyMatch(a->a.slug.equals("tra-cuu-booking")));assertTrue(HelpGuideCatalog.search("impossible123","").isEmpty());}
}
