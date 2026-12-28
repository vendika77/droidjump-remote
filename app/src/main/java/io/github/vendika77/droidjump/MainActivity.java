package io.github.vendika77.droidjump;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Color;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

public final class MainActivity extends Activity {
    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(32, 40, 32, 40);
        root.setBackgroundColor(Color.rgb(16, 24, 40));
        TextView title = new TextView(this);
        title.setText("DroidJump Remote");
        title.setTextSize(28);
        title.setTextColor(Color.WHITE);
        title.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView subtitle = new TextView(this);
        subtitle.setText("Stage 1: Android project foundation\nRDP connection is not implemented yet.");
        subtitle.setTextColor(Color.LTGRAY);
        subtitle.setTextSize(16);
        subtitle.setPadding(0, 30, 0, 0);
        subtitle.setGravity(Gravity.CENTER_HORIZONTAL);
        root.addView(title);
        root.addView(subtitle);
        setContentView(root);
    }
}
