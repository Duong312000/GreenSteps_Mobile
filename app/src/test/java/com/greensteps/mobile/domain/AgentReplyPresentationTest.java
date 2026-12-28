package com.greensteps.mobile.domain;

import org.junit.Test;
import static org.junit.Assert.*;

public class AgentReplyPresentationTest {
    @Test public void shortReplyStaysOpen(){assertFalse(AgentReplyPresentation.needsExpansion("M\u1edf l\u1ecbch tr\u00ecnh"));assertFalse(AgentReplyPresentation.needsExpansion(null));}
    @Test public void longOrMultiLineCanExpand(){StringBuilder b=new StringBuilder();for(int i=0;i<181;i++)b.append('a');assertTrue(AgentReplyPresentation.needsExpansion(b));assertTrue(AgentReplyPresentation.needsExpansion("1\n2\n3\n4\n5"));assertFalse(AgentReplyPresentation.needsExpansion("1\n2\n3\n4"));}
}
