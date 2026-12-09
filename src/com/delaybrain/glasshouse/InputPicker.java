package com.delaybrain.glasshouse;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.tv.TvInputInfo;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

// The remote's input button, when it's set to "Inputs" under Settings > Remote buttons: a glass list at
// the right, over whatever is on, like Control Center. The home screen, Live TV, the HDMI inputs with
// their names, icons and green dots, and the TV's own list for the rest (antenna, cable or satellite on
// their own, AV). An HDMI input opens as from its pill on the home screen: in Glasshouse's HDMI player if
// that's turned on, else in the TV's. The input on screen now is ticked and has the focus; the input
// button again moves down the list, as it does in the TV's own. Back closes it.
public class InputPicker extends Activity {
    static final String FRONT = "front"; // extra: the app in front when the button was pressed

    // The TV's own list of inputs (Google TV's input player has it; MediaTek's TVs have it too).
    private static final String VIEW_INPUTS = "com.android.tv.action.VIEW_INPUTS";

    private float scale = 1f;
    private final List<View> rows = new ArrayList<>();

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        scale = getResources().getDisplayMetrics().widthPixels / 1920f;
        Typeface regular = MainActivity.font(false), semibold = MainActivity.font(true);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Style.DIM);
        root.setOnClickListener(v -> finish());

        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(px(Style.PANEL_PAD), px(Style.PANEL_PAD + 12), px(Style.PANEL_PAD), px(Style.PANEL_PAD));
        // Over the home screen: the menus' glass over its blurred copy. Over an app or an input its picture
        // can't be copied, so the glass is tinted instead.
        int sw = getResources().getDisplayMetrics().widthPixels, sh = getResources().getDisplayMetrics().heightPixels;
        android.graphics.drawable.Drawable glass = MainActivity.glassOverHome(new android.graphics.Rect(
                sw - px(Style.PANEL_W + Style.PANEL_MARGIN), px(Style.PANEL_MARGIN), sw - px(Style.PANEL_MARGIN), sh - px(Style.PANEL_MARGIN)));
        panel.setBackground(glass != null ? glass : new LiquidGlass(px(Style.RADIUS_PANEL), Math.max(1, px(Style.STROKE)),
                Style.LIQUID_TINT, null, null));

        TextView head = new TextView(this);
        head.setText(Strings.t("Inputs"));
        head.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(Style.TITLE));
        head.setTextColor(Style.INK);
        head.setTypeface(semibold);
        head.setPadding(px(20), 0, 0, px(24));
        panel.addView(head);

        String front = getIntent().getStringExtra(FRONT);
        InputPlayer player = InputPlayer.active;
        String playing = player != null ? player.current() : null;
        Intent live = MainActivity.liveTvIntent(this);
        String livePkg = live != null && live.getComponent() != null ? live.getComponent().getPackageName() : null;

        View now = null;
        View home = addRow(panel, Strings.t("Home"), LineIcon.HOME, false,
                playing == null && getPackageName().equals(front), regular, this::goHome);
        now = home;
        if (live != null) {
            boolean on = playing == null && livePkg != null && livePkg.equals(front);
            View r = addRow(panel, Strings.t("Live TV"), LineIcon.LIVE, false, on, regular, () -> start(live));
            if (on) now = r;
        }
        Map<String, String> devices = Inputs.cecDevices(this);
        for (TvInputInfo in : Inputs.hdmi(this)) {
            final String id = in.getId();
            String device = devices.get(id);
            String label = Inputs.label(this, in) + (device == null || device.isEmpty() ? "" : "  ·  " + device);
            boolean signal = devices.containsKey(id) || Inputs.pictureSeen(id);
            boolean on = id.equals(playing);
            View r = addRow(panel, label, Inputs.icon(this, id), signal, on, regular, () -> openHdmi(id));
            if (on) now = r;
        }
        final Intent more = new Intent(VIEW_INPUTS);
        if (more.resolveActivity(getPackageManager()) != null)
            addRow(panel, Strings.t("More sources"), LineIcon.LIST, false, false, regular, () -> start(more));

        FrameLayout.LayoutParams pp = new FrameLayout.LayoutParams(px(Style.PANEL_W), -1, Gravity.END);
        pp.setMargins(0, px(Style.PANEL_MARGIN), px(Style.PANEL_MARGIN), px(Style.PANEL_MARGIN));
        root.addView(panel, pp);
        setContentView(root);

        // Slide in from the right, as Control Center does.
        panel.setTranslationX(px(640));
        panel.animate().translationX(0).setDuration(260).setInterpolator(new DecelerateInterpolator()).start();
        now.requestFocus();
    }

    // The input button pressed again while the list is open: the next row, round to the top.
    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (rows.isEmpty()) return;
        View focused = getCurrentFocus();
        int at = rows.indexOf(focused);
        rows.get((at + 1) % rows.size()).requestFocus();
    }

    @Override
    protected void onStop() {
        super.onStop();
        finish(); // Home, or anything else in front: it's gone, not waiting behind
    }

    private void goHome() {
        start(new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED));
    }

    private void openHdmi(String id) {
        InputPlayer player = InputPlayer.active;
        if (player != null) {
            player.show(id); // already in Glasshouse's player: switch there
            finish();
            return;
        }
        MainActivity.openInput(this, id, true);
        finish();
    }

    private void start(Intent i) {
        try { startActivity(new Intent(i).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (Exception ignored) {}
        finish();
    }

    // A row like Control Center's: icon, name, then a green dot (something's on there) and a tick (it's on
    // screen now). White with dark ink when focused.
    private View addRow(LinearLayout panel, String label, int[] iconOps, boolean signal, boolean current,
                        Typeface tf, final Runnable go) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(px(20), 0, px(20), 0);
        final GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(px(Style.RADIUS_TILE));
        bg.setColor(Color.TRANSPARENT);
        row.setBackground(bg);
        final List<ImageView> icons = new ArrayList<>();
        ImageView icon = new ImageView(this);
        icon.setImageDrawable(new LineIcon(iconOps));
        icons.add(icon);
        row.addView(icon, new LinearLayout.LayoutParams(px(40), px(40)));
        final TextView t = new TextView(this);
        t.setText(label);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(Style.BODY));
        t.setTextColor(Style.INK);
        t.setTypeface(tf);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.leftMargin = px(24);
        row.addView(t, lp);
        if (signal) {
            View dot = new View(this);
            GradientDrawable d = new GradientDrawable();
            d.setShape(GradientDrawable.OVAL);
            d.setColor(0xFF34C759);
            dot.setBackground(d);
            LinearLayout.LayoutParams dp = new LinearLayout.LayoutParams(px(14), px(14));
            dp.leftMargin = px(16);
            row.addView(dot, dp);
        }
        if (current) {
            ImageView tick = new ImageView(this);
            tick.setImageDrawable(new LineIcon(LineIcon.CHECK));
            icons.add(tick);
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(px(32), px(32));
            cp.leftMargin = px(16);
            row.addView(tick, cp);
        }
        row.setFocusable(true);
        row.setOnFocusChangeListener((v, has) -> {
            bg.setColor(has ? Style.FOCUS : Color.TRANSPARENT);
            t.setTextColor(has ? Style.FOCUS_INK : Style.INK);
            for (ImageView i : icons) {
                if (has) i.setColorFilter(new PorterDuffColorFilter(Style.FOCUS_INK, PorterDuff.Mode.SRC_IN));
                else i.clearColorFilter();
            }
        });
        row.setOnClickListener(v -> go.run());
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, px(Style.ROW_H));
        rp.topMargin = px(8);
        panel.addView(row, rp);
        rows.add(row);
        return row;
    }

    private int px(int v) {
        return Math.round(v * scale);
    }
}
