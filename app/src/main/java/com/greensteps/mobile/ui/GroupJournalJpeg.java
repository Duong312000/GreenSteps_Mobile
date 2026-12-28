package com.greensteps.mobile.ui;

import java.io.ByteArrayOutputStream;
import java.io.IOException;

/** Remove metadata-bearing marker segments from newly recompressed JPEGs. Server validates independently. */
final class GroupJournalJpeg {
    private GroupJournalJpeg(){}
    static byte[] stripMetadata(byte[] source) throws IOException {
        if(source==null||source.length<10||u(source,0)!=255||u(source,1)!=216||
          u(source,source.length-2)!=255||u(source,source.length-1)!=217)throw new IOException("JPEG không hợp lệ.");
        ByteArrayOutputStream out=new ByteArrayOutputStream(source.length);out.write(255);out.write(216);
        int i=2;
        while(i<source.length){
            int begin=i;if(u(source,i++)!=255)throw new IOException("JPEG không hợp lệ.");
            while(i<source.length&&u(source,i)==255)i++;
            if(i>=source.length)throw new IOException("JPEG không hợp lệ.");
            int marker=u(source,i++);
            if(i+2>source.length)throw new IOException("JPEG thiếu dữ liệu.");
            int len=u(source,i)*256+u(source,i+1);
            if(len<2||i+len>source.length)throw new IOException("JPEG thiếu dữ liệu.");
            if(marker==218){out.write(source,begin,source.length-begin);return out.toByteArray();}
            if(marker==0||marker==216||marker==217||marker>=208&&marker<=215)throw new IOException("JPEG không hợp lệ.");
            int end=i+len;
            if(!(marker>=224&&marker<=239)&&marker!=254)out.write(source,begin,end-begin);
            i=end;
        }
        throw new IOException("JPEG không có dữ liệu ảnh.");
    }
    private static int u(byte[] bytes,int i){return bytes[i]&255;}
}