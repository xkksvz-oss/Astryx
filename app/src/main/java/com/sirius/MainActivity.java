package com.sirius;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.widget.LinearLayout;
import android.widget.TextView;

public final class MainActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setPadding(32, 32, 32, 32);
        root.setBackgroundColor(Color.rgb(248, 248, 248));

        TextView title = new TextView(this);
        title.setText("SIRIUS");
        title.setTextColor(Color.rgb(26, 26, 26));
        title.setTextSize(30);
        title.setGravity(Gravity.CENTER);

        TextView status = new TextView(this);
        status.setText("Bedrock Android · " + Sirius.nativeVersion()
                + "\nCore systems: "
                + ((Sirius) getApplication()).getCore().getModuleManager().size()
                + " modules registered");
        status.setTextColor(Color.rgb(90, 90, 90));
        status.setTextSize(14);
        status.setGravity(Gravity.CENTER);
        status.setPadding(0, 16, 0, 0);

        root.addView(title);
        root.addView(status);
        setContentView(root);
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        Sirius app = (Sirius) getApplication();
        if (app.getCore() != null && app.getCore().onKeyDown(keyCode, event.getRepeatCount() > 0)) {
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }
}
