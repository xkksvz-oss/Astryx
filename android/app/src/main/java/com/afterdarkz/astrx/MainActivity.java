package com.afterdarkz.astrx;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Color;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

public final class MainActivity extends Activity {
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(Color.rgb(247,248,251));
        getWindow().getDecorView().setSystemUiVisibility(0x00002000);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setBackgroundColor(Color.rgb(247,248,251));
        TextView logo = new TextView(this);
        logo.setText("✦"); logo.setTextSize(48); logo.setTextColor(Color.rgb(211,169,55));
        TextView title = new TextView(this);
        title.setText("ASTRYX"); title.setTextSize(30); title.setTextColor(Color.rgb(35,38,45));
        TextView credit = new TextView(this);
        credit.setText("by Afterdarkz1"); credit.setTextSize(14); credit.setTextColor(Color.GRAY);
        root.addView(logo); root.addView(title); root.addView(credit);
        setContentView(root);
    }
}
