package com.greensteps.mobile.ui;
import org.junit.Test;
import static org.junit.Assert.*;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Base64;

public class GroupJournalJpegTest {
    private static final byte[] REAL=Base64.getDecoder().decode("/9j/4AAQSkZJRgABAQEAYABgAAD/2wBDAAMCAgMCAgMDAwMEAwMEBQgFBQQEBQoHBwYIDAoMDAsKCwsNDhIQDQ4RDgsLEBYQERMUFRUVDA8XGBYUGBIUFRT/2wBDAQMEBAUEBQkFBQkUDQsNFBQUFBQUFBQUFBQUFBQUFBQUFBQUFBQUFBQUFBQUFBQUFBQUFBQUFBQUFBQUFBQUFBT/wAARCAARABkDASIAAhEBAxEB/8QAHwAAAQUBAQEBAQEAAAAAAAAAAAECAwQFBgcICQoL/8QAtRAAAgEDAwIEAwUFBAQAAAF9AQIDAAQRBRIhMUEGE1FhByJxFDKBkaEII0KxwRVS0fAkM2JyggkKFhcYGRolJicoKSo0NTY3ODk6Q0RFRkdISUpTVFVWV1hZWmNkZWZnaGlqc3R1dnd4eXqDhIWGh4iJipKTlJWWl5iZmqKjpKWmp6ipqrKztLW2t7i5usLDxMXGx8jJytLT1NXW19jZ2uHi4+Tl5ufo6erx8vP09fb3+Pn6/8QAHwEAAwEBAQEBAQEBAQAAAAAAAAECAwQFBgcICQoL/8QAtREAAgECBAQDBAcFBAQAAQJ3AAECAxEEBSExBhJBUQdhcRMiMoEIFEKRobHBCSMzUvAVYnLRChYkNOEl8RcYGRomJygpKjU2Nzg5OkNERUZHSElKU1RVVldYWVpjZGVmZ2hpanN0dXZ3eHl6goOEhYaHiImKkpOUlZaXmJmaoqOkpaanqKmqsrO0tba3uLm6wsPExcbHyMnK0tPU1dbX2Nna4uPk5ebn6Onq8vP09fb3+Pn6/9oADAMBAAIRAxEAPwD22iiivkj4wKKKKACiiigAooooA//Z");
    private byte[] insert(int marker,String payload)throws IOException{
        byte[] b=payload.getBytes(java.nio.charset.StandardCharsets.UTF_8);ByteArrayOutputStream out=new ByteArrayOutputStream();
        out.write(REAL,0,2);out.write(255);out.write(marker);out.write((b.length+2)>>8);out.write((b.length+2)&255);out.write(b);out.write(REAL,2,REAL.length-2);return out.toByteArray();
    }
    @Test public void stripsExifAndCommentButPreservesImageBytes()throws IOException{
        byte[] baseline=GroupJournalJpeg.stripMetadata(REAL);
        assertArrayEquals(baseline,GroupJournalJpeg.stripMetadata(insert(225,"Exif private-data")));
        assertArrayEquals(baseline,GroupJournalJpeg.stripMetadata(insert(254,"private-comment")));
        assertArrayEquals(baseline,GroupJournalJpeg.stripMetadata(baseline));assertTrue(baseline.length<REAL.length);
    }
    @Test(expected=IOException.class)public void rejectsTruncated()throws IOException{GroupJournalJpeg.stripMetadata(java.util.Arrays.copyOf(REAL,10));}
    @Test(expected=IOException.class)public void rejectsCorruptMarkerLength()throws IOException{byte[] broken=REAL.clone();broken[4]=(byte)255;broken[5]=(byte)255;GroupJournalJpeg.stripMetadata(broken);}
}