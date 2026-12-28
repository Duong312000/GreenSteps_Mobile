package com.greensteps.mobile.util;

import java.util.Objects;

/** Java text helpers whose platform implementations arrived after Android API 24. */
public final class CompatText {
    private CompatText() {}
    public static boolean isBlank(String text) {
        if(text==null)return true;
        for(int i=0;i<text.length();) {
            int cp=text.codePointAt(i);
            if(!Character.isWhitespace(cp))return false;
            i+=Character.charCount(cp);
        }
        return true;
    }
    public static String join(CharSequence delimiter,Iterable<? extends CharSequence> values) {
        Objects.requireNonNull(delimiter);Objects.requireNonNull(values);
        StringBuilder result=new StringBuilder();boolean first=true;
        for(CharSequence value:values){
            if(!first)result.append(delimiter);
            result.append(value);first=false;
        }
        return result.toString();
    }
    public static String join(CharSequence delimiter,CharSequence... values) {
        Objects.requireNonNull(values);return join(delimiter,java.util.Arrays.asList(values));
    }
}