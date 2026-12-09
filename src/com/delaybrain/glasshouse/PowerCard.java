package com.delaybrain.glasshouse;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.content.res.Resources;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;

// Holding the power button: Android asks "Power off? Do you want to shut down?" in a plain dialog of its
// own. The button never reaches an app, but the dialog does show up for HomeGuard, so it gets a glass
// card in front of it, in Glasshouse's look. The card only stands in for it: "Turn off" presses the
// dialog's own OK (an app can't shut a TV down itself), "Cancel" or Back closes it. The dialog is told
// apart by its own words, in whatever language the TV has, read from Android itself.
final class PowerCard {
    private static final long GIVE_UP_MS = 60_000; // Android's dialog went away by itself: so does this
    private static final int CARD_W = 1120, CARD_H = 470; // Android's dialog is about 990 x 395

    private final AccessibilityService service;
    private final WindowManager wm;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final float scale;
    private View shown;
    private WindowManager.LayoutParams shownParams;

    PowerCard(AccessibilityService service) {
        this.service = service;
        this.wm = (WindowManager) service.getSystemService(Context.WINDOW_SERVICE);
        this.scale = service.getResources().getDisplayMetrics().widthPixels / 1920f;
    }

    // True for Android's "shut down?" dialog: a window of the system ("android") with its title or question.
    static boolean isShutdownQuestion(AccessibilityEvent e) {
        if (e.getPackageName() == null || !"android".contentEquals(e.getPackageName())) return false;
        String title = systemString("power_off"), question = systemString("shutdown_confirm_question");
        List<CharSequence> texts = e.getText();
        if (texts == null) return false;
        for (CharSequence t : texts) {
            if (t == null) continue;
            String s = t.toString().trim();
            if ((question != null && s.equals(question)) || (title != null && s.equals(title))) return true;
        }
        return false;
    }

    private static String systemString(String name) {
        try {
            int id = Resources.getSystem().getIdentifier(name, "string", "android");
            return id == 0 ? null : Resources.getSystem().getString(id).trim();
        } catch (Exception e) {
            return null;
        }
    }

    boolean showing() {
        return shown != null;
    }

    // Built ahead (when HomeGuard starts, and again after each use), so it's up in the first frame after
    // Android's dialog: building it then took a quarter of a second, long enough to see the dialog.
    private FrameLayout ready;
    private LinearLayout readyCard;
    private View readyFocus;

    void prepare() {
        if (ready != null) return;
        Typeface regular = MainActivity.font(false), semibold = MainActivity.font(true);
        FrameLayout root = new FrameLayout(service) {
            @Override
            public boolean dispatchKeyEvent(KeyEvent ev) {
                if (ev.getKeyCode() == KeyEvent.KEYCODE_BACK) {
                    if (ev.getAction() == KeyEvent.ACTION_UP) cancel();
                    return true;
                }
                return super.dispatchKeyEvent(ev);
            }
        };
        root.setBackgroundColor(Style.DIM);

        LinearLayout card = new LinearLayout(service);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setPadding(px(64), px(56), px(64), px(52));
        card.setGravity(Gravity.CENTER);

        View icon = new View(service);
        icon.setBackground(new LineIcon(LineIcon.POWER));
        card.addView(icon, new LinearLayout.LayoutParams(px(72), px(72)));
        TextView head = text(Strings.t("Turn the TV off?"), Style.TITLE, Style.INK, semibold);
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(-2, -2);
        hp.topMargin = px(24);
        card.addView(head, hp);
        TextView how = text(Strings.t("Completely off, not just standby. Press the power button to turn it on again."),
                Style.BODY, Style.INK_2, regular);
        LinearLayout.LayoutParams wp = new LinearLayout.LayoutParams(-2, -2);
        wp.topMargin = px(10);
        card.addView(how, wp);

        LinearLayout buttons = new LinearLayout(service);
        buttons.setGravity(Gravity.CENTER);
        View off = button(Strings.t("Turn off"), regular, this::turnOff);
        View keep = button(Strings.t("Cancel"), regular, this::cancel);
        buttons.addView(off, buttonParams());
        buttons.addView(keep, buttonParams());
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-2, -2);
        bp.topMargin = px(44);
        card.addView(buttons, bp);

        root.addView(card, new FrameLayout.LayoutParams(px(CARD_W), px(CARD_H), Gravity.CENTER));
        ready = root;
        readyCard = card;
        readyFocus = off;
    }

    // The glass without a copy of the page: the menus' glass over the solid panel colour, never see-through.
    private android.graphics.drawable.Drawable solidGlass() {
        GradientDrawable solid = new GradientDrawable();
        solid.setCornerRadius(px(Style.RADIUS_PANEL));
        solid.setColor(Style.PANEL);
        return new android.graphics.drawable.LayerDrawable(new android.graphics.drawable.Drawable[] {solid,
                new LiquidGlass(px(Style.RADIUS_PANEL), Math.max(1, px(Style.STROKE)), Style.LIQUID_TINT, null, null)});
    }

    void show(long started) {
        if (shown != null) return;
        prepare();
        final FrameLayout root = ready;
        final LinearLayout card = readyCard;
        ready = null;
        // Large enough to cover Android's dialog under it completely, and never see-through. First the solid
        // glass, at once; over the home screen the menus' glass over a blurred copy of the page then fades in
        // (making that copy is what takes the time).
        final android.graphics.drawable.Drawable first = solidGlass();
        card.setBackground(first);
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT);
        try {
            wm.addView(root, lp);
            shownParams = lp;
        } catch (Exception e) {
            return; // then Android's own dialog stays, as without Glasshouse
        }
        shown = root;
        // At once and opaque: a fade-in would let Android's dialog show through for its length.
        readyFocus.requestFocus();
        android.util.Log.i("HomeGuard", "power card up " + (android.os.SystemClock.uptimeMillis() - started) + " ms after the dialog");
        handler.postDelayed(this::hide, GIVE_UP_MS);
        handler.postDelayed(() -> {
            if (shown != root) return;
            int sw = service.getResources().getDisplayMetrics().widthPixels, sh = service.getResources().getDisplayMetrics().heightPixels;
            int cw = px(CARD_W), ch = px(CARD_H);
            android.graphics.drawable.Drawable glass = MainActivity.glassOverHome(
                    new android.graphics.Rect((sw - cw) / 2, (sh - ch) / 2, (sw + cw) / 2, (sh + ch) / 2));
            if (glass == null || shown != root) return;
            android.graphics.drawable.TransitionDrawable t = new android.graphics.drawable.TransitionDrawable(
                    new android.graphics.drawable.Drawable[] {first, glass});
            t.setCrossFadeEnabled(false); // the solid glass stays under it while it fades in: nothing shows through
            card.setBackground(t);
            t.startTransition(200);
        }, 50);
    }

    // Android's dialog has OK focused: OK on the remote, sent the way an accessibility service can (Android
    // 13 and newer), presses it. Older Android: the card goes and the dialog is left to answer.
    private void turnOff() {
        answer(android.os.Build.VERSION.SDK_INT >= 33 ? AccessibilityService.GLOBAL_ACTION_DPAD_CENTER : -1);
    }

    void cancel() {
        if (shown != null) answer(AccessibilityService.GLOBAL_ACTION_BACK);
    }

    // Android's dialog gets the answer, then the card goes. Getting the focus back makes the dialog announce
    // itself again: that's not a new question, so it doesn't bring the card back for a moment.
    private void answer(final int action) {
        if (shown == null) return;
        handler.removeCallbacksAndMessages(null);
        quietUntil = android.os.SystemClock.uptimeMillis() + 2000;
        if (action < 0) { hide(); return; }
        // The card stays in front, but lets go of the buttons: they're Android's dialog's again, so the
        // answer goes there, and the dialog closes (or the TV shuts down) behind the card. Then the card goes.
        try {
            shownParams.flags |= WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
            wm.updateViewLayout(shown, shownParams);
        } catch (Exception e) {
            hide(); // then as before: the card first, the answer after
        }
        // The dialog announces itself again once it has the buttons back (HomeGuard then calls fire()); if
        // that doesn't come, the answer goes anyway after a while.
        pending = action;
        handler.postDelayed(this::fire, 700);
        android.util.Log.i("HomeGuard", "power card answered " + action);
    }

    private int pending = -1;

    // Android's dialog is in front again, with the buttons: true while an answer waits for it.
    boolean answering() {
        return pending >= 0;
    }

    // Sends the waiting answer to Android's dialog, then the card goes.
    void fire() {
        if (pending < 0) return;
        int action = pending;
        pending = -1;
        handler.removeCallbacksAndMessages(null);
        boolean done = service.performGlobalAction(action);
        android.util.Log.i("HomeGuard", "power card sent " + action + " " + done);
        handler.postDelayed(this::hide, 500);
    }

    private long quietUntil;

    // False for a moment after the card was answered (see answer()).
    boolean mayShow() {
        return android.os.SystemClock.uptimeMillis() > quietUntil;
    }

    void hide() {
        handler.removeCallbacksAndMessages(null);
        pending = -1;
        if (shown == null) return;
        try { wm.removeView(shown); } catch (Exception ignored) {}
        shown = null;
        handler.postDelayed(this::prepare, 3000); // the next one ready, in the TV's language of then
    }

    private View button(String label, Typeface tf, final Runnable click) {
        final TextView t = text(label, Style.LABEL, Style.INK, tf);
        t.setGravity(Gravity.CENTER);
        t.setPadding(px(44), 0, px(44), 0);
        final GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(px(32));
        bg.setColor(Style.GLASS);
        bg.setStroke(Math.max(1, px(Style.STROKE)), Style.GLASS_STROKE);
        t.setBackground(bg);
        t.setFocusable(true);
        t.setOnFocusChangeListener((v, has) -> {
            bg.setColor(has ? Style.FOCUS : Style.GLASS);
            t.setTextColor(has ? Style.FOCUS_INK : Style.INK);
            v.animate().scaleX(has ? Style.SCALE_SMALL : 1f).scaleY(has ? Style.SCALE_SMALL : 1f).setDuration(150).start();
        });
        t.setOnClickListener(v -> click.run());
        return t;
    }

    private LinearLayout.LayoutParams buttonParams() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, px(64));
        lp.leftMargin = lp.rightMargin = px(12);
        return lp;
    }

    private TextView text(String s, int size, int color, Typeface tf) {
        TextView t = new TextView(service);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(size));
        t.setTextColor(color);
        t.setTypeface(tf);
        t.setGravity(Gravity.CENTER);
        return t;
    }

    private int px(int v) {
        return Math.round(v * scale);
    }
}
