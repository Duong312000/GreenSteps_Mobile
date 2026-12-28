package com.greensteps.mobile.domain;

/** Decide when an AI reply benefits from a compact preview; never rewrites the reply. */
public final class AgentReplyPresentation {
    private AgentReplyPresentation(){}
    public static boolean needsExpansion(CharSequence text){
        if(text==null)return false;
        if(text.length()>180)return true;
        int lines=1;for(int i=0;i<text.length();i++)if(text.charAt(i)=='\n'&&++lines>4)return true;
        return false;
    }
}
