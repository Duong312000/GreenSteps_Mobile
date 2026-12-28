package com.greensteps.mobile;
import org.junit.Test;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.*;
import static org.junit.Assert.*;
public class CinematicLayoutTest {
    private Element root(String name)throws Exception{
        Path p=Path.of("src/main/res/layout",name);if(!Files.exists(p))p=Path.of("app").resolve(p);
        return DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(p.toFile()).getDocumentElement();
    }
    private Element find(Element root,String id) {
        if(("@+id/"+id).equals(root.getAttribute("android:id")))return root;
        NodeList children=root.getChildNodes();
        for(int i=0;i<children.getLength();i++)if(children.item(i) instanceof Element){
            Element f=find((Element)children.item(i),id); if(f!=null)return f;
        }
        return null;
    }
    @Test public void lobbyBackdropScrollsWithItsOwnSection()throws Exception{
        Element r=root("fragment_home.xml"),scene=find(r,"lobbyBackdrop"),swipe=find(r,"swipeRefresh");
        assertNotNull(scene);assertNotNull(swipe);
        Element lobby=find(r,"lobbySection"),feed=find(r,"editorialFeed");assertNotNull(lobby);assertNotNull(feed);assertSame(lobby,scene.getParentNode());assertTrue(lobby.getTagName().endsWith("BannerBlendLayout"));assertEquals("@android:color/transparent",lobby.getAttribute("android:background"));assertSame(lobby.getParentNode(),feed.getParentNode());assertSame(r,swipe.getParentNode());
        assertTrue((lobby.compareDocumentPosition(feed)&Node.DOCUMENT_POSITION_FOLLOWING)!=0);
        assertEquals("match_parent",scene.getAttribute("android:layout_width"));
        assertEquals("match_parent",scene.getAttribute("android:layout_height"));
        assertNotNull(find(r,"heroPhoto"));assertNotNull(find(r,"rvCatalog"));assertNotNull(find(r,"etSearch"));
    }
    @Test public void stickySearchRetainsTheOriginalHeroAndStartsHidden() throws Exception {
        Element r=root("fragment_home.xml"),sticky=find(r,"stickySearchBar"),original=find(r,"etSearch"),compact=find(r,"etStickySearch");
        assertNotNull(sticky);assertNotNull(original);assertNotNull(compact);assertNotSame(original,compact);
        assertSame(r,sticky.getParentNode());assertEquals("gone",sticky.getAttribute("android:visibility"));assertNotNull(find(r,"stickyFilter"));assertNotNull(find(r,"lobbyBackdrop"));
    }
    @Test public void loginUsesBackdropWithoutRemovingAccountActions()throws Exception{
        Element r=root("activity_auth.xml"),scene=find(r,"authCover"),cta=find(r,"btnAuthSubmit");
        assertNotNull(scene);assertNotNull(cta);
        assertSame(r,scene.getParentNode());
        assertTrue(cta.getTagName().endsWith("CinematicButton"));
        for(String id:new String[]{"etIdentifier","etPassword","etFullname","etOtp","btnBrowseGuest","tvForgotPass"})assertNotNull(find(r,id));
    }
}
