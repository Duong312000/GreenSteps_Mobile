package com.greensteps.mobile.domain;

import java.io.*;
import java.text.Normalizer;
import java.util.*;
import java.util.function.BooleanSupplier;

/** Pure file gates. Never trust extension, declared size or provider display name. */
public final class TripDocumentRules {
    public static final long MAX_FILE=10L*1024*1024, MAX_TOTAL=60L*1024*1024;
    public static final int MAX_COUNT=12;
    public enum Kind {
        PDF("pdf","application/pdf"),JPEG("jpg","image/jpeg"),PNG("png","image/png"),WEBP("webp","image/webp");
        public final String extension,mime;
        Kind(String e,String m){extension=e;mime=m;}
    }
    private TripDocumentRules(){}
    public static Kind detect(byte[] b,int length){
        if(length>=8&&b[0]=='%'&&b[1]=='P'&&b[2]=='D'&&b[3]=='F'&&b[4]=='-'&&b[5]>='1'&&b[5]<='2'&&b[6]=='.'&&b[7]>='0'&&b[7]<='9')return Kind.PDF;
        if(length>=3&&(b[0]&255)==255&&(b[1]&255)==216&&(b[2]&255)==255)return Kind.JPEG;
        final byte[] png={(byte)137,80,78,71,13,10,26,10};
        if(length>=8&&Arrays.equals(Arrays.copyOf(b,8),png))return Kind.PNG;
        if(length>=12&&b[0]=='R'&&b[1]=='I'&&b[2]=='F'&&b[3]=='F'&&b[8]=='W'&&b[9]=='E'&&b[10]=='B'&&b[11]=='P')return Kind.WEBP;
        return null;
    }
    public static boolean matchesMime(Kind kind,String mime){
        if(kind==null)return false;
        if(mime==null||com.greensteps.mobile.util.CompatText.isBlank(mime)||"application/octet-stream".equalsIgnoreCase(mime))return true;
        return kind.mime.equalsIgnoreCase(mime)||(kind==Kind.JPEG&&"image/jpg".equalsIgnoreCase(mime));
    }
    public static String safeName(String raw,Kind kind){
        String name=Normalizer.normalize(raw==null?"":raw,Normalizer.Form.NFC);
        StringBuilder clean=new StringBuilder();
        boolean space=false;
        for(int cp:name.codePoints().toArray()){
            boolean bad=Character.isISOControl(cp)||Character.getType(cp)==Character.FORMAT||Character.isWhitespace(cp)||"/\\:*?\"<>|".indexOf(cp)>=0;
            if(bad){if(clean.length()>0)space=true;continue;}
            if(space){clean.append(' ');space=false;}clean.appendCodePoint(cp);
        }
        name=clean.toString().trim();
        int dot=name.lastIndexOf('.');if(dot>0)name=name.substring(0,dot);
        while(name.startsWith("."))name=name.substring(1);
        while(name.endsWith(".")||name.endsWith(" "))name=name.substring(0,name.length()-1);
        if(com.greensteps.mobile.util.CompatText.isBlank(name))name="Tai lieu";
        if(name.codePointCount(0,name.length())>48)name=name.substring(0,name.offsetByCodePoints(0,48));
        return name+"."+kind.extension;
    }
    public static long copy(InputStream in,OutputStream out,long max,BooleanSupplier allowed)throws IOException{
        if(in==null||out==null||max<1||max>MAX_FILE)throw new IOException("Invalid copy");
        byte[] buf=new byte[16384];long total=0;int zero=0;
        while(true){
            if(!allowed.getAsBoolean()||Thread.currentThread().isInterrupted())throw new InterruptedIOException("Canceled");
            int n=in.read(buf);
            if(n<0)break;
            if(n==0){if(++zero>8)throw new IOException("Non-progressing stream");continue;}zero=0;
            if(total>max-n)throw new IOException("File too large");
            out.write(buf,0,n);total+=n;
        }
        if(total==0||!allowed.getAsBoolean())throw new IOException("Empty or canceled");
        return total;
    }
    public static Kind inspect(File f,String mime)throws IOException{
        if(f==null||!f.isFile()||f.length()<8||f.length()>MAX_FILE)throw new IOException("Invalid length");
        try(RandomAccessFile in=new RandomAccessFile(f,"r")){
            byte[] header=new byte[16];int n=in.read(header);Kind k=detect(header,n);
            if(!matchesMime(k,mime))throw new IOException("Not an accepted document");
            if(k==Kind.PDF){
                int tail=(int)Math.min(2048,f.length());byte[] ending=new byte[tail];in.seek(f.length()-tail);in.readFully(ending);
                if(!new String(ending,java.nio.charset.StandardCharsets.ISO_8859_1).contains("%%EOF"))throw new IOException("Incomplete PDF");
            }else if(k==Kind.JPEG){in.seek(f.length()-2);if(in.readUnsignedByte()!=255||in.readUnsignedByte()!=217)throw new IOException("Incomplete JPEG");}
            else if(k==Kind.PNG){
                byte[] iend={0,0,0,0,73,69,78,68,(byte)174,66,96,(byte)130}; // exact final IEND chunk
                if(f.length()<33)throw new IOException("Incomplete PNG");
                byte[] ending=new byte[12];in.seek(f.length()-12);in.readFully(ending);if(!Arrays.equals(iend,ending))throw new IOException("Incomplete PNG");
            }else if(k==Kind.WEBP){
                in.seek(4);long size=0;for(int i=0;i<4;i++)size|=(long)in.readUnsignedByte()<<(8*i);
                if(size+8!=f.length())throw new IOException("Invalid WebP container");
            }
            return k;
        }
    }
}
