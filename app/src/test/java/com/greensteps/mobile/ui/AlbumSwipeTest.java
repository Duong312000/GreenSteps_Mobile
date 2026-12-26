package com.greensteps.mobile.ui;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class AlbumSwipeTest {
    @Test public void horizontalStrokeChangesOnceInEitherDirection() {
        AlbumSwipe swipe = new AlbumSwipe(3);
        swipe.start(600,200);
        assertEquals(1,swipe.finish(450,220));
        assertEquals(0,swipe.finish(300,220));
        swipe.start(300,200);
        assertEquals(-1,swipe.finish(444,210));
    }

    @Test public void ignoresShortVerticalAndCancelledStrokes() {
        AlbumSwipe swipe = new AlbumSwipe(3);
        swipe.start(600,200);
        assertEquals(0,swipe.finish(457,200));
        swipe.start(600,200);
        assertEquals(0,swipe.finish(350,500));
        swipe.start(600,200);
        swipe.cancel();
        assertEquals(0,swipe.finish(200,200));
    }
}
