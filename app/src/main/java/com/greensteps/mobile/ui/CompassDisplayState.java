package com.greensteps.mobile.ui;

/** Immutable state furnished to the actual Android Data Binding layout. */
public final class CompassDisplayState {
    private final String headingText,statusText,accuracyText,sourceText;
    public CompassDisplayState(String headingText,String statusText,String accuracyText,String sourceText){this.headingText=headingText;this.statusText=statusText;this.accuracyText=accuracyText;this.sourceText=sourceText;}
    public String getHeadingText(){return headingText;}
    public String getStatusText(){return statusText;}
    public String getAccuracyText(){return accuracyText;}
    public String getSourceText(){return sourceText;}
}