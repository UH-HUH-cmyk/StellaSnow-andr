package com.stellasnow;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import com.stellasnow.config.ConfigContract;
import com.stellasnow.config.ConfigStore;
import com.stellasnow.config.SnowConfig;

import java.io.File;
import java.util.ArrayList;
import java.util.Locale;

public class SettingsActivity extends Activity {

    private static final int REQUEST_IMAGE = 1001;
    private static final int MAX_IMAGES = 8;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable saveRunnable = new Runnable() {
        @Override
        public void run() {
            saveNow();
        }
    };

    private SnowConfig config;
    private LinearLayout thumbnails;
    private boolean dirty = false;
    private int accentColor;
    private int secondaryColor;
    private int backgroundColor;

    private interface BoolSetter {
        void set(boolean value);
    }

    private interface FloatSetter {
        void set(float value);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        config = ConfigStore.load(this);
        accentColor = resolveColor(android.R.attr.colorAccent, 0xFF2F80ED);
        secondaryColor = resolveColor(android.R.attr.textColorSecondary, 0xFF6B7280);
        backgroundColor = resolveColor(android.R.attr.colorBackground, Color.WHITE);
        buildUi();
    }

    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(backgroundColor);

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(20), dp(22), dp(20), dp(44));
        scroll.addView(content, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(scroll);

        TextView title = text("Stella Snow", 26f, true);
        content.addView(title);
        TextView intro = text("作者：源少,项目地址:github.com/UH-HUH-cmyk/StellaSnow-andr该模块由AI制作完全免费当前版本1v,此版本仅适配部分MIUI系统", 13f, false);
        intro.setTextColor(secondaryColor);
        intro.setPadding(0, dp(2), 0, dp(8));
        content.addView(intro);
        TextView subtitle = text("MIUI 14 · Android 13 · LSPosed 模块", 13f, false);
        subtitle.setTextColor(secondaryColor);
        subtitle.setPadding(0, dp(4), 0, dp(4));
        content.addView(subtitle);

        addSection(content, "总开关");
        addSwitch(content,
                "启用飘落效果",
                "关闭时，任何进程都不会创建 View 或悬浮窗。首次安装默认关闭。",
                config.enabled,
                new BoolSetter() {
                    @Override
                    public void set(boolean value) {
                        config.enabled = value;
                        saveNow();
                    }
                });

        addSection(content, "显示位置");
        addSwitch(content,
                "锁屏（目前没效果）",
                "在锁屏时钟前飘落；解锁或下拉通知栏时自动隐藏。",
                config.lockEnabled,
                new BoolSetter() {
                    @Override
                    public void set(boolean value) {
                        config.lockEnabled = value;
                        saveNow();
                    }
                });
        addSwitch(content,
                "主屏",
                "在 MIUI 桌面图标前飘落；打开应用或下拉通知栏时暂停。",
                config.homeEnabled,
                new BoolSetter() {
                    @Override
                    public void set(boolean value) {
                        config.homeEnabled = value;
                        saveNow();
                    }
                });

        addSection(content, "自定义图片");
        HorizontalScrollView imageScroll = new HorizontalScrollView(this);
        imageScroll.setHorizontalScrollBarEnabled(false);
        thumbnails = new LinearLayout(this);
        thumbnails.setOrientation(LinearLayout.HORIZONTAL);
        thumbnails.setPadding(0, dp(4), 0, dp(4));
        imageScroll.addView(thumbnails);
        content.addView(imageScroll);
        refreshThumbnails();

        LinearLayout imageButtons = new LinearLayout(this);
        imageButtons.setOrientation(LinearLayout.HORIZONTAL);
        Button addImage = new Button(this);
        addImage.setText("添加图片");
        addImage.setAllCaps(false);
        addImage.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pickImage();
            }
        });
        Button clearImages = new Button(this);
        clearImages.setText("清空图片");
        clearImages.setAllCaps(false);
        clearImages.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                for (String name : config.images) {
                    ConfigStore.deleteImage(SettingsActivity.this, name);
                }
                config.images.clear();
                markDirty();
                saveNow();
                refreshThumbnails();
            }
        });
        LinearLayout.LayoutParams weight1 = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        imageButtons.addView(addImage, weight1);
        LinearLayout.LayoutParams weight1b = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        imageButtons.addView(clearImages, weight1b);
        content.addView(imageButtons);

        TextView imageHint = text("最多 8 张，PNG/WebP/JPEG，自动缩放到 512px；不选图片时使用内置雪花。",
                12f, false);
        imageHint.setTextColor(secondaryColor);
        imageHint.setPadding(0, dp(2), 0, 0);
        content.addView(imageHint);

        addSection(content, "飘落参数");
        addSlider(content, "大小", 4f, 80f, config.sizeDp, "dp", false,
                new FloatSetter() {
                    @Override
                    public void set(float value) {
                        config.sizeDp = value;
                    }
                });
        addSlider(content, "速度", 10f, 300f, config.speedDp, "dp/s", false,
                new FloatSetter() {
                    @Override
                    public void set(float value) {
                        config.speedDp = value;
                    }
                });
        addSlider(content, "密度", 5f, 200f, config.count, " 个", true,
                new FloatSetter() {
                    @Override
                    public void set(float value) {
                        config.count = Math.round(value);
                    }
                });
        addSlider(content, "风向", -100f, 100f, config.windDp, "dp", false,
                new FloatSetter() {
                    @Override
                    public void set(float value) {
                        config.windDp = value;
                    }
                });
        addSlider(content, "透明度", 10f, 100f, config.opacity * 100f, "%", true,
                new FloatSetter() {
                    @Override
                    public void set(float value) {
                        config.opacity = value / 100f;
                    }
                });

        addSwitch(content,
                "限制 30fps",
                "省电优先；默认 60fps。",
                config.fps == 30,
                new BoolSetter() {
                    @Override
                    public void set(boolean value) {
                        config.fps = value ? 30 : 60;
                        saveNow();
                    }
                });
        addSwitch(content,
                "旋转",
                "粒子下落时缓慢旋转。",
                config.rotate,
                new BoolSetter() {
                    @Override
                    public void set(boolean value) {
                        config.rotate = value;
                        markDirty();
                    }
                });
        addSwitch(content,
                "摆动",
                "左右轻微摆动，更接近真实雪花。",
                config.sway,
                new BoolSetter() {
                    @Override
                    public void set(boolean value) {
                        config.sway = value;
                        markDirty();
                    }
                });

        addSection(content, "内置雪花颜色");
        addTintRow(content);

        addSection(content, "高级 / 测试");
        addSwitch(content,
                "锁屏测试层",
                "在锁屏画红色测试层，用来确认注入通道；确认后请关闭再开雪花。",
                config.testMode,
                new BoolSetter() {
                    @Override
                    public void set(boolean value) {
                        config.testMode = value;
                        saveNow();
                    }
                });
        addInjectionSpinner(content);

        addSection(content, "使用说明");
        TextView help = text(
                "1. 在 LSPosed 中启用本模块。\n"
                        + "2. 作用域勾选：com.android.systemui 和 com.miui.home。\n"
                        + "3. 重启手机，或重启系统界面。\n"
                        + "4. 回到本页开启总开关；锁屏/桌面会自动热更新。\n"
                        + "5. 先开“锁屏测试层”确认红色层可见，再关闭测试层开雪花。\n\n"
                        + "紧急恢复：\n"
                        + "adb shell touch /data/local/tmp/stella.disable\n"
                        + "adb reboot\n"
                        + "存在该文件时，模块会完全跳过。",
                13f, false);
        help.setTextColor(secondaryColor);
        help.setLineSpacing(dp(3), 1f);
        content.addView(help);

        addSection(content, "操作");
        addButton(content, "全屏预览", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(SettingsActivity.this, PreviewActivity.class));
            }
        });
        addButton(content, "打开 LSPosed", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openLsposed();
            }
        });
        addButton(content, "恢复默认", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                config = new SnowConfig();
                config.enabled = false;
                dirty = true;
                saveNow();
                recreate();
                Toast.makeText(SettingsActivity.this, "已恢复默认（总开关关闭）", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void addSection(LinearLayout parent, String title) {
        TextView header = text(title, 15f, true);
        header.setTextColor(accentColor);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(22);
        lp.bottomMargin = dp(4);
        parent.addView(header, lp);
    }

    private void addSwitch(LinearLayout parent, String title, String summary,
                           boolean checked, final BoolSetter setter) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(6), 0, dp(6));

        LinearLayout labels = new LinearLayout(this);
        labels.setOrientation(LinearLayout.VERTICAL);
        labels.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView label = text(title, 16f, false);
        TextView sub = text(summary, 12f, false);
        sub.setTextColor(secondaryColor);
        sub.setPadding(0, dp(3), dp(10), 0);
        labels.addView(label);
        labels.addView(sub);

        Switch toggle = new Switch(this);
        toggle.setChecked(checked);
        toggle.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                setter.set(isChecked);
            }
        });

        row.addView(labels);
        row.addView(toggle);
        parent.addView(row);
    }

    private void addSlider(LinearLayout parent, String title, final float min, final float max,
                           float value, final String unit, final boolean integer,
                           final FloatSetter setter) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(0, dp(8), 0, dp(2));

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView label = text(title, 15f, false);
        label.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final TextView valueView = text(format(value, unit, integer), 14f, false);
        valueView.setTextColor(accentColor);
        top.addView(label);
        top.addView(valueView);

        SeekBar bar = new SeekBar(this);
        bar.setMax((int) (max - min));
        bar.setProgress((int) (value - min));
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                float v = min + progress;
                valueView.setText(format(v, unit, integer));
                setter.set(v);
                markDirty();
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                saveNow();
            }
        });

        box.addView(top);
        box.addView(bar);
        parent.addView(box);
    }

    private void addTintRow(LinearLayout parent) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(4), 0, dp(4));
        String[] colors = new String[]{"#FFFFFF", "#CFE8FF", "#FFD37A", "#FFB3C7"};
        for (final String color : colors) {
            Button swatch = new Button(this);
            swatch.setText("雪");
            swatch.setTextSize(12f);
            swatch.setTextColor(0xFF1B1B1B);
            swatch.setMinWidth(0);
            swatch.setMinHeight(0);
            swatch.setPadding(0, 0, 0, 0);
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(Color.parseColor(color));
            bg.setCornerRadius(dp(10));
            bg.setStroke(dp(1), 0x33000000);
            swatch.setBackground(bg);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(52), dp(40));
            lp.rightMargin = dp(8);
            swatch.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    config.tint = color;
                    markDirty();
                    saveNow();
                }
            });
            row.addView(swatch, lp);
        }
        parent.addView(row);
    }

    private void addInjectionSpinner(LinearLayout parent) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(6), 0, dp(6));

        TextView label = text("注入方式", 15f, false);
        label.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final String[] labels = new String[]{"自动（推荐）", "仅视图注入", "仅系统悬浮窗"};
        Spinner spinner = new Spinner(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<String>(this,
                android.R.layout.simple_spinner_item, labels);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
        spinner.setSelection(modeIndex(config.injectionMode));
        spinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parentView, View view, int position, long id) {
                String mode = modeValue(position);
                if (!mode.equals(config.injectionMode)) {
                    config.injectionMode = mode;
                    saveNow();
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> parentView) {
            }
        });

        row.addView(label);
        row.addView(spinner);
        parent.addView(row);
    }

    private void addButton(LinearLayout parent, String label, View.OnClickListener listener) {
        Button button = new Button(this);
        button.setText(label);
        button.setAllCaps(false);
        button.setOnClickListener(listener);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(10);
        parent.addView(button, lp);
    }

    private void refreshThumbnails() {
        if (thumbnails == null) return;
        thumbnails.removeAllViews();
        if (config.images.isEmpty()) {
            TextView empty = text("当前使用内置雪花", 13f, false);
            empty.setTextColor(secondaryColor);
            empty.setPadding(dp(4), dp(14), dp(4), dp(14));
            thumbnails.addView(empty);
            return;
        }
        for (final String name : new ArrayList<String>(config.images)) {
            FrameLayout cell = new FrameLayout(this);
            LinearLayout.LayoutParams cellLp = new LinearLayout.LayoutParams(dp(76), dp(76));
            cellLp.rightMargin = dp(8);
            cell.setLayoutParams(cellLp);
            GradientDrawable cellBg = new GradientDrawable();
            cellBg.setColor(0x22000000);
            cellBg.setCornerRadius(dp(10));
            cell.setBackground(cellBg);

            ImageView image = new ImageView(this);
            image.setScaleType(ImageView.ScaleType.CENTER_CROP);
            File file = ConfigStore.imageFile(this, name);
            if (file != null && file.isFile()) {
                Bitmap bitmap = BitmapFactory.decodeFile(file.getAbsolutePath());
                if (bitmap != null) {
                    image.setImageBitmap(bitmap);
                }
            }
            cell.addView(image, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT));

            TextView remove = new TextView(this);
            remove.setText("×");
            remove.setTextColor(Color.WHITE);
            remove.setTextSize(15f);
            remove.setGravity(Gravity.CENTER);
            GradientDrawable removeBg = new GradientDrawable();
            removeBg.setColor(0x99000000);
            removeBg.setShape(GradientDrawable.OVAL);
            remove.setBackground(removeBg);
            FrameLayout.LayoutParams removeLp = new FrameLayout.LayoutParams(
                    dp(24), dp(24), Gravity.TOP | Gravity.END);
            removeLp.topMargin = dp(2);
            removeLp.rightMargin = dp(2);
            remove.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    config.images.remove(name);
                    ConfigStore.deleteImage(SettingsActivity.this, name);
                    markDirty();
                    saveNow();
                    refreshThumbnails();
                }
            });
            cell.addView(remove, removeLp);
            thumbnails.addView(cell);
        }
    }

    private void pickImage() {
        if (config.images.size() >= MAX_IMAGES) {
            Toast.makeText(this, "最多 8 张图片", Toast.LENGTH_SHORT).show();
            return;
        }
        Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("image/*");
        try {
            startActivityForResult(Intent.createChooser(intent, "选择飘落图片"), REQUEST_IMAGE);
        } catch (Throwable t) {
            Toast.makeText(this, "无法打开图片选择器", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQUEST_IMAGE || resultCode != RESULT_OK
                || data == null || data.getData() == null) {
            return;
        }
        final Uri uri = data.getData();
        Toast.makeText(this, "正在处理图片…", Toast.LENGTH_SHORT).show();
        new Thread(new Runnable() {
            @Override
            public void run() {
                final String name = ConfigStore.importImage(getApplicationContext(), uri);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (isFinishing()) {
                            if (name != null) {
                                ConfigStore.deleteImage(SettingsActivity.this, name);
                            }
                            return;
                        }
                        if (name == null) {
                            Toast.makeText(SettingsActivity.this, "图片导入失败", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        while (config.images.size() >= MAX_IMAGES) {
                            String old = config.images.remove(0);
                            ConfigStore.deleteImage(SettingsActivity.this, old);
                        }
                        config.images.add(name);
                        markDirty();
                        saveNow();
                        refreshThumbnails();
                        Toast.makeText(SettingsActivity.this, "图片已添加", Toast.LENGTH_SHORT).show();
                    }
                });
            }
        }).start();
    }

    private void openLsposed() {
        try {
            Intent intent = getPackageManager().getLaunchIntentForPackage("org.lsposed.manager");
            if (intent != null) {
                startActivity(intent);
            } else {
                Toast.makeText(this, "未找到 LSPosed 管理器", Toast.LENGTH_SHORT).show();
            }
        } catch (Throwable t) {
            Toast.makeText(this, "无法打开 LSPosed", Toast.LENGTH_SHORT).show();
        }
    }

    private void markDirty() {
        dirty = true;
        handler.removeCallbacks(saveRunnable);
        handler.postDelayed(saveRunnable, 350);
    }

    private void saveNow() {
        handler.removeCallbacks(saveRunnable);
        config.clamp();
        config.touch();
        ConfigStore.save(this, config);
        try {
            getContentResolver().notifyChange(ConfigContract.CONFIG_URI, null);
        } catch (Throwable ignored) {
        }
        dirty = false;
    }

    @Override
    protected void onPause() {
        saveNow();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacks(saveRunnable);
        super.onDestroy();
    }

    private TextView text(String value, float sizeSp, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp);
        if (bold) {
            view.setTypeface(Typeface.DEFAULT_BOLD);
        }
        return view;
    }

    private String format(float value, String unit, boolean integer) {
        if (integer) {
            return Math.round(value) + unit;
        }
        return String.format(Locale.US, "%.0f%s", value, unit);
    }

    private int modeIndex(String mode) {
        if ("view".equals(mode)) return 1;
        if ("overlay".equals(mode)) return 2;
        return 0;
    }

    private String modeValue(int index) {
        if (index == 1) return "view";
        if (index == 2) return "overlay";
        return "auto";
    }

    private int resolveColor(int attr, int fallback) {
        try {
            TypedValue value = new TypedValue();
            if (getTheme().resolveAttribute(attr, value, true)) {
                if (value.resourceId != 0) {
                    return getResources().getColor(value.resourceId, getTheme());
                }
                return value.data;
            }
        } catch (Throwable ignored) {
        }
        return fallback;
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
