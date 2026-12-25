package com.zaid.fbplaylist;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

/** Design-system rows used by the lists page, sheets and settings page. Kept separate so they can be rendered on their own. */
final class Rows {
    interface BoolCb { void on(boolean v); }
    private final Context c;
    Rows(Context c) { this.c = c; }

    int dp(int v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }
    int pal(int attr) { TypedValue t = new TypedValue(); c.getTheme().resolveAttribute(attr, t, true); return t.data; }
    Typeface tf(int res) { try { return Build.VERSION.SDK_INT >= 26 ? c.getResources().getFont(res) : null; } catch (Exception e) { return null; } }
    GradientDrawable rr(int color, int rdp) { GradientDrawable g = new GradientDrawable(); g.setColor(color); g.setCornerRadius(dp(rdp)); return g; }
    TextView tv(CharSequence s, int sp, int color, int fontRes) {
        TextView t = new TextView(c);
        t.setText(s); t.setTextSize(sp); t.setTextColor(color);
        Typeface f = tf(fontRes); if (f != null) t.setTypeface(f);
        return t;
    }
    LinearLayout.LayoutParams lp(int w, int h, int l, int t, int r, int b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h); p.setMargins(dp(l), dp(t), dp(r), dp(b)); return p;
    }

    /** One design row: 80x48 thumb (dot when current), title, small subtitle. */
    View designRow(CharSequence name, CharSequence sub, boolean cur, View.OnClickListener l) {
        LinearLayout row = new LinearLayout(c);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(8), dp(8), dp(8), dp(8));
        row.setBackground(rr(cur ? pal(R.attr.pElev) : pal(R.attr.pSurface), 14));
        FrameLayout th = new FrameLayout(c);
        th.setBackground(rr(pal(R.attr.pBorder), 10));
        if (cur) { View dot = new View(c); dot.setBackgroundResource(R.drawable.bg_dot); th.addView(dot, new FrameLayout.LayoutParams(dp(10), dp(10), Gravity.CENTER)); }
        row.addView(th, lp(dp(80), dp(48), 0, 0, 12, 0));
        LinearLayout meta = new LinearLayout(c); meta.setOrientation(LinearLayout.VERTICAL);
        TextView n = tv(name, 16, cur ? pal(R.attr.pAcc) : pal(R.attr.pText), R.font.tajawal_medium); n.setMaxLines(1); n.setEllipsize(TextUtils.TruncateAt.END);
        meta.addView(n);
        if (sub != null && sub.length() > 0) meta.addView(tv(sub, 12, pal(R.attr.pTer), R.font.tajawal_regular));
        row.addView(meta, new LinearLayout.LayoutParams(0, -2, 1));
        row.setOnClickListener(l);
        LinearLayout wrap = new LinearLayout(c); wrap.addView(row, new LinearLayout.LayoutParams(-1, -2));
        wrap.setLayoutParams(lp(-1, -2, 0, 0, 0, 8));
        return wrap;
    }

    View designRowSimple(CharSequence name, boolean cur, View.OnClickListener l) {
        LinearLayout row = new LinearLayout(c);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), 0, dp(16), 0);
        row.setBackground(rr(cur ? pal(R.attr.pElev) : pal(R.attr.pSurface), 14));
        row.addView(tv(name, 16, cur ? pal(R.attr.pAcc) : pal(R.attr.pText), R.font.tajawal_medium), new LinearLayout.LayoutParams(0, -2, 1));
        if (cur) { ImageView k = new ImageView(c); k.setImageResource(R.drawable.ic_check); row.addView(k, new LinearLayout.LayoutParams(dp(20), dp(20))); }
        row.setOnClickListener(l);
        row.setLayoutParams(lp(-1, dp(56), 0, 0, 0, 8));
        return row;
    }

    /** Settings row: title with optional description under it (takes the free width), then an optional value text and an optional control at the end. */
    /** Puts his row icon at the start of a settings row. */
    View withIcon(View row, int iconRes) {
        if (!(row instanceof LinearLayout)) return row;
        ImageView ic = new ImageView(c);
        ic.setImageResource(iconRes);
        ic.setColorFilter(pal(R.attr.pSec));
        ic.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(22), dp(22));
        p.setMarginEnd(dp(14));
        ((LinearLayout) row).addView(ic, 0, p);
        return row;
    }

    /** His red outlined danger button: warning triangle, red label, red hairline border. */
    View dangerButton(CharSequence label, View.OnClickListener l) {
        LinearLayout row = new LinearLayout(c);
        row.setGravity(Gravity.CENTER);
        row.setBackgroundResource(R.drawable.bg_danger_outline);
        row.setMinimumHeight(dp(52));
        row.setPadding(dp(16), dp(12), dp(16), dp(12));
        row.setClickable(true); row.setFocusable(true);
        ImageView ic = new ImageView(c);
        ic.setImageResource(R.drawable.ic_warn);
        ic.setColorFilter(0xFFFF5C6C);
        ic.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(20), dp(20));
        p.setMarginEnd(dp(10));
        row.addView(ic, p);
        row.addView(tv(label, 16, 0xFFFF5C6C, R.font.tajawal_medium));
        row.setOnClickListener(l);
        return row;
    }

    View settingsRow(CharSequence label, CharSequence sub, CharSequence value, View trailing, View.OnClickListener l) {
        LinearLayout row = new LinearLayout(c);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(56));
        row.setPadding(dp(16), dp(10), dp(16), dp(10));
        LinearLayout text = new LinearLayout(c); text.setOrientation(LinearLayout.VERTICAL);
        text.addView(tv(label, 16, pal(R.attr.pText), R.font.tajawal_regular), new LinearLayout.LayoutParams(-1, -2));
        if (sub != null && sub.length() > 0) {
            TextView d = tv(sub, 13, pal(R.attr.pTer), R.font.tajawal_regular);
            text.addView(d, lp(-1, -2, 0, 2, 0, 0));
        }
        row.addView(text, new LinearLayout.LayoutParams(0, -2, 1));
        if (value != null) { TextView v = tv(value, 14, pal(R.attr.pSec), R.font.tajawal_regular); v.setPadding(dp(12), 0, 0, 0); row.addView(v, new LinearLayout.LayoutParams(-2, -2)); }
        if (trailing != null) {
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
            p.setMarginStart(dp(12));
            row.addView(trailing, p);
        }
        if (l != null) row.setOnClickListener(l);
        return row;
    }

    /** His home card: the list's first picture on top, then video count, list name and percentage with a thin accent bar. */
    View homeListCard(CharSequence name, CharSequence count, int pct, ImageView thumb, View.OnClickListener l) {
        LinearLayout card = new LinearLayout(c);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(rr(pal(R.attr.pSurface), 20));
        card.setPadding(dp(10), dp(10), dp(10), dp(12));
        card.setClickable(true); card.setFocusable(true);
        if (thumb != null) {
            thumb.setClipToOutline(true);
            LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(-1, dp(64));
            tp.setMargins(0, 0, 0, dp(10));
            card.addView(thumb, tp);
        }
        TextView nm = tv(name, 15, pal(R.attr.pText), R.font.tajawal_bold);
        nm.setMaxLines(2); nm.setEllipsize(TextUtils.TruncateAt.END);
        card.addView(nm, new LinearLayout.LayoutParams(-1, -2));
        TextView cnt = tv(count, 12, pal(R.attr.pSec), R.font.tajawal_regular);
        cnt.setMaxLines(1); cnt.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-1, -2);
        cp.setMargins(0, dp(2), 0, dp(8));
        card.addView(cnt, cp);
        LinearLayout pctRow = new LinearLayout(c);
        pctRow.setGravity(Gravity.CENTER_VERTICAL);
        pctRow.addView(tv(pct + "%", 12, pal(R.attr.pSec), R.font.tajawal_medium));
        android.widget.ProgressBar bar = new android.widget.ProgressBar(c, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100); bar.setProgress(Math.max(0, Math.min(100, pct)));
        bar.setProgressDrawable(c.getDrawable(R.drawable.hud_progress));
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(0, dp(4), 1);
        bp.setMarginStart(dp(8));
        pctRow.addView(bar, bp);
        card.addView(pctRow, new LinearLayout.LayoutParams(-1, -2));
        card.setOnClickListener(l);
        return card;
    }

    View listPageCard(CharSequence name, CharSequence count, int pct, ImageView thumb, View more, View.OnClickListener l) {
        LinearLayout row = new LinearLayout(c);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(rr(pal(R.attr.pSurface), 18));
        row.setPadding(dp(14), dp(14), dp(8), dp(14));
        if (thumb != null) { LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(dp(96), dp(96)); tp.setMarginEnd(dp(14)); thumb.setClipToOutline(true); row.addView(thumb, tp); }
        LinearLayout meta = new LinearLayout(c); meta.setOrientation(LinearLayout.VERTICAL);
        TextView n = tv(name, 16, pal(R.attr.pText), R.font.tajawal_bold);
        n.setMaxLines(2); n.setEllipsize(TextUtils.TruncateAt.END);
        meta.addView(n);
        meta.addView(tv(count, 12, pal(R.attr.pSec), R.font.tajawal_regular), lp(-1, -2, 0, 2, 0, 6));
        LinearLayout barRow = new LinearLayout(c); barRow.setGravity(Gravity.CENTER_VERTICAL);
        android.widget.ProgressBar bar = new android.widget.ProgressBar(c, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100); bar.setProgress(Math.max(0, Math.min(100, pct)));
        bar.setProgressDrawable(c.getDrawable(R.drawable.hud_progress));
        barRow.addView(bar, new LinearLayout.LayoutParams(0, dp(4), 1));
        TextView pv = tv(pct + "%", 11, pal(R.attr.pTer), R.font.tajawal_regular);
        pv.setPadding(dp(8), 0, 0, 0);
        barRow.addView(pv);
        meta.addView(barRow);
        row.addView(meta, new LinearLayout.LayoutParams(0, -2, 1));
        if (more != null) row.addView(more, new LinearLayout.LayoutParams(dp(44), dp(44)));
        row.setOnClickListener(l);
        LinearLayout wrap = new LinearLayout(c);
        wrap.addView(row, new LinearLayout.LayoutParams(-1, -2));
        wrap.setLayoutParams(lp(-1, -2, 0, 0, 0, 10));
        return wrap;
    }

    /** One part on his list page: index number, picture, name and duration, trailing options; the playing row is accent-tinted. */
    View partRowNum(int num, CharSequence title, CharSequence sub, boolean playing, ImageView thumb, View more, View.OnClickListener l) {
        LinearLayout row = new LinearLayout(c);
        row.setGravity(Gravity.CENTER_VERTICAL);
        // his list page: the part that is playing carries an accent border, not just a tint
        android.graphics.drawable.GradientDrawable rbg = new android.graphics.drawable.GradientDrawable();
        rbg.setColor(pal(playing ? R.attr.pElev : R.attr.pSurface));
        rbg.setCornerRadius(dp(16));
        if (playing) rbg.setStroke(dp(2), pal(R.attr.pAcc));
        row.setBackground(rbg);
        row.setPadding(dp(10), dp(10), dp(10), dp(10));
        // his list page: the part number (or the pause disc on the playing part) sits at the row's start, beside the name
        if (playing) {
            ImageView pause = new ImageView(c);
            pause.setImageResource(R.drawable.ic_pause);
            pause.setColorFilter(pal(R.attr.pOnAcc));
            pause.setBackground(rr(pal(R.attr.pAcc), 99));
            pause.setPadding(dp(7), dp(7), dp(7), dp(7));
            LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(dp(30), dp(30));
            pp.setMarginEnd(dp(10));
            row.addView(pause, pp);
        } else {
            TextView idx = tv(String.valueOf(num), 13, pal(R.attr.pTer), R.font.tajawal_medium);
            idx.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(dp(24), -2);
            ip.setMarginEnd(dp(8));
            row.addView(idx, ip);
        }
        LinearLayout meta = new LinearLayout(c); meta.setOrientation(LinearLayout.VERTICAL);
        TextView n = tv(title, 16, playing ? pal(R.attr.pAcc) : pal(R.attr.pText), R.font.tajawal_medium);
        n.setMaxLines(2); n.setEllipsize(TextUtils.TruncateAt.END);
        meta.addView(n);
        if (sub != null && sub.length() > 0) meta.addView(tv(sub, 12, pal(R.attr.pTer), R.font.tajawal_regular));
        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(0, -2, 1);
        mp.setMarginEnd(dp(10));
        row.addView(meta, mp);
        if (thumb != null) { LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(dp(100), dp(60)); tp.setMarginEnd(dp(8)); row.addView(thumb, tp); }   // his rows carry the picture after the name, beside the options
        if (more != null) row.addView(more, new LinearLayout.LayoutParams(dp(40), dp(40)));
        row.setOnClickListener(l);
        LinearLayout wrap = new LinearLayout(c);
        wrap.addView(row, new LinearLayout.LayoutParams(-1, -2));
        wrap.setLayoutParams(lp(-1, -2, 0, 0, 0, 8));
        return wrap;
    }

    LinearLayout settingsCard(View... rows) {
        LinearLayout card = new LinearLayout(c); card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(rr(pal(R.attr.pSurface), 16));
        for (int i = 0; i < rows.length; i++) {
            if (i > 0) { View div = new View(c); div.setBackgroundColor(pal(R.attr.pBorder)); card.addView(div, new LinearLayout.LayoutParams(-1, dp(1))); }
            card.addView(rows[i], new LinearLayout.LayoutParams(-1, -2));
        }
        return card;
    }

    TextView groupLabel(CharSequence s) {
        TextView t = tv(s, 13, pal(R.attr.pTer), R.font.tajawal_medium);
        t.setPadding(dp(8), dp(18), dp(8), dp(8)); return t;
    }

    Switch makeSwitch(boolean init) {
        Switch s2 = new Switch(c);
        s2.setThumbDrawable(c.getDrawable(R.drawable.sw_thumb)); s2.setTrackDrawable(c.getDrawable(R.drawable.sw_track));
        s2.setShowText(false); s2.setChecked(init);
        return s2;
    }

    View switchRow(String title, String sub, boolean init, BoolCb cb) {
        final Switch s2 = makeSwitch(init);
        s2.setOnCheckedChangeListener((b, on) -> cb.on(on));
        return settingsRow(title, sub, null, s2, v -> s2.toggle());
    }

    /** 0 primary, 1 secondary, 2 text, 3 danger. Label is centred both ways. */
    android.widget.Button pillBtn(CharSequence s, int kind) {
        android.widget.Button b = new android.widget.Button(c, null, 0, kind == 0 || kind == 3 ? R.style.BtnPrimary : kind == 1 ? R.style.BtnSecondary : R.style.BtnText);
        b.setText(s);
        b.setGravity(Gravity.CENTER);
        if (kind == 3) { b.setBackground(rr(0xFFFF5C6C, 28)); b.setTextColor(0xFF04111F); }   // 6.3:1 on the red in both themes
        return b;
    }

    /** Text-only part row for the playlist sheet: no thumbnail, a thin divider under it. */
    View partRow(CharSequence name, CharSequence sub, boolean cur, View.OnClickListener l) {
        LinearLayout wrap = new LinearLayout(c); wrap.setOrientation(LinearLayout.VERTICAL);
        LinearLayout row = new LinearLayout(c);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(52));
        row.setPadding(dp(8), dp(10), dp(8), dp(10));
        LinearLayout meta = new LinearLayout(c); meta.setOrientation(LinearLayout.VERTICAL);
        TextView n = tv(name, 16, cur ? pal(R.attr.pAcc) : pal(R.attr.pText), R.font.tajawal_medium); n.setMaxLines(1); n.setEllipsize(TextUtils.TruncateAt.END);
        meta.addView(n);
        if (sub != null && sub.length() > 0) meta.addView(tv(sub, 12, pal(R.attr.pTer), R.font.tajawal_regular));
        row.addView(meta, new LinearLayout.LayoutParams(0, -2, 1));
        if (cur) { View dot = new View(c); dot.setBackgroundResource(R.drawable.bg_dot); row.addView(dot, new LinearLayout.LayoutParams(dp(10), dp(10))); }
        row.setOnClickListener(l);
        wrap.addView(row, new LinearLayout.LayoutParams(-1, -2));
        View div = new View(c); div.setBackgroundColor(pal(R.attr.pBorder)); wrap.addView(div, new LinearLayout.LayoutParams(-1, dp(1)));
        return wrap;
    }

    /** A row picture: rounded corners, filled edge to edge, placeholder background until a picture is there. */
    ImageView thumbView() {
        ImageView v = new ImageView(c);
        v.setBackgroundResource(R.drawable.bg_thumb);
        v.setClipToOutline(true);
        v.setScaleType(ImageView.ScaleType.CENTER_CROP);
        v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return v;
    }

    /** One link in the manage-links page: title, short address, trailing options button, thin divider. */
    View linkRow(CharSequence title, CharSequence sub, boolean cur, View trailing, View.OnClickListener l) {
        return linkRow(title, sub, cur, trailing, null, l);
    }

    /** Same row with the video's picture at its start (null keeps the row text only). */
    View linkRow(CharSequence title, CharSequence sub, boolean cur, View trailing, ImageView thumb, View.OnClickListener l) {
        LinearLayout wrap = new LinearLayout(c); wrap.setOrientation(LinearLayout.VERTICAL);
        LinearLayout row = new LinearLayout(c);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(60));
        row.setPadding(dp(8), dp(8), dp(0), dp(8));
        if (thumb != null) row.addView(thumb, lp(dp(80), dp(48), 0, 0, 12, 0));
        LinearLayout meta = new LinearLayout(c); meta.setOrientation(LinearLayout.VERTICAL);
        TextView n = tv(title, 16, cur ? pal(R.attr.pAcc) : pal(R.attr.pText), R.font.tajawal_medium); n.setMaxLines(2); n.setEllipsize(TextUtils.TruncateAt.END);
        meta.addView(n);
        TextView s = tv(sub, 12, pal(R.attr.pTer), R.font.tajawal_regular); s.setMaxLines(1); s.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        s.setTextDirection(View.TEXT_DIRECTION_LTR); s.setGravity(Gravity.START);
        meta.addView(s);
        row.addView(meta, new LinearLayout.LayoutParams(0, -2, 1));
        if (trailing != null) row.addView(trailing, new LinearLayout.LayoutParams(dp(44), dp(44)));
        if (l != null) row.setOnClickListener(l);
        wrap.addView(row, new LinearLayout.LayoutParams(-1, -2));
        View div = new View(c); div.setBackgroundColor(pal(R.attr.pBorder)); wrap.addView(div, new LinearLayout.LayoutParams(-1, dp(1)));
        return wrap;
    }

    /** Short address for display: no scheme or www, no query. */
    static String shortUrl(String u) {
        if (u == null) return "";
        String x = u.replaceFirst("^https?://(www\\.)?", "");
        int q = x.indexOf('?'); if (q >= 0) x = x.substring(0, q);
        while (x.endsWith("/")) x = x.substring(0, x.length() - 1);
        return x;
    }

    /** Home list row: rounded card, name and count, no thumbnail; a dot marks the current list. */
    View listCard(CharSequence name, CharSequence sub, boolean cur, View.OnClickListener l) {
        LinearLayout row = new LinearLayout(c);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(12), dp(16), dp(12));
        row.setBackground(rr(cur ? pal(R.attr.pElev) : pal(R.attr.pSurface), 14));
        LinearLayout meta = new LinearLayout(c); meta.setOrientation(LinearLayout.VERTICAL);
        TextView n = tv(name, 16, cur ? pal(R.attr.pAcc) : pal(R.attr.pText), R.font.tajawal_medium); n.setMaxLines(1); n.setEllipsize(TextUtils.TruncateAt.END);
        meta.addView(n);
        if (sub != null && sub.length() > 0) meta.addView(tv(sub, 12, pal(R.attr.pTer), R.font.tajawal_regular));
        row.addView(meta, new LinearLayout.LayoutParams(0, -2, 1));
        if (cur) { View dot = new View(c); dot.setBackgroundResource(R.drawable.bg_dot); row.addView(dot, lp(dp(10), dp(10), 12, 0, 0, 0)); }
        row.setOnClickListener(l);
        LinearLayout wrap = new LinearLayout(c); wrap.addView(row, new LinearLayout.LayoutParams(-1, -2));
        wrap.setLayoutParams(lp(-1, -2, 0, 0, 0, 8));
        return wrap;
    }
}
