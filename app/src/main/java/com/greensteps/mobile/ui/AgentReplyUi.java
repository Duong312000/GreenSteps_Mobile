package com.greensteps.mobile.ui;

import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.text.TextUtils;
import com.google.android.material.button.MaterialButton;
import com.greensteps.mobile.domain.AgentReplyPresentation;

/** Expandable presentation only: the full response remains in the TextView and chat history. */
final class AgentReplyUi {
    private AgentReplyUi(){}
    static void bind(TextView text,LinearLayout controls,boolean enabled,boolean expanded,java.util.function.Consumer<Boolean> onChanged){
        text.setMaxLines(Integer.MAX_VALUE);text.setEllipsize(null);
        if(!enabled||!AgentReplyPresentation.needsExpansion(text.getText()))return;
        MaterialButton toggle=new MaterialButton(text.getContext(),null,com.google.android.material.R.attr.materialButtonOutlinedStyle);
        toggle.setAllCaps(false);toggle.setStrokeWidth(0);toggle.setMinHeight(Math.round(text.getResources().getDisplayMetrics().density*48));
        toggle.setTag("agent_reply_expand");
        boolean[] open={expanded};Runnable apply=()->{text.setMaxLines(open[0]?Integer.MAX_VALUE:4);text.setEllipsize(open[0]?null:TextUtils.TruncateAt.END);toggle.setText(open[0]?"Thu g\u1ecdn":"\u0110\u1ecdc \u0111\u1ea7y \u0111\u1ee7");};
        apply.run();toggle.setOnClickListener(v->{open[0]=!open[0];apply.run();onChanged.accept(open[0]);});
        controls.addView(toggle,0,new LinearLayout.LayoutParams(-1,-2));controls.setVisibility(View.VISIBLE);
    }
}
