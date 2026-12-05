package com.stellasnow;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.TextView;

import com.stellasnow.config.ConfigStore;
import com.stellasnow.config.SnowConfig;
import com.stellasnow.render.BitmapLoader;
import com.stellasnow.render.SnowView;

import java.util.List;

import android.graphics.Bitmap;

public class PreviewActivity extends Activity {

    private SnowView snowView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        hideSystemUi();

        FrameLayout root = new FrameLayout(this);
        GradientDrawable background = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF06101E, 0xFF17304F, 0xFF2A4A6E, 0xFF08111F});
        root.setBackground(background);

        SnowConfig config = ConfigStore.load(this);
        List<Bitmap> bitmaps = BitmapLoader.load(this, config);
        snowView = new SnowView(this);
        snowView.setBitmaps(bitmaps);
        snowView.setConfig(config);
        snowView.setTestMode(false);
        root.addView(snowView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));

        TextView hint = new TextView(this);
        hint.setText("点按任意处返回");
        hint.setTextColor(Color.WHITE);
        hint.setTextSize(14f);
        hint.setGravity(Gravity.CENTER);
        hint.setPadding(dp(18), dp(10), dp(18), dp(10));
        GradientDrawable hintBg = new GradientDrawable();
        hintBg.setColor(0x66000000);
        hintBg.setCornerRadius(dp(22));
        hint.setBackground(hintBg);
        hint.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        FrameLayout.LayoutParams hintLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        hintLp.bottomMargin = dp(36);
        root.addView(hint, hintLp);

        setContentView(root);
    }

    private void hideSystemUi() {
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                        | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
    }

    @Override
    protected void onResume() {
        super.onResume();
        hideSystemUi();
        if (snowView != null) {
            snowView.start();
        }
    }

    @Override
    protected void onPause() {
        if (snowView != null) {
            snowView.stop();
        }
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        if (snowView != null) {
            snowView.release();
            snowView = null;
        }
        super.onDestroy();
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
