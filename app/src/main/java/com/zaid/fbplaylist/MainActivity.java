package com.zaid.fbplaylist;

import android.app.AlertDialog;
import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.SurfaceView;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ArrayAdapter;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import androidx.webkit.JavaScriptReplyProxy;
import androidx.webkit.WebMessageCompat;
import androidx.webkit.WebViewAssetLoader;
import androidx.webkit.WebViewCompat;
import androidx.webkit.WebViewFeature;

import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.common.VideoSize;
import androidx.media3.common.AudioAttributes;
import androidx.media3.common.C;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.source.MediaSource;
import androidx.media3.exoplayer.dash.DashMediaSource;
import androidx.media3.exoplayer.DefaultLoadControl;
import androidx.media3.datasource.DefaultDataSource;
import androidx.media3.common.MimeTypes;
import androidx.media3.exoplayer.source.MergingMediaSource;
import androidx.media3.exoplayer.source.ProgressiveMediaSource;

import org.json.JSONObject;

import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@androidx.media3.common.util.UnstableApi
public class MainActivity extends android.app.Activity {
    static final String ORIGIN = "https://appassets.androidplatform.net";
    static final long HIDE_DELAY_MS = 3000;
    static final long LOAD_TIMEOUT_MS = 25000;
    static final long EMBED_HINT_MS = 8000;
    static final int ERR_NET = 0, ERR_EMBED = 1, ERR_LOGIN = 2, ERR_INVALID = 3, ERR_RESOLVE = 4;
    static final int REPEAT_NONE = 0, REPEAT_LIST = 1, REPEAT_ONE = 2;
    static final Pattern URLP = Pattern.compile("https?://[^\\s]+");

    SharedPreferences prefs;
    PlaylistStore store;
    SharedVideos shared;      // standalone shared videos (own storage, never in a list)
    String sharedUrl;         // the standalone video that is open right now (null in a normal list)
    boolean dark;
    int idx = 0;
    int repeat = REPEAT_NONE;
    double lastPos = 0;
    double pendingResume = 0;
    int token = 0;
    boolean bg = false;   // the app is not in the foreground: a load that finishes now stays paused
    boolean started = false, playing = false, bridgeOk = false, fullscreen = false, controlsShown = false;
    String currentError = null;
    boolean pageMode = false;                       // playing on Facebook's own video page instead of the embed
    final java.util.Set<String> pageUrls = new java.util.HashSet<>();   // parts the user chose to play that way
    /** Fixed script, never built from page or user text. Reads only the first video's state: ended,paused,time,duration. */
    static final String PAGE_STATE_JS = "(function(){var v=document.querySelector('video');if(!v)return '';"
        + "return (v.ended?1:0)+','+(v.paused?1:0)+','+(isFinite(v.currentTime)?v.currentTime:0)+','+(isFinite(v.duration)?v.duration:0);})()";
    boolean touchLocked;                            // his lock chip: taps do not bring the controls back until it is tapped
    boolean pageStyled = true;                      // clean "video only" view; off shows Facebook's own page controls
    final java.util.Map<String, String> assetJs = new java.util.HashMap<>();
    /** Fixed scripts that ship inside the app (assets/page_*.js). Never built from page or user text. */
    String asset(String name) {
        String v = assetJs.get(name);
        if (v == null) {
            try (java.io.InputStream in = getAssets().open(name)) {
                java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream();
                byte[] b = new byte[4096]; int n;
                while ((n = in.read(b)) > 0) o.write(b, 0, n);
                v = o.toString("UTF-8");
            } catch (java.io.IOException e) { v = ""; }
            assetJs.put(name, v);
        }
        return v;
    }
    void pageStyle(boolean on) {
        if (!pageMode) return;
        pageStyled = on;
        web.evaluateJavascript(asset(on ? "page_style_on.js" : "page_style_off.js"), null);
        overlay.setVisibility(on && started ? View.VISIBLE : View.GONE);   // Facebook's own controls get taps when styling is off
        findViewById(R.id.btn_fbview).setAlpha(on ? 1f : 0.6f);
    }
    static final long PAGE_FIND_TIMEOUT_MS = 25000;

    final Handler h = new Handler(Looper.getMainLooper());
    WebView web, resolver;
    WebViewAssetLoader assetLoader;
    View overlay, controls, loadingView, statePanel, emptyPanel, homeFab;
    TextView title, stateMsg;
    ImageButton btnPlay; View btnRepeat, videoBox, lowerPage, topBar, rootView;
    int sbH;
    Dialog openDialog;
    // Native player (Media3). Used when the app resolves the video files itself; shows no Facebook content.
    SurfaceView surface;
    ExoPlayer player;
    boolean nativeMode; long lastSave;
    FbResolver.Result nres;
    int nMode, nCur, nVidW, nVidH, nActiveH; boolean nRefetched, nSdTried;
    String nUrl;
    final Runnable nativeTick = new Runnable() { @Override public void run() {
        if (player != null && nativeMode) {
            if (started) { updateSeekUi(); long now = android.os.SystemClock.uptimeMillis(); if (now - lastSave > 1000) { lastSave = now; lastPos = player.getCurrentPosition() / 1000.0; saveProgress(); saveDuration(); maybePrefetch(); } }
            h.postDelayed(this, 500);
        } } };
    /** Controls hide 3 s after the last touch while a video plays. A paused video keeps them on screen. */
    boolean nextPending; int nextLeft, nextTarget;   // end-of-part "next" card state
    final Runnable hideRunnable = () -> { if (nextPending || (started && isPausedNow())) return; hideControls(); };
    boolean isPausedNow() { return nativeMode && player != null ? !player.getPlayWhenReady() : !playing; }
    int loadPhase; long lastDurSaved;

    @Override protected void onCreate(Bundle b) {
        prefs = getSharedPreferences("pl", MODE_PRIVATE);
        dark = prefs.getBoolean("dark", true);
        setTheme(Scheme.styleId(Scheme.current(prefs), dark));
        super.onCreate(b);
        setContentView(R.layout.activity_main);
        if (android.os.Build.VERSION.SDK_INT >= 28)
            getWindow().getAttributes().layoutInDisplayCutoutMode = android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        // The window extends under the status bar so showing or hiding it never moves the video.
        // The top control bar is pushed down by the status bar height so it sits below the clock when both show.
        {
            int sbId = getResources().getIdentifier("status_bar_height", "dimen", "android");
            int sb = sbId > 0 ? getResources().getDimensionPixelSize(sbId) : dp(24);
            sbH = sb;
            for (int id : new int[]{R.id.top_bar, R.id.err_top, R.id.home_col}) { View tb = findViewById(id); tb.setPadding(tb.getPaddingLeft(), tb.getPaddingTop() + sb, tb.getPaddingRight(), tb.getPaddingBottom()); }
            View tbar = findViewById(R.id.top_bar); tbar.getLayoutParams().height = dp(48) + sb;
        ((android.view.ViewGroup.MarginLayoutParams) findViewById(R.id.next_card).getLayoutParams()).topMargin = dp(48) + sb + dp(8);   // 48dp bar below the status bar
            int nbId = getResources().getIdentifier("navigation_bar_height", "dimen", "android");
            int nb = nbId > 0 ? getResources().getDimensionPixelSize(nbId) : 0;
            View fab = findViewById(R.id.home_fab_add);
            android.widget.FrameLayout.LayoutParams fabLp = (android.widget.FrameLayout.LayoutParams) fab.getLayoutParams();
            fabLp.bottomMargin += nb; navH = nb;
            fab.setLayoutParams(fabLp);
        }
        applySystemUi(false);

        store = new PlaylistStore(this, prefs, getString(R.string.list_default_name));
        shared = new SharedVideos(prefs);
        prefs.edit().remove("page_urls").apply();   // page mode is per session now; native is tried first for every part
        repeat = prefs.getInt("repeat", REPEAT_NONE);
        idx = store.resumeIdx(store.curId);
        lastPos = store.resumePos(store.curId);
        pendingResume = lastPos;
        if (idx < 0 || idx >= store.items.size()) { idx = 0; lastPos = 0; pendingResume = 0; }
        lastPos = PlaybackPolicy.startPos(resumeOn(), lastPos); pendingResume = lastPos;

        web = findViewById(R.id.web);
        surface = findViewById(R.id.native_surface);
        findViewById(R.id.btn_quality).setOnClickListener(v -> { poke(); showQuality(); });
        findViewById(R.id.hud).setOnTouchListener(new View.OnTouchListener() {
            boolean drag = false; int pos = 0;
            @Override public boolean onTouch(View hv, MotionEvent e) {
                View bar = findViewById(R.id.hud_bar);
                if (player == null || player.getDuration() <= 0) return false;
                if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
                    drag = e.getY() >= bar.getTop() - dp(22) && e.getY() <= bar.getBottom() + dp(22);
                    if (!drag) return false;
                    seeking = true;
                }
                if (!drag) return false;
                float w = Math.max(1, bar.getWidth());
                pos = SeekMath.clampBar(Math.round(SeekMath.BAR_MAX * (e.getX() - bar.getLeft()) / w));
                ((android.widget.ProgressBar) bar).setProgress(pos);
                ((TextView) findViewById(R.id.hud_pos)).setText(clock(SeekMath.posFor(pos, player.getDuration())));
                if (e.getActionMasked() == MotionEvent.ACTION_UP || e.getActionMasked() == MotionEvent.ACTION_CANCEL) {
                    drag = false; seeking = false;
                    if (e.getActionMasked() == MotionEvent.ACTION_UP) player.seekTo(SeekMath.posFor(pos, player.getDuration()));
                }
                return true;
            }
        });
        ((SeekBar) findViewById(R.id.seek)).setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int pr, boolean user) {
                long dd = player != null ? player.getDuration() : 0;
                if (user && dd > 0) {
                    String t = clock(SeekMath.posFor(pr, dd));
                    ((TextView) findViewById(R.id.seek_pos)).setText(t);
                    showSeekBubble(sb, t);
                }
            }
            @Override public void onStartTrackingTouch(SeekBar sb) { seeking = true; h.removeCallbacks(hideRunnable); }
            @Override public void onStopTrackingTouch(SeekBar sb) {
                seeking = false; findViewById(R.id.seek_bubble).setVisibility(View.INVISIBLE);
                if (player != null && player.getDuration() > 0) player.seekTo(SeekMath.posFor(sb.getProgress(), player.getDuration()));
                poke();
            }
        });
        overlay = findViewById(R.id.touch_overlay);
        controls = findViewById(R.id.lower);
        lowerPage = controls; videoBox = findViewById(R.id.video_box); topBar = findViewById(R.id.top_bar); rootView = findViewById(R.id.root);
        loadingView = findViewById(R.id.loading);
        statePanel = findViewById(R.id.state_panel);
        emptyPanel = findViewById(R.id.empty_panel);
        homeFab = findViewById(R.id.home_fab_add);
        homeFab.setOnClickListener(v -> showAddSmart());
        title = findViewById(R.id.title);
        stateMsg = findViewById(R.id.state_msg);
        btnPlay = findViewById(R.id.btn_play);
        btnRepeat = findViewById(R.id.btn_repeat);
        findViewById(R.id.btn_err_home).setOnClickListener(v -> showHome());
        View.OnClickListener skipNext = v -> { cancelNextCountdown(); poke(); goNext(true); };
        findViewById(R.id.next_card).setOnClickListener(skipNext);
        findViewById(R.id.next_skip).setOnClickListener(skipNext);
        findViewById(R.id.btn_more).setOnClickListener(v -> { poke(); showMore(v); });
        findViewById(R.id.home_add_first).setOnClickListener(v -> showAddSmart());

        setupWebView();
        setupResolver();
        setupControls();
        applyThemeToControls();
        updateRepeatIcon();
        setupA11y();
        refresh();
        if (b == null) showSplash();
        if (b == null && (getIntent().getFlags() & Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) == 0) handleShare(getIntent());
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleShare(intent);
    }

    /** A share of Facebook links plays the first one on its own (single-video mode). Nothing is added to any list. */
    void handleShare(Intent intent) {
        if (!ShareIntent.isFreshShare(intent)) return;
        intent.putExtra(ShareIntent.EXTRA_HANDLED, true);   // a recreate must not run this share again
        List<String> links = ShareIntent.linksFrom(intent);
        if (links.isEmpty()) { Toast.makeText(this, R.string.paste_none, Toast.LENGTH_LONG).show(); return; }
        shared.addAll(links, getString(R.string.single_title));   // every link is kept; the first one plays
        if (links.size() > 1) Toast.makeText(this, getString(R.string.shared_saved_fmt, links.size()), Toast.LENGTH_LONG).show();
        if (openDialog != null) { openDialog.dismiss(); openDialog = null; }
        if (listsDialog != null) { listsDialog.dismiss(); listsDialog = null; }
        playStandalone(links.get(0));
    }

    /** Opens one saved standalone video on its own (from a share or from the home card). Playback is go(0, 0), unchanged. */
    void playStandalone(String url) {
        if (!store.single && player != null && started) lastPos = player.getCurrentPosition() / 1000.0;
        saveProgress();   // the list's resume point is stored BEFORE enterSingle switches the writes off
        sharedUrl = url;
        SharedVideos.Entry se = shared.find(url);
        double from = se == null ? 0 : PlaybackPolicy.startPos(resumeOn(), se.pos);
        store.enterSingle(url, getString(R.string.single_title));
        go(0, from);         // go() loads store.items[0]; errors show Retry and never skip on their own
    }

    /** Home card "last shared video": title, address, "could not play" badge and the count of other saved shares. */
    void refreshSharedCard() {
        SharedVideos.Entry e = shared.last();
        View card = findViewById(R.id.shared_card);
        card.setVisibility(e == null ? View.GONE : View.VISIBLE);
        View sharedLabel = findViewById(R.id.home_shared_label);
        if (sharedLabel != null) sharedLabel.setVisibility(e == null ? View.GONE : View.VISIBLE);   // no shared video, no section header
        if (e == null) return;
        ((TextView) findViewById(R.id.shared_title)).setText(e.title);
        ((TextView) findViewById(R.id.shared_detail)).setText(e.url.replaceFirst("^https?://(www\\.)?", ""));
        findViewById(R.id.shared_failed).setVisibility(e.failed ? View.VISIBLE : View.GONE);
        ((TextView) findViewById(R.id.shared_failed)).setTextColor(dark ? 0xFFFF5C6C : 0xFFB3261E);   // readable on both themes
        TextView cnt = findViewById(R.id.shared_count);
        String info = (shared.size() > 1 ? getString(R.string.shared_count_fmt, shared.size()) : "") + (shared.size() > 1 && e.pos >= 1 ? "\n" : "") + (e.pos >= 1 ? getString(R.string.shared_pos_fmt, clock((long) (e.pos * 1000))) : "");
        cnt.setVisibility(info.isEmpty() ? View.GONE : View.VISIBLE);
        cnt.setText(info);
        findViewById(R.id.shared_delete).setOnClickListener(v -> confirmDeleteShared(e.url));
        android.widget.ImageView sth = findViewById(R.id.shared_thumb);
        sth.setClipToOutline(true);
        String sk = PlaylistStore.keyOf(e.url);
        sth.setTag(sk);
        Thumbs.show(this, sth, sk);
        Thumbs.ensure(this, prefs, e.url, sk, sth);
        card.setContentDescription(getString(R.string.shared_last) + ", " + e.title + (e.failed ? ", " + getString(R.string.shared_failed) : "") + ", " + getString(R.string.play));
        card.setOnClickListener(v -> playStandalone(e.url));
        // every other saved share: one tappable row each, so every saved link can be played (never added to a list)
        android.widget.LinearLayout list = findViewById(R.id.shared_list);
        list.removeAllViews();
        list.setVisibility(shared.size() > 1 ? View.VISIBLE : View.GONE);
        for (int i = 1; i < shared.size(); i++) {
            SharedVideos.Entry r = shared.items.get(i);
            TextView row = new TextView(this);
            row.setMinHeight(dp(56)); row.setGravity(android.view.Gravity.CENTER_VERTICAL); row.setPadding(dp(16), dp(8), dp(4), dp(8));
            row.setLayoutDirection(View.LAYOUT_DIRECTION_LTR); row.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
            row.setMaxLines(3); row.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE); row.setTextSize(14);
            row.setTypeface(tf(R.font.tajawal_regular));
            row.setTextColor(dark ? pal(R.attr.pText) : 0xFF14171C);
            row.setCompoundDrawablePadding(dp(12));
            android.graphics.drawable.Drawable pi = getDrawable(R.drawable.ic_play_arrow).mutate(); pi.setTint(0xFF2E9BFF); pi.setBounds(0, 0, dp(24), dp(24));
            row.setCompoundDrawablesRelative(pi, null, null, null);
            String shortUrl = r.url.replaceFirst("^https?://(www\\.)?", "");
            row.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);   // each line follows its own language
            row.setText(shortUrl + (r.failed ? "\n" + getString(R.string.shared_failed) : "") + (r.pos >= 1 ? "\n" + getString(R.string.shared_pos_fmt, clock((long) (r.pos * 1000))) : ""));
            row.setContentDescription(getString(R.string.shared_last) + ", " + shortUrl + (r.failed ? ", " + getString(R.string.shared_failed) : "") + ", " + getString(R.string.play));
            row.setClickable(true); row.setFocusable(true);
            row.setOnClickListener(v -> playStandalone(r.url));
            android.widget.ImageButton del = new android.widget.ImageButton(this);
            del.setImageResource(R.drawable.ic_delete); del.setColorFilter(dark ? 0xFFA3ABB8 : 0xFF5B6472);
            del.setBackgroundResource(R.drawable.bg_home_card); del.setBackground(null);
            del.setContentDescription(getString(R.string.shared_delete));
            del.setOnClickListener(v -> confirmDeleteShared(r.url));
            android.widget.LinearLayout line = new android.widget.LinearLayout(this);
            line.setBackgroundResource(R.drawable.bg_home_card); line.setLayoutDirection(View.LAYOUT_DIRECTION_LTR); line.setGravity(android.view.Gravity.CENTER_VERTICAL);
            line.addView(row, new android.widget.LinearLayout.LayoutParams(0, -2, 1f));
            line.addView(del, new android.widget.LinearLayout.LayoutParams(dp(48), dp(48)));
            android.widget.LinearLayout.LayoutParams rlp = new android.widget.LinearLayout.LayoutParams(-1, -2); rlp.topMargin = dp(8);
            list.addView(line, rlp);
        }
    }

    void confirmDeleteShared(String url) {
        new AlertDialog.Builder(this).setMessage(R.string.shared_delete_title)
            .setPositiveButton(R.string.shared_delete_yes, (d, w) -> { shared.remove(url); if (url.equals(sharedUrl)) sharedUrl = null; refreshSharedCard(); })
            .setNegativeButton(R.string.cancel, null).show();
    }

    /** A single video has no "next": error texts that send the user to the next part are swapped for Retry / Facebook / Home wording. */
    String singleErrorText(String msg) {
        int[][] pairs = {
            {R.string.err_load, R.string.err_load_single}, {R.string.err_login, R.string.err_login_single},
            {R.string.err_embed, R.string.err_embed_single}, {R.string.err_page, R.string.err_page_single},
            {R.string.err_native_none, R.string.err_native_none_single}, {R.string.err_native_net, R.string.err_native_net_single}};
        for (int[] p : pairs) {
            String plain = getString(p[0]);
            if (msg.startsWith(plain)) return getString(p[1]) + msg.substring(plain.length());
        }
        return msg;
    }

    /** Leaves single-video mode: the real list and its resume point come back untouched. */
    void leaveSingle() {
        if (!store.single) return;
        store.exitSingle(); sharedUrl = null;
        idx = store.resumeIdx(store.curId);
        lastPos = store.resumePos(store.curId);
        if (idx < 0 || idx >= store.items.size()) { idx = 0; lastPos = 0; }
        pendingResume = lastPos;
        applySingleUi();
    }

    /** A single video has no list: no parts button, no previous/next. */
    void applySingleUi() {
        boolean s = store.single;
        findViewById(R.id.btn_list).setVisibility(s ? View.GONE : View.VISIBLE);
        findViewById(R.id.btn_prev).setVisibility(s ? View.INVISIBLE : View.VISIBLE);
        findViewById(R.id.btn_next).setVisibility(s ? View.INVISIBLE : View.VISIBLE);
        findViewById(R.id.btn_load_next).setVisibility(s ? View.GONE : View.VISIBLE);
    }

    // ---------- setup ----------

    void setupWebView() {
        web.setBackgroundColor(Color.BLACK);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        s.setSupportMultipleWindows(false);
        assetLoader = new WebViewAssetLoader.Builder()
            .setDomain("appassets.androidplatform.net")
            .addPathHandler("/assets/", new WebViewAssetLoader.AssetsPathHandler(this))
            .build();

        bridgeOk = WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER);
        if (bridgeOk && WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
            // The bridge is injected only into pages whose origin is exactly the local asset origin.
            java.util.Set<String> rules = new java.util.HashSet<>(java.util.Collections.singletonList(ORIGIN));
            WebViewCompat.addWebMessageListener(web, "fbBridge", rules, new WebViewCompat.WebMessageListener() {
                @Override public void onPostMessage(WebView v, WebMessageCompat msg, Uri sourceOrigin, boolean isMainFrame, JavaScriptReplyProxy reply) {
                    if (!isMainFrame || sourceOrigin == null) return;
                    String so = sourceOrigin.toString();
                    if (!ORIGIN.equals(so)) return;
                    String data = msg.getData();
                    if (data != null) onPlayerEvent(data);
                }
            });
        }
        web.setWebViewClient(new WebViewClient() {
            @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                return assetLoader.shouldInterceptRequest(r.getUrl());
            }
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                Uri u = r.getUrl();
                String host = u.getHost() == null ? "" : u.getHost().toLowerCase(java.util.Locale.ROOT);
                boolean local = ("https".equals(u.getScheme()) && host.equals("appassets.androidplatform.net")) || "about".equals(u.getScheme());
                boolean fb = "https".equals(u.getScheme()) && (host.equals("facebook.com") || host.endsWith(".facebook.com") || host.equals("fb.watch") || host.equals("connect.facebook.net"));
                if (fb && pageMode) {
                    String path = u.getPath() == null ? "" : u.getPath();
                    if (path.startsWith("/login") || path.startsWith("/checkpoint")) {   // stop, never try to get past it
                        showError(getString(R.string.err_login), ERR_LOGIN);
                        return true;
                    }
                }
                if (local || fb) return false;
                return true; // Facebook-only navigation: block everything else, never hand URLs to other apps
            }
        });
        web.setWebChromeClient(new WebChromeClient());
    }

    /** Hidden WebView that follows a share link redirect to find the direct video link. It has no bridge. */
    int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    void setupResolver() {
        resolver = new WebView(this);
        resolver.getSettings().setJavaScriptEnabled(true);
        resolver.getSettings().setAllowFileAccess(false);
        resolver.getSettings().setAllowContentAccess(false);
        resolver.getSettings().setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
    }

    void setupControls() {
        findViewById(R.id.btn_list).setOnClickListener(v -> { poke(); showPlaylist(false); });
        findViewById(R.id.btn_full).setOnClickListener(v -> { poke(); toggleFullscreen(); });
        findViewById(R.id.btn_prev).setOnClickListener(v -> { poke(); go(idx - 1 < 0 ? (repeat == REPEAT_LIST ? store.items.size() - 1 : 0) : idx - 1, 0); });
        findViewById(R.id.btn_next).setOnClickListener(v -> { poke(); goNext(true); });
        findViewById(R.id.btn_back10).setOnClickListener(v -> { poke(); seekBy(-10000); });
        findViewById(R.id.btn_fwd10).setOnClickListener(v -> { poke(); seekBy(10000); });
        findViewById(R.id.btn_play).setOnClickListener(v -> { poke(); v.announceForAccessibility(getString(playing ? R.string.playing_state_pause : R.string.playing_state_play)); js(playing ? "pause()" : "play()"); });
        btnRepeat.setOnClickListener(v -> { poke(); setRepeat((repeat + 1) % 3, true); });
        findViewById(R.id.btn_retry).setOnClickListener(v -> go(idx, lastPos));
        findViewById(R.id.btn_err_next).setOnClickListener(v -> goNext(true));
        findViewById(R.id.btn_err_home2).setOnClickListener(v -> showHome());
        findViewById(R.id.btn_load_retry).setOnClickListener(v -> go(idx, lastPos));
        findViewById(R.id.btn_load_next).setOnClickListener(v -> goNext(true));
        findViewById(R.id.btn_page).setOnClickListener(v -> {
            if (store.items.isEmpty()) return;
            String u = store.items.get(idx).url;
            if (!PlaylistStore.validHost(u)) return;
            pageUrls.add(u);
            go(idx, 0);
        });
        findViewById(R.id.btn_open_fb).setOnClickListener(v -> {
            // User-tapped only, and only for a link that passed the Facebook host check.
            if (store.items.isEmpty()) return;
            String u = store.items.get(idx).url;
            if (!PlaylistStore.validLink(u)) return;
            try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(u))); } catch (Exception ignored) { }
        });
        findViewById(R.id.home_continue).setOnClickListener(v -> go(idx, lastPos));
        findViewById(R.id.home_first).setOnClickListener(v -> go(0, 0));
        findViewById(R.id.home_settings).setOnClickListener(v -> showSettings());
        findViewById(R.id.btn_home).setOnClickListener(v -> showHome());
        findViewById(R.id.btn_lock).setOnClickListener(v -> {
            touchLocked = !touchLocked;
            ((TextView) findViewById(R.id.lock_label)).setText(touchLocked ? R.string.lock_touch : R.string.unlock_touch);
            findViewById(R.id.lock_icon).setAlpha(touchLocked ? 1f : 0.6f);
            findViewById(R.id.btn_lock).announceForAccessibility(getString(touchLocked ? R.string.lock_touch : R.string.unlock_touch));
            if (touchLocked) hideControls(); else showControls();
        });
        findViewById(R.id.btn_add).setOnClickListener(v -> { poke(); if (store.single) showAddSmart(); else showAddLinks(store.current()); });
        findViewById(R.id.btn_gear).setOnClickListener(v -> { poke(); showSettings(); });
        findViewById(R.id.btn_ext).setOnClickListener(v -> findViewById(R.id.btn_open_fb).performClick());
        findViewById(R.id.btn_fbview).setOnClickListener(v -> { poke(); pageStyle(!pageStyled); });
        // One tap shows or hides the controls (as before). In the native player a double tap seeks 10 s: left half back, right half forward.
        if (pgSlop < 0) pgSlop = android.view.ViewConfiguration.get(this).getScaledTouchSlop();
        final android.view.GestureDetector gd = new android.view.GestureDetector(this, new android.view.GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDown(android.view.MotionEvent e) { return true; }
            @Override public boolean onSingleTapUp(android.view.MotionEvent e) { tapOverlay(); return true; }
            @Override public boolean onDoubleTap(android.view.MotionEvent e) {
                if (!started) return true;
                long d = SeekMath.sideDelta(e.getX(), overlay.getWidth());
                if (d != 0) { seekBy(d); flashSeek(d > 0); }
                return true;
            }
        });
        overlay.setOnTouchListener((v, e) -> {
            switch (e.getActionMasked()) {
                case android.view.MotionEvent.ACTION_DOWN:
                    pgStartX = e.getX(); pgStartY = e.getY(); pgDy = 0; pgVertical = false;
                    return gd.onTouchEvent(e);
                case android.view.MotionEvent.ACTION_MOVE: {
                    float dx = e.getX() - pgStartX, dy = e.getY() - pgStartY;
                    if (!pgVertical && Math.abs(dy) > pgSlop && Math.abs(dy) > Math.abs(dx)) {
                        pgVertical = true;                       // mostly vertical: this is the feed, not a tap or a double-tap seek
                        android.view.MotionEvent cancel = android.view.MotionEvent.obtain(e);
                        cancel.setAction(android.view.MotionEvent.ACTION_CANCEL);
                        gd.onTouchEvent(cancel); cancel.recycle();
                    }
                    if (pgVertical) {
                        pgDy = dy;
                        videoBox.setTranslationY(dy * 0.7f);     // the video follows the finger, with a little resistance
                        return true;
                    }
                    return gd.onTouchEvent(e);
                }
                case android.view.MotionEvent.ACTION_UP:
                case android.view.MotionEvent.ACTION_CANCEL:
                    if (pgVertical) { settlePage(e.getActionMasked() == android.view.MotionEvent.ACTION_CANCEL); return true; }
                    boolean r = gd.onTouchEvent(e);
                    if (e.getActionMasked() == android.view.MotionEvent.ACTION_UP) v.performClick();
                    return r;
                default:
                    return gd.onTouchEvent(e);
            }
        });
    }

    // ---------- vertical feed (Instagram-style): drag up for the previous video, drag down for the next ----------

    float pgStartX, pgStartY, pgDy; boolean pgVertical;
    int pgSlop = -1;

    /** True when the playlist has a video in that direction. A single shared video has no neighbours, so it never pages. */
    boolean pageHas(int dir) {
        if (store.single || store.items.isEmpty()) return false;
        int t = idx + dir;
        return t >= 0 && t < store.items.size();
    }

    /** Lets the dragged video settle: past the threshold it slides out and the neighbour loads, otherwise it returns into place. */
    void settlePage(boolean cancelled) {
        final int h = videoBox.getHeight() > 0 ? videoBox.getHeight() : rootView.getHeight();
        final int dir = pgDy < 0 ? -1 : 1;                        // finger up = previous, finger down = next, exactly as asked
        final boolean move = !cancelled && Math.abs(pgDy) > Math.max(dp(90), h * 0.16f) && pageHas(dir);
        pgVertical = false;
        videoBox.animate().translationY(move ? (dir < 0 ? -h : h) : 0).setDuration(move ? 150 : 140).withEndAction(() -> {
            videoBox.setTranslationY(0);
            if (!move) return;
            if (dir < 0) go(idx - 1 < 0 ? (repeat == REPEAT_LIST ? store.items.size() - 1 : 0) : idx - 1, 0);   // same as the previous button
            else goNext(true);                                                                                  // same as the next button
        }).start();
    }

    void tapOverlay() {
        if (touchLocked) { Toast.makeText(this, R.string.unlock_touch, Toast.LENGTH_SHORT).show(); return; }
        hideHint();
        if (pageMode) web.evaluateJavascript(asset("page_unmute.js"), null);
        if (controlsShown && !(started && isPausedNow())) hideControls(); else showControls();   // paused: tools stay
    }

    /** Short "+10" / "-10" mark on the side that was double-tapped. Left and right are the physical screen sides. */
    void flashSeek(boolean right) {
        final TextView t = findViewById(right ? R.id.flash_right : R.id.flash_left);
        t.animate().cancel();
        t.setAlpha(1f); t.setVisibility(View.VISIBLE);
        t.animate().alpha(0f).setStartDelay(250).setDuration(250).withEndAction(() -> t.setVisibility(View.GONE)).start();
    }

    void applyThemeToControls() {
        ((ImageButton) findViewById(R.id.btn_play)).setColorFilter(pal(R.attr.pOnAcc));   // the glyph follows the scheme accent
        title.setTextColor(Color.parseColor("#F5F7FA"));   // text over the video: #F5F7FA on the dark scrim in both themes
    }

    // ---------- playback flow ----------

    /** Loads the item at idx (or shows the empty state). */
    void refresh() {
        if (store.items.isEmpty()) { showEmpty(); return; }
        showHome();
    }

    void showEmpty() { showHome(); }

    /** Start page. Nothing is loaded until the user picks Continue or a part, so a launch never starts a video by itself. */
    void showHome() {
        cancelNextCountdown();
        leaveSingle();
        if (web != null && started) saveProgress();
        token++;
        h.removeCallbacks(hideRunnable);
        keepScreen(false);
        controlsShown = false; hudOff(); hideHint();
        if (fullscreen) { leaveFullscreenState(); setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT); }   // Home after full screen stays portrait, even if the phone is held sideways; the next video unlocks it
        applyLayout();
        applySystemUi(true);
        releasePlayer(); dropPre(); web.setVisibility(View.VISIBLE);
        findViewById(R.id.btn_quality).setVisibility(View.GONE);
        web.loadUrl("about:blank");
        started = false; playing = false;
        overlay.setVisibility(View.GONE);
        loadingView.setVisibility(View.GONE);
        statePanel.setVisibility(View.GONE);
        if (!store.items.isEmpty() && (idx < 0 || idx >= store.items.size())) idx = 0;
        refreshHomeText();
        emptyPanel.setVisibility(View.VISIBLE);
        homeFab.setVisibility(View.VISIBLE);
        title.setText("");
        applyLayout();
    }

    void go(int i, double resumeAt) {
        if (!fullscreen && getRequestedOrientation() == android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT) { h.removeCallbacks(unlockRun); setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED); }   // a video was opened: rotation is free again
        if (store.items.isEmpty()) { showEmpty(); return; }
        if (i < 0 || i >= store.items.size()) return;
        cancelNextCountdown();
        idx = i; lastPos = resumeAt; pendingResume = 0; zeroFallback = false;
        saveProgress();
        token++; started = false; playing = false; currentError = null; pageMode = false; pageStyled = true;
        updateSeekEnabled();
        releasePlayer(); web.setVisibility(View.VISIBLE);
        if (pre != null && (store.items.isEmpty() || !pre.url.equals(PlaylistStore.canonical(store.items.get(idx).url)))) dropPre();
        findViewById(R.id.btn_fbview).setVisibility(View.GONE);
        setQualityLoading();
        applySingleUi();
        store.setFinished(store.curId, false);
        hideHint();
        final int my = token;
        keepScreen(false);
        updatePlayIcon();
        emptyPanel.setVisibility(View.GONE);
        homeFab.setVisibility(View.GONE);
        statePanel.setVisibility(View.GONE);
        overlay.setVisibility(View.GONE);   // pass-through until playback really starts
        loadingView.setVisibility(View.VISIBLE);
        PlaylistStore.Item it = store.items.get(idx);
        // a missing picture is fetched again after playback has begun: never in the same breath as the video request
        h.postDelayed(() -> Thumbs.ensure(this, prefs, it.url, PlaylistStore.keyOf(it.url), null), 5000);
        shownForStart = false;
        startLoadingUi(my);
        updateInfo();
        showControls();
        if (!bridgeOk) { showError(getString(R.string.err_bridge), ERR_NET); return; }
        String c = PlaylistStore.canonical(it.url);
        if (PlaylistStore.isYoutube(it.url)) showError(getString(R.string.err_yt_gone), ERR_INVALID);
        else if (PlaylistStore.pageModeFor(pageUrls, it.url)) playPage(c != null ? c : it.url, my);
        else if (c != null) play(c, resumeAt, my);
        else if (PlaylistStore.validHost(it.url)) resolve(it.url, my);
        else showError(getString(R.string.err_invalid), ERR_INVALID);
    }

    void goNext(boolean manual) {
        int n = store.items.size();
        if (n == 0) return;
        int nx = PlaylistStore.nextIndex(idx, n, repeat, true);
        if (nx >= 0) go(nx, 0);
        else {
            Toast.makeText(this, R.string.end_of_list, Toast.LENGTH_SHORT).show();
            if (!manual) showControls();
        }
    }

    String lastSeenShape = "no redirect seen";

    void resolve(String shareUrl, final int my) {
        lastSeenShape = "no redirect seen";
        showLoadingText(getString(R.string.resolving));
        resolver.setWebViewClient(new WebViewClient() {
            boolean done = false;
            boolean check(String url) {
                if (done || my != token) return false;
                lastSeenShape = PlaylistStore.shapeOf(url);
                if (url.contains("/login")) { done = true; showError(getString(R.string.err_login), ERR_LOGIN); return true; }
                String c = PlaylistStore.canonical(url);
                if (c != null) { done = true; store.setResolved(idx, c); play(c, lastPos, my); return true; }
                return false;
            }
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                String x = r.getUrl().toString();
                check(x);
                return !PlaylistStore.validHost(x);
            }
            @Override public void onPageFinished(WebView v, String url) {
                if (check(url)) return;
                final String[] ids = StoryPost.idsOf(url);
                if (ids != null && !done && my == token) { tryStory(v, ids, my, 0); }
            }
            void tryStory(final WebView v, final String[] ids, final int tk, final int attempt) {
                v.evaluateJavascript("(function(){return document.documentElement.outerHTML})()", raw -> {
                    if (done || tk != token) return;
                    String page = null;
                    try { if (raw != null && raw.length() > 2 && raw.length() < 8_000_000) page = new org.json.JSONArray("[" + raw + "]").getString(0); } catch (Exception ignored) { }
                    final String html = page;
                    new Thread(() -> {
                        final StoryPost.Outcome o = StoryPost.find(html, ids[0]);
                        h.post(() -> {
                            if (done || tk != token) return;
                            if (o.videoId != null) {
                                done = true;
                                String c = StoryPost.canonicalFor(ids[1], o.videoId);
                                store.setResolved(idx, c); play(c, lastPos, tk);
                            } else {
                                lastSeenShape = PlaylistStore.shapeOf("https://www.facebook.com/story.php?story_fbid=" + ids[0] + "&id=" + (ids[1] == null ? "" : ids[1])) + " " + o.diag;
                                if (attempt < 1) h.postDelayed(() -> tryStory(v, ids, tk, attempt + 1), 2500);
                            }
                        });
                    }).start();
                });
            }
        });
        resolver.loadUrl(shareUrl);
        h.postDelayed(() -> { if (my == token && !started && currentError == null && PlaylistStore.canonical(store.items.get(idx).url) == null) showError(getString(R.string.err_resolve) + "\n[" + lastSeenShape + "]", ERR_RESOLVE); }, LOAD_TIMEOUT_MS);
    }

    void playEmbed(String canonicalUrl, double resumeAt, final int my) {
        if (my != token) return;
        try { android.webkit.CookieManager.getInstance().setAcceptThirdPartyCookies(web, false); } catch (Exception ignored) { }
        try {
            String url = ORIGIN + "/assets/player.html?h=" + URLEncoder.encode(canonicalUrl, "UTF-8")
                + "&t=" + my + "&p=" + (long) resumeAt;
            web.loadUrl(url);
        } catch (Exception e) { showError(getString(R.string.err_load), ERR_NET); return; }
        // Facebook's refusal page ("can't be embedded") sends no event at all, not even ready, so this timer
        // starts when loading starts, not on an event from the page.
        h.postDelayed(() -> { if (my == token && !started && currentError == null) showError(getString(R.string.err_embed), ERR_EMBED); }, EMBED_HINT_MS);
        h.postDelayed(() -> { if (my == token && !started && currentError == null) showError(getString(R.string.err_load), ERR_NET); }, LOAD_TIMEOUT_MS);
    }


    // ---------- native player ----------

    int savedQuality() { return prefs.getInt("q_height", 0); }   // 0 = Auto (adaptive)

    /** Free playback: the app asks Facebook as the Lite app and plays from the Lite video front, the same thing the Lite app does. Whether the carrier counts that data as free depends on the carrier and the SIM offer, so the app does not promise it. */
    boolean zeroRateOn() { return prefs.getBoolean("zero_rate", true); }
    boolean zeroFallback;    // this attempt already stepped back to normal data
    boolean askingFallback;  // the normal-data question is on screen

    /** Finds the video files on the phone (one user-initiated page request per part) and plays them with Media3. */
    void play(String canonicalUrl, double resumeAt, final int my) {
        if (my != token) return;
        try { android.webkit.CookieManager.getInstance().setAcceptThirdPartyCookies(web, false); } catch (Exception ignored) { }
        nUrl = canonicalUrl; nMode = 0; nRefetched = false; nSdTried = false; nres = null; zeroFallback = false;
        web.loadUrl("about:blank"); web.setVisibility(View.INVISIBLE);
        // A part that was fetched ahead while the previous one played starts from its already-buffered player.
        if (pre != null && pre.url.equals(canonicalUrl) && pre.player != null) {
            Pre p = pre; pre = null;
            startNative(p.res, resumeAt, my, p.player);
            return;
        }
        dropPre();
        resolveNative(my, resumeAt);
    }

    void resolveNative(final int my, final double resumeAt) {
        showLoadingText(getString(R.string.resolving));
        final String url = nUrl;
        final boolean lite = zeroRateOn() && !zeroFallback;
        new Thread(() -> {
            try {
                FbResolver.lite = lite;
                FbResolver.Result r = FbResolver.load(url);
                FbResolver.applyZeroRate(r, lite);   // the media goes through the Lite video front when the setting is on
                h.post(() -> { if (my == token) startNative(r, resumeAt, my, null); });
            } catch (FbResolver.Failure f) {
                final String dm = f.getMessage(); h.post(() -> { if (my == token) nativeFail(f.kind, dm); });
            } catch (Exception e) {
                h.post(() -> { if (my == token) nativeFail(FbResolver.NETWORK, "error"); });
            }
        }, "fb-resolve").start();
    }

    void nativeFail(int kind, String detail) {
        releasePlayer(); web.setVisibility(View.VISIBLE);
        showError(getString(kind == FbResolver.LOGIN ? R.string.err_login : kind == FbResolver.NONE ? R.string.err_native_none : R.string.err_native_net) + (detail == null ? "" : "\n[" + detail + "]"),
            kind == FbResolver.LOGIN || kind == FbResolver.NONE ? ERR_LOGIN : ERR_NET);
    }

    /** Modes: 0 = adaptive DASH (Auto and manual choice), 1 = fixed video file + audio file, 2 = single combined file. */
    String modeName(int m) { return getString(m == 0 ? R.string.mode_adaptive : m == 1 ? R.string.mode_fixed : R.string.mode_single); }

    int effectiveMode(FbResolver.Result r, int mode) {
        if (mode <= 0 && r.dashOk()) return 0;
        if (mode <= 1 && !r.video.isEmpty() && r.audioUrl != null) return 1;
        if (r.muxedHd != null || r.muxedSd != null) return 2;
        return -1;
    }

    DefaultHttpDataSource.Factory httpFactory() {
        return new DefaultHttpDataSource.Factory()
            .setUserAgent(FbResolver.lite ? FbResolver.UA_LITE : "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/151.0 Mobile Safari/537.36")
            .setDefaultRequestProperties(java.util.Collections.singletonMap("Referer", "https://www.facebook.com/"))   // the CDN serves these signed links to the Facebook page that lists them
            .setAllowCrossProtocolRedirects(false);
    }

    /** Builds a prepared player for the result. bufferMaxMs small for a fetch-ahead player. */
    ExoPlayer buildPlayer(FbResolver.Result r, int mode, boolean ahead) {
        MediaSource src;
        DefaultHttpDataSource.Factory http = httpFactory();
        if (mode == 0) {
            String mpd = FbResolver.buildMpd(r);
            String uri = "data:application/dash+xml;base64," + android.util.Base64.encodeToString(mpd.getBytes(java.nio.charset.StandardCharsets.UTF_8), android.util.Base64.NO_WRAP);
            DefaultDataSource.Factory df = new DefaultDataSource.Factory(this, http);
            src = new DashMediaSource.Factory(df).createMediaSource(new MediaItem.Builder().setUri(uri).setMimeType(MimeTypes.APPLICATION_MPD).build());
            nActiveH = 0; nVidW = r.video.get(0).w; nVidH = r.video.get(0).h;
        } else if (mode == 1) {
            FbResolver.Rendition q = FbResolver.choose(r, savedQuality());
            ProgressiveMediaSource.Factory pf = new ProgressiveMediaSource.Factory(http);
            src = new MergingMediaSource(pf.createMediaSource(MediaItem.fromUri(q.url)), pf.createMediaSource(MediaItem.fromUri(r.audioUrl)));
            nActiveH = q.h; nVidW = q.w; nVidH = q.h;
        } else {
            String m = FbResolver.pickMuxed(r, nSdTried);
            src = new ProgressiveMediaSource.Factory(http).createMediaSource(MediaItem.fromUri(m));
            nActiveH = 0;
        }
        ExoPlayer.Builder pb = new ExoPlayer.Builder(this);
        if (ahead) pb.setLoadControl(new DefaultLoadControl.Builder().setBufferDurationsMs(3000, 8000, 1500, 2500).build());   // at most about 8 s ahead
        ExoPlayer p = pb.build();
        p.setAudioAttributes(new AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), !ahead);
        p.setHandleAudioBecomingNoisy(true);
        p.setMediaSource(src);
        p.setPlayWhenReady(false);
        p.prepare();
        return p;
    }

    void startNative(FbResolver.Result r, double resumeAt, final int my, ExoPlayer adopt) {
        h.removeCallbacks(nativeTick);
        ExoPlayer old = player; player = null;
        if (old != null) { try { old.release(); } catch (Exception ignored) { } }
        nres = r; nativeMode = true; started = false;
        int mode = adopt != null ? 0 : effectiveMode(r, nMode);
        if (adopt != null) { mode = effectiveMode(r, 0); }
        if (mode < 0) { nativeFail(FbResolver.NONE, "no playable file"); return; }
        nCur = mode;
        player = adopt != null ? adopt : buildPlayer(r, mode, false);
        if (adopt != null) {
            player.setAudioAttributes(new AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), true);
            nVidW = r.video.isEmpty() ? nVidW : r.video.get(0).w; nVidH = r.video.isEmpty() ? nVidH : r.video.get(0).h;
        }
        final ExoPlayer pl = player;
        player.setVideoSurfaceView(surface);
        surface.setVisibility(View.VISIBLE);
        final Player.Listener l = new Player.Listener() {
            @Override public void onPlaybackStateChanged(int st) {
                if (my != token || pl != player) return;
                if (st == Player.STATE_READY && !started) {
                    started = true; playing = pl.getPlayWhenReady(); currentError = null; h.post(MainActivity.this::startedUi);
                    loadingView.setVisibility(View.GONE); statePanel.setVisibility(View.GONE);
                    overlay.setVisibility(View.VISIBLE);
                    nativeUi(true);
                    keepScreen(!bg && playing); updatePlayIcon();
                    applyTrackChoice();
                    maybeShowHint();
                } else if (st == Player.STATE_ENDED && started) {
                    finishedPlayback();
                }
            }
            @Override public void onTracksChanged(androidx.media3.common.Tracks t) { if (my == token && pl == player) applyTrackChoice(); }
            @Override public void onPlayWhenReadyChanged(boolean pwr, int reason) {
                if (my != token || pl != player || !started) return;
                if (!pwr) showControls(); else poke();   // paused: controls stay; resumed: the normal 3 s timer
            }
            @Override public void onIsPlayingChanged(boolean ip) {
                if (my != token || pl != player || !started) return;
                playing = ip; keepScreen(ip); updatePlayIcon(); if (!ip) saveProgress();
            }
            @Override public void onVideoSizeChanged(VideoSize vs) {
                if (pl == player && vs.width > 0 && vs.height > 0) { nVidW = Math.round(vs.width * vs.pixelWidthHeightRatio); nVidH = vs.height; fitSurface(); }
            }
            @Override public void onPlayerError(PlaybackException e) {
                if (my != token || pl != player) return;
                double pos = started ? pl.getCurrentPosition() / 1000.0 : resumeAt;
                started = false;
                // Fallback ladder: adaptive -> fixed video+audio -> single file -> fresh links once (they expire) -> visible error.
                if (nCur < 2 && effectiveMode(r, nCur + 1) > nCur) { nMode = nCur + 1; startNative(r, pos, my, null); }
                else if (FbResolver.canFallBackToSd(r, nCur, nSdTried)) { nSdTried = true; nMode = 2; startNative(r, pos, my, null); }   // HD file failed (for example a codec this phone lacks): the SD file
                else if (!nRefetched) { nRefetched = true; nMode = 0; releasePlayerKeepSurface(); resolveNative(my, pos); }
                else if (zeroRateOn() && !zeroFallback) {   // the free path failed: normal data is never spent without an answer
                    askDataFallback(pos, my, getString(R.string.err_load) + "\n[" + modeName(nCur) + ": " + e.getErrorCodeName() + "]", nCur);
                }
                else { showLoadError(getString(R.string.err_load) + "\n[" + modeName(nCur) + ": " + e.getErrorCodeName() + "]", nCur); }
            }
        };
        player.addListener(l);
        if (adopt != null) {   // already buffered: events were missed, so apply the current state
            l.onVideoSizeChanged(player.getVideoSize());
            l.onPlaybackStateChanged(player.getPlaybackState());
        }
        if (resumeAt > 1) player.seekTo((long) (resumeAt * 1000));
        player.setPlayWhenReady(!bg);
        fitSurface();
        h.removeCallbacks(nativeTick); h.postDelayed(nativeTick, 500);
    }

    /** Free playback failed: ask once before the app spends normal data. A remembered answer skips the question. */
    void askDataFallback(final double pos, final int my, final String errMsg, final int nCur) {
        int choice = PlaybackPolicy.fallbackChoice(prefs.getString("zero_fallback_choice", ""));
        if (choice == 1) { fallBackToData(pos, my); return; }
        if (choice == 2) { showLoadError(errMsg, nCur); return; }
        if (askingFallback || isFinishing()) return;
        askingFallback = true;
        final android.widget.CheckBox remember = new android.widget.CheckBox(this);
        remember.setText(R.string.zero_ask_remember);
        remember.setChecked(false);
        android.widget.LinearLayout box = new android.widget.LinearLayout(this);
        box.setOrientation(android.widget.LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(4), dp(20), 0);
        box.addView(remember);
        AlertDialog d = new AlertDialog.Builder(this)
            .setTitle(R.string.zero_ask_title)
            .setMessage(R.string.zero_ask_body)
            .setView(box)
            .setPositiveButton(R.string.zero_ask_play, (dlg, w) -> {
                askingFallback = false;
                if (remember.isChecked()) prefs.edit().putString("zero_fallback_choice", "yes").apply();
                fallBackToData(pos, my);
            })
            .setNegativeButton(R.string.cancel, (dlg, w) -> {
                askingFallback = false;
                if (remember.isChecked()) prefs.edit().putString("zero_fallback_choice", "no").apply();
                showLoadError(errMsg, nCur);
            })
            .setOnCancelListener(dlg -> { askingFallback = false; showLoadError(errMsg, nCur); })
            .create();
        d.show();
    }

    /** The user said yes: play the same part over normal data. */
    void fallBackToData(double pos, int my) {
        if (my != token) return;
        zeroFallback = true; nRefetched = false; nMode = 0; releasePlayerKeepSurface(); resolveNative(my, pos);
    }

    /** No free path and no permission to spend data: the ordinary error screen, with its retry and next buttons. */
    void showLoadError(String msg, int nCur) {
        if (isFinishing()) return;
        releasePlayer(); web.setVisibility(View.VISIBLE); showError(msg, ERR_NET);
    }

    /** Applies Auto (the player adapts) or the user's fixed size to the adaptive tracks. No restart, position kept. */
    void applyTrackChoice() {
        if (player == null || nCur != 0) return;
        try {
            androidx.media3.common.TrackSelectionParameters.Builder tb = player.getTrackSelectionParameters().buildUpon();
            int want = savedQuality();
            if (want <= 0) { tb.clearOverridesOfType(C.TRACK_TYPE_VIDEO); }
            else {
                for (androidx.media3.common.Tracks.Group g : player.getCurrentTracks().getGroups()) {
                    if (g.getType() != C.TRACK_TYPE_VIDEO) continue;
                    for (int i = 0; i < g.length; i++) if (g.getTrackFormat(i).height == want)
                        tb.setOverrideForType(new androidx.media3.common.TrackSelectionOverride(g.getMediaTrackGroup(), i));
                }
            }
            player.setTrackSelectionParameters(tb.build());
        } catch (Exception ignored) { }
    }

    // Fetch-ahead of the next part, one part only, started near the end of the current one.
    static final class Pre { String url; FbResolver.Result res; ExoPlayer player; }
    Pre pre; String preWanted; int preToken;

    void maybePrefetch() {
        if (!nativeMode || player == null || !started || pre != null || preWanted != null) return;
        long dur = player.getDuration(), pos = player.getCurrentPosition();
        if (dur <= 0 || dur - pos > 40000) return;
        int nx = PlaylistStore.nextIndex(idx, store.items.size(), repeat, false);
        if (nx < 0 || nx == idx) return;
        final String url = PlaylistStore.canonical(store.items.get(nx).url);
        if (url == null || !PlaylistStore.validHost(url) || pageUrls.contains(store.items.get(nx).url)) return;
        preWanted = url; final int t = ++preToken;
        new Thread(() -> {
            try {
                FbResolver.Result r = FbResolver.load(url);
                h.post(() -> {
                    if (t != preToken || !url.equals(preWanted) || !nativeMode) { return; }
                    int m = effectiveMode(r, 0);
                    if (m != 0) { preWanted = null; return; }   // only the adaptive case is adopted; others load normally
                    Pre p = new Pre(); p.url = url; p.res = r; p.player = buildPlayer(r, 0, true);
                    pre = p;
                });
            } catch (Exception e) { h.post(() -> { if (t == preToken) preWanted = null; }); }
        }, "fb-prefetch").start();
    }

    void dropPre() {
        preToken++; preWanted = null;
        if (pre != null) { try { pre.player.release(); } catch (Exception ignored) { } pre = null; }
    }

    void nativeUi(boolean on) {
        View sr = findViewById(R.id.seek_row);
        if (sr != null) sr.setVisibility(on ? View.VISIBLE : View.GONE);
        if (on) { updateQualityPill(); h.removeCallbacks(blurTick); h.postDelayed(blurTick, 1500); }
        else { findViewById(R.id.btn_quality).setVisibility(View.GONE); h.removeCallbacks(blurTick); findViewById(R.id.video_bg).setVisibility(View.GONE); letterboxed = false; }
        applyLayout();
    }

    static String clock(long ms) { return SeekMath.clock(ms); }

    boolean seeking;
    void updateSeekUi() {
        if (player == null || !started || seeking) return;
        long d = player.getDuration(), p = player.getCurrentPosition();
        SeekBar sb = findViewById(R.id.seek);
        if (d > 0) { sb.setMax(SeekMath.BAR_MAX); sb.setProgress(SeekMath.barFor(p, d)); sb.setSecondaryProgress(SeekMath.barFor(player.getBufferedPosition(), d)); }
        ((TextView) findViewById(R.id.seek_pos)).setText(clock(p));
        ((TextView) findViewById(R.id.seek_dur)).setText(d > 0 ? clock(d) : "");
        ((TextView) findViewById(R.id.hud_pos)).setText(clock(p));
        ((TextView) findViewById(R.id.hud_dur)).setText(d > 0 ? clock(d) : "");
        ((android.widget.ProgressBar) findViewById(R.id.hud_bar)).setProgress(d > 0 ? SeekMath.barFor(p, d) : 0);
    }

    /** Target time above the thumb while dragging. */
    void showSeekBubble(SeekBar sb, String text) {
        TextView bub = findViewById(R.id.seek_bubble);
        bub.setText(text); bub.setVisibility(View.VISIBLE);
        bub.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
        float usable = sb.getWidth() - sb.getPaddingLeft() - sb.getPaddingRight();
        float x = sb.getLeft() + sb.getPaddingLeft() + usable * sb.getProgress() / Math.max(1, sb.getMax()) - bub.getMeasuredWidth() / 2f;
        float max = ((View) sb.getParent()).getWidth() - ((View) sb.getParent()).getPaddingLeft() - bub.getMeasuredWidth();
        bub.setTranslationX(Math.max(0, Math.min(max, x)) - ((View) sb.getParent()).getPaddingLeft());
    }

    /** Playback tools follow the state: loading = all dimmed and off; error = only previous/next stay on; playing or paused = all on. */
    void updateSeekEnabled() {
        boolean seekOn = nativeMode && started && player != null;
        boolean playOn = started;
        boolean navOn = (started || currentError != null) && !nextPending;
        setOn(R.id.btn_back10, seekOn); setOn(R.id.btn_fwd10, seekOn); setOn(R.id.seek, seekOn);
        setOn(R.id.btn_play, playOn); setOn(R.id.btn_prev, navOn); setOn(R.id.btn_next, navOn);
    }
    /** Landscape: the chips move into the main row (one line instead of two), the play button and paddings shrink, so the tools take the smallest bottom strip. */
    boolean chipsInline;
    int navH;
    View fsSpacer;
    void compactForLandscape(boolean land, int W) {
        android.view.ViewGroup row2 = findViewById(R.id.row2), ctl = findViewById(R.id.ctl_row);
        boolean inline = land && W >= dp(600);
        View lower = findViewById(R.id.lower), seekRow = findViewById(R.id.seek_row), play = findViewById(R.id.btn_play);
        lower.setPadding(0, dp(land ? 8 : 40), 0, dp(land ? 4 : 24));
        seekRow.setPadding(seekRow.getPaddingLeft(), 0, seekRow.getPaddingRight(), 0);
        View sk = findViewById(R.id.seek), times = findViewById(R.id.seek_times), bub = findViewById(R.id.seek_bubble);
        sk.getLayoutParams().height = dp(land ? 32 : 48); sk.requestLayout();
        ((android.view.ViewGroup.MarginLayoutParams) times.getLayoutParams()).topMargin = dp(land ? -8 : 0); times.requestLayout();
        ((android.view.ViewGroup.MarginLayoutParams) bub.getLayoutParams()).bottomMargin = dp(land ? -22 : 0); bub.requestLayout();
        ctl.setPadding(ctl.getPaddingLeft(), dp(land ? 0 : 12), ctl.getPaddingRight(), 0);
        android.view.ViewGroup.LayoutParams pl = play.getLayoutParams(); pl.width = pl.height = dp(land ? 56 : 72); play.setLayoutParams(pl);
        // full screen hides the left chips, so an invisible spacer as wide as the exit button keeps the play button centred
        if (fsSpacer == null) { fsSpacer = new View(this); fsSpacer.setVisibility(View.GONE); fsSpacer.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO); ctl.addView(fsSpacer, new android.widget.LinearLayout.LayoutParams(dp(64), 1)); }
        fsSpacer.setVisibility(inline && fullscreen ? View.INVISIBLE : View.GONE);
        if (fsSpacer.getParent() == ctl && ctl.indexOfChild(fsSpacer) != ctl.getChildCount() - 1) { ctl.removeView(fsSpacer); ctl.addView(fsSpacer, new android.widget.LinearLayout.LayoutParams(dp(64), 1)); }
        if (inline == chipsInline) { if (inline) row2.setVisibility(View.GONE); return; }
        chipsInline = inline;
        View left = findViewById(R.id.row2_left), mid = findViewById(R.id.row2_mid), right = findViewById(R.id.row2_right);
        for (View g : new View[]{left, mid, right}) ((android.view.ViewGroup) g.getParent()).removeView(g);
        if (inline) {   // row from the right: parts + full screen, quality, previous ... next, repeat at the far left
            android.widget.LinearLayout.LayoutParams a = new android.widget.LinearLayout.LayoutParams(-2, -2); a.setMarginStart(dp(16));
            android.widget.LinearLayout.LayoutParams b = new android.widget.LinearLayout.LayoutParams(-2, -2); b.setMarginStart(dp(8)); b.setMarginEnd(dp(16));
            android.widget.LinearLayout.LayoutParams c = new android.widget.LinearLayout.LayoutParams(-2, -2); c.setMarginStart(dp(16)); c.setMarginEnd(dp(16));
            ctl.addView(right, 0, a); ctl.addView(mid, 1, b); ctl.addView(left, c);
            row2.setVisibility(View.GONE);
        } else {
            row2.addView(left, new android.widget.LinearLayout.LayoutParams(0, -2, 1f));
            row2.addView(mid, new android.widget.LinearLayout.LayoutParams(-2, -2));
            row2.addView(right, new android.widget.LinearLayout.LayoutParams(0, -2, 1f));
            row2.setVisibility(View.VISIBLE);
        }
    }

    void setOn(int id, boolean on) { View v = findViewById(id); v.setEnabled(on); v.setAlpha(on ? 1f : 0.4f); }

    // ---------- end of a part: "next" card for 5 s with Skip, then the next part ----------
    final Runnable nextRun = new Runnable() {
        @Override public void run() {
            if (!nextPending) return;
            if (--nextLeft <= 0) { int t = nextTarget; cancelNextCountdown(); go(t, 0); }
            else { showNextText(); h.postDelayed(this, 1000); }
        }
    };
    void startNextCountdown(int nx) {
        cancelNextCountdown();
        nextPending = true; nextTarget = nx; nextLeft = 5;
        ((TextView) findViewById(R.id.next_title)).setText(store.items.get(nx).title);
        showNextText();
        View card = findViewById(R.id.next_card);
        card.setVisibility(View.VISIBLE);
        card.bringToFront();   // his overlay is clean: the player chrome never shows through it
        findViewById(R.id.top_bar).setVisibility(View.GONE);
        updateSeekEnabled();
        h.postDelayed(nextRun, 1000);
    }
    void showNextText() {
        findViewById(R.id.top_bar).setVisibility(View.GONE);   // nothing of the player shows around his overlay
        ((TextView) findViewById(R.id.next_sub)).setText(getString(R.string.next_in_fmt, nextLeft));
        ((TextView) findViewById(R.id.next_count)).setText(String.valueOf(nextLeft));
        RingView rv = findViewById(R.id.next_ring);
        if (rv != null) { rv.setColors(pal(R.attr.pAcc), 0x33FFFFFF); rv.setFraction(nextLeft / 5f); }
    }
    void cancelNextCountdown() {
        h.removeCallbacks(nextRun);
        if (!nextPending) return;
        nextPending = false;
        findViewById(R.id.next_card).setVisibility(View.GONE);
        findViewById(R.id.top_bar).setVisibility(View.VISIBLE);
        updateSeekEnabled();
    }

    // ---------- soft blurred background beside a video that is not 16:9 (picture of the video, a few times a minute) ----------
    boolean letterboxed;
    final Runnable blurTick = new Runnable() {
        @Override public void run() {
            if (!nativeMode) return;
            if (started && letterboxed && surface.getVisibility() == View.VISIBLE && surface.getWidth() > 0) {
                try {
                    final android.graphics.Bitmap bm = android.graphics.Bitmap.createBitmap(32, 18, android.graphics.Bitmap.Config.ARGB_8888);
                    android.view.PixelCopy.request(surface, bm, r -> { if (r == android.view.PixelCopy.SUCCESS) setBlurBitmap(bm); }, h);
                } catch (Throwable ignored) { }
            }
            h.postDelayed(this, 2000);
        }
    };
    void setBlurBitmap(android.graphics.Bitmap bm) {
        android.widget.ImageView bg = findViewById(R.id.video_bg);
        bg.setImageBitmap(bm); bg.setAlpha(0.6f); bg.setVisibility(letterboxed ? View.VISIBLE : View.GONE);
    }

    void seekBy(long deltaMs) {
        if (player == null || !started) return;
        player.seekTo(SeekMath.jump(player.getCurrentPosition(), deltaMs, player.getDuration()));
        updateSeekUi();
    }

    boolean tallApplied;
    /** A portrait video on a portrait screen: it gets the whole window instead of the 16:9 region, so it is not shrunk between blurred bars. */
    boolean tallVideo() { return nativeMode && started && nVidW > 0 && nVidH > nVidW && rootView != null && rootView.getHeight() > rootView.getWidth(); }

    void fitSurface() {
        final View root = (View) surface.getParent();
        int W = root.getWidth(), H = root.getHeight();
        if (W == 0 || H == 0 || nVidW <= 0 || nVidH <= 0) { root.post(this::fitSurface); return; }
        float sc = Math.min((float) W / nVidW, (float) H / nVidH);
        android.widget.FrameLayout.LayoutParams lp = new android.widget.FrameLayout.LayoutParams(Math.round(nVidW * sc), Math.round(nVidH * sc), Gravity.CENTER);
        surface.setLayoutParams(lp);
        letterboxed = false;   // no blurred side bars: plain black beside a video that is not 16:9   // a whole-window portrait video has plain black bars, no blur
        if (!letterboxed) findViewById(R.id.video_bg).setVisibility(View.GONE);
        if (tallVideo() != tallApplied) applyLayout();
    }

    void releasePlayerKeepSurface() {
        h.removeCallbacks(nativeTick);
        if (player != null) { try { player.release(); } catch (Exception ignored) { } player = null; }
    }
    void releasePlayer() {
        releasePlayerKeepSurface();
        nativeMode = false;
        if (surface != null) surface.setVisibility(View.GONE);
        nativeUi(false);
    }

    void showQuality() {
        if (nres == null) return;
        h.removeCallbacks(hideRunnable);
        final CharSequence qt = getString(R.string.q_mode_fmt, getString(R.string.quality), modeName(nCur));
        if (nres.video.isEmpty()) { infoSheet(qt, getString(R.string.q_single)); return; }
        final List<FbResolver.Rendition> vs = nres.video;
        final boolean adaptive = nCur == 0;
        String[] names = new String[vs.size() + 1];
        names[0] = adaptive ? getString(R.string.q_auto) : getString(R.string.q_highest, vs.get(0).label());
        for (int i = 0; i < vs.size(); i++) names[i + 1] = vs.get(i).label();
        int cur = 0;
        if (savedQuality() > 0) for (int i = 0; i < vs.size(); i++) if (vs.get(i).h == savedQuality()) cur = i + 1;
        choiceSheet(qt, names, cur, which -> {
            prefs.edit().putInt("q_height", which == 0 ? 0 : vs.get(which - 1).h).apply();
            if (adaptive) { applyTrackChoice(); updateQualityPill(); return; }   // switches live, same position
            double pos = player != null ? player.getCurrentPosition() / 1000.0 : lastPos;
            nMode = 1;
            startNative(nres, pos, token, null);
        });
    }

    void infoSheet(CharSequence titleText, CharSequence msg) {
        final LinearLayout body = new LinearLayout(this); body.setOrientation(LinearLayout.VERTICAL);
        TextView m = tv(msg, 15, pal(R.attr.pSec), R.font.tajawal_regular); m.setLineSpacing(0, 1.2f);
        body.addView(m, lp(-1, -2, 0, 0, 0, 16));
        final Dialog dd = makeSheet(titleText, null, null, body);
        Button c = pillBtn(getString(R.string.close), 1);
        body.addView(c, lp(-1, dp(56), 0, 0, 0, 0));
        c.setOnClickListener(v -> dd.dismiss());
        dd.setOnDismissListener(x -> poke());
        dd.show();
    }

    /** User-chosen mode for parts Facebook will not embed: open the video's own Facebook page and read only its playback state. */
    void playPage(String url, final int my) {
        if (my != token) return;
        if (!PlaylistStore.validHost(url)) { showError(getString(R.string.err_invalid), ERR_INVALID); return; }
        pageMode = true; pageStyled = true;
        findViewById(R.id.btn_fbview).setVisibility(View.VISIBLE);
        findViewById(R.id.btn_fbview).setAlpha(1f);
        loadingView.setVisibility(View.VISIBLE);
        statePanel.setVisibility(View.GONE);
        overlay.setVisibility(View.GONE);   // taps go to Facebook's own player (unmute etc.); back key shows our controls
        web.loadUrl(url);
        pollPage(my, android.os.SystemClock.uptimeMillis());
    }

    void pollPage(final int my, final long t0) {
        h.postDelayed(() -> {
            if (my != token || !pageMode) return;
            web.evaluateJavascript(PAGE_STATE_JS, val -> {
                if (my != token || !pageMode) return;
                double[] st = PlaylistStore.parsePageState(val);
                boolean has = st != null;
                boolean ended = has && st[0] == 1, paused = !has || st[1] == 1;
                double ct = has ? st[2] : 0;
                if (!has) {
                    if (!started && android.os.SystemClock.uptimeMillis() - t0 > PAGE_FIND_TIMEOUT_MS) { showError(getString(R.string.err_page), ERR_NET); return; }
                } else if (!started) {
                    if (!paused && ct > 0) {
                        started = true; playing = true; currentError = null;
                        loadingView.setVisibility(View.GONE);
                        statePanel.setVisibility(View.GONE);
                        keepScreen(true); updatePlayIcon();
                        if (bg) { js("pause()"); playing = false; keepScreen(false); updatePlayIcon(); }   // left the app while loading: stay paused
                        else web.evaluateJavascript(asset("page_unmute.js"), null);   // audio on, as the user opened this part themselves
                        pageStyle(true);
                        maybeShowHint();
                    } else if (android.os.SystemClock.uptimeMillis() - t0 > PAGE_FIND_TIMEOUT_MS) {
                        showError(getString(R.string.err_page), ERR_NET); return;
                    }
                } else {
                    boolean nowPlaying = !paused;
                    if (nowPlaying != playing) { playing = nowPlaying; keepScreen(playing); updatePlayIcon(); if (playing) poke(); else showControls(); }
                    if (pageStyled) web.evaluateJavascript(asset("page_style_on.js"), null);   // Facebook may rebuild the page; keep the view tidy
                    if (ended) { finishedPlayback(); return; }
                }
                pollPage(my, t0);
            });
        }, 1000);
    }

    /** Shared by the embed "finished" event and the page-mode ended state. */
    boolean autoNextOn() { return prefs.getBoolean("auto_next", true); }
    boolean resumeOn() { return prefs.getBoolean("resume", true); }

    void finishedPlayback() {
        playing = false; started = false; lastPos = 0; saveProgress(); updateSeekEnabled();
        keepScreen(false); updatePlayIcon();
        if (store.single) { showControls(); return; }   // a single video just stops at its end
        int nx = PlaybackPolicy.afterEnd(autoNextOn(), idx, store.items.size(), repeat);
        if (!autoNextOn() || nx < 0) store.setFinished(store.curId, true);
        if (!autoNextOn()) { showControls(); return; }
        if (nx == idx) go(nx, 0);                 // repeat-one replays at once
        else if (nx >= 0) startNextCountdown(nx);   // 5 s card with Skip, then the next part
        else { Toast.makeText(this, R.string.end_of_list, Toast.LENGTH_LONG).show(); showControls(); }
    }

    /** Events from player.html. Runs on the UI thread; stale tokens are ignored. */
    void onPlayerEvent(String json) {
        try {
            JSONObject o = new JSONObject(json);
            if (!String.valueOf(token).equals(o.optString("t"))) return;
            String e = o.optString("e");
            switch (e) {
                case "started":
                    started = true; playing = true; currentError = null;
                    loadingView.setVisibility(View.GONE);
                    statePanel.setVisibility(View.GONE);
                    overlay.setVisibility(View.VISIBLE);   // now taps toggle the controls
                    keepScreen(true); updatePlayIcon(); updateSeekEnabled();
                    if (bg) { js("pause()"); playing = false; keepScreen(false); updatePlayIcon(); }   // loaded while the app was left: stay paused
                    findViewById(R.id.btn_quality).setVisibility(View.GONE);
                    maybeShowHint();
                    break;
                case "tap":
                    if (controlsShown) hideControls(); else showControls();
                    break;
                case "paused":
                    playing = false; keepScreen(false); updatePlayIcon(); saveProgress(); showControls();
                    break;
                case "continued":
                    playing = true; keepScreen(true); updatePlayIcon(); poke();
                    if (bg) { js("pause()"); playing = false; keepScreen(false); updatePlayIcon(); }
                    break;
                case "progress":
                    lastPos = o.optDouble("pos", lastPos); saveProgress();
                    break;
                case "finished":
                    if (!started) return;
                    finishedPlayback();
                    break;
                case "error":
                    if (!started) showError(getString(R.string.err_load), ERR_NET);
                    break;
                default: break;
            }
        } catch (Exception ignored) { }
    }


    void showError(String msg) { showError(msg, ERR_NET); }

    /** Error screen: one primary button chosen by the kind of error, the rest are small text buttons in a fixed order (retry, next, open in Facebook). */
    void showError(String msg, int kind) {
        findViewById(R.id.err_icon).setVisibility(getResources().getConfiguration().orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE ? View.GONE : View.VISIBLE);   // keeps the buttons on screen in landscape
        if (kind == ERR_NET && getResources().getConfiguration().orientation != android.content.res.Configuration.ORIENTATION_LANDSCAPE) {
            android.widget.ImageView ic = findViewById(R.id.err_icon);
            ic.setImageResource(R.drawable.ic_wifi_off);
            android.widget.LinearLayout.LayoutParams ip = new android.widget.LinearLayout.LayoutParams(dp(90), dp(90));
            ip.bottomMargin = dp(12);
            ic.setLayoutParams(ip);
        }
        if (store.single) { msg = singleErrorText(msg); if (sharedUrl != null) shared.setFailed(sharedUrl, true); }
        currentError = msg;
        hideHint();
        if (pageMode) { web.evaluateJavascript(asset("page_style_off.js"), null); overlay.setVisibility(View.GONE); }
        loadingView.setVisibility(View.GONE);
        findViewById(R.id.btn_quality).setVisibility(View.GONE);
        stateMsg.setText(msg);
        applyErrButtons(kind);
        updateInfo();
        statePanel.setVisibility(View.VISIBLE);
        updateSeekEnabled();
        showControls();   // so the playlist and Next stay reachable while nothing plays
    }

    void applyErrButtons(int kind) {
        Button retry = findViewById(R.id.btn_retry), next = findViewById(R.id.btn_err_next), fb = findViewById(R.id.btn_open_fb), home = findViewById(R.id.btn_err_home2);
        fb.setText(R.string.open_fb);
        boolean showRetry = kind == ERR_NET || kind == ERR_EMBED || kind == ERR_RESOLVE;
        boolean showFb = kind == ERR_NET || kind == ERR_EMBED || kind == ERR_LOGIN;
        boolean showNext = !store.single;
        Button primary = kind == ERR_NET || kind == ERR_RESOLVE ? retry : kind == ERR_LOGIN ? fb : (store.single ? home : next);   // embed and invalid: next (home for a single video)
        retry.setVisibility(showRetry ? View.VISIBLE : View.GONE);
        fb.setVisibility(showFb ? View.VISIBLE : View.GONE);
        next.setVisibility(showNext ? View.VISIBLE : View.GONE);
        home.setVisibility(kind == ERR_INVALID || (store.single && kind == ERR_EMBED) ? View.VISIBLE : View.GONE);
        boolean first = true;
        for (Button b : new Button[]{retry, next, fb, home}) {
            if (b.getVisibility() != View.VISIBLE) continue;
            boolean pri = b == primary;
            b.setBackgroundResource(pri ? R.drawable.bg_ctl_acc_pill : android.R.color.transparent);
            b.setTextColor(pri ? pal(R.attr.pOnAcc) : pal(R.attr.pText));
            b.setTextSize(14);
            b.setPadding(dp(4), 0, dp(4), 0);
            android.view.ViewGroup.MarginLayoutParams mp = (android.view.ViewGroup.MarginLayoutParams) b.getLayoutParams();
            mp.height = dp(48);   // every error action is a 48dp target
            mp.topMargin = 0; mp.setMarginStart(dp(4)); mp.setMarginEnd(dp(4));
            b.setLayoutParams(mp);
            first = false;
        }
    }

    // ---------- loading state: part name, slow hint after 4 s, buttons after 8 s ----------

    boolean loadingActive(int my) { return my == token && !started && currentError == null && loadingView.getVisibility() == View.VISIBLE; }

    void startLoadingUi(final int my) {
        loadPhase = 0;
        final TextView msg = findViewById(R.id.loading_msg), sub = findViewById(R.id.loading_sub);
        final View btns = findViewById(R.id.loading_btns);
        msg.setText(getString(R.string.loading_part_fmt, String.valueOf(idx + 1)));
        sub.setVisibility(View.GONE); btns.setVisibility(View.GONE);
        h.postDelayed(() -> { if (loadingActive(my)) { loadPhase = 1; sub.setText(R.string.loading_slow); sub.setVisibility(View.VISIBLE); } }, 4000);
        h.postDelayed(() -> { if (loadingActive(my)) { loadPhase = 2; msg.setText(R.string.loading_still); sub.setVisibility(View.GONE); btns.setVisibility(View.VISIBLE); } }, 8000);
        // A link that still has to be resolved reports its own error (with what the page looked like) from resolve(); this generic one would hide it.
        h.postDelayed(() -> { if (loadingActive(my) && !(store.items.size() > idx && PlaylistStore.canonical(store.items.get(idx).url) == null && PlaylistStore.validHost(store.items.get(idx).url))) showError(getString(R.string.err_load), ERR_NET); }, LOAD_TIMEOUT_MS);
    }

    // ---------- quality pill (always visible while a video plays) ----------

    void setQualityLoading() {
        View q = findViewById(R.id.btn_quality);
        ((TextView) findViewById(R.id.quality_label)).setText(R.string.loading_short);
        q.setContentDescription(getString(R.string.loading_short));
        q.setEnabled(false); q.setAlpha(0.5f); q.setVisibility(View.VISIBLE);
    }

    void updateQualityPill() {
        View q = findViewById(R.id.btn_quality);
        if (!nativeMode || nres == null || nres.video.isEmpty()) { q.setVisibility(View.GONE); return; }   // no quality choices: hidden
        String v = nCur == 0 ? (savedQuality() > 0 ? savedQuality() + "p" : getString(R.string.q_pill_auto))
                             : (savedQuality() > 0 && nActiveH > 0 ? nActiveH + "p" : getString(R.string.q_pill_highest));
        ((TextView) findViewById(R.id.quality_label)).setText(v);
        q.setContentDescription(getString(R.string.quality_desc, v));
        if (android.os.Build.VERSION.SDK_INT >= 26) q.setTooltipText(getString(R.string.quality) + ": " + v);
        q.setEnabled(true); q.setAlpha(1f); q.setVisibility(View.VISIBLE);
    }

    void saveDuration() {
        if (player == null) return;
        long d = player.getDuration() / 1000;
        if (d > 0 && d != lastDurSaved) { lastDurSaved = d; store.setDuration(idx, d); }
    }

    // ---------- first-run hint ----------

    final Runnable hideHintRunnable = this::hideHint;
    void maybeShowHint() {
        if (prefs.getBoolean("hint_seen_v1", false)) return;
        prefs.edit().putBoolean("hint_seen_v1", true).apply();
        View hv = findViewById(R.id.hint);
        hv.setVisibility(View.VISIBLE);
        h.removeCallbacks(hideHintRunnable); h.postDelayed(hideHintRunnable, 4000);
    }
    void hideHint() {
        View hv = findViewById(R.id.hint);
        if (hv != null) hv.setVisibility(View.GONE);
        h.removeCallbacks(hideHintRunnable);
    }

    // ---------- tooltips (long press) and spoken descriptions ----------

    void tip(int viewId, int strRes) {
        View v = findViewById(viewId);
        if (v != null && android.os.Build.VERSION.SDK_INT >= 26) v.setTooltipText(getString(strRes));
    }
    void setupA11y() {
        tip(R.id.btn_home, R.string.home); tip(R.id.btn_err_home, R.string.home); tip(R.id.btn_list, R.string.parts);
        tip(R.id.btn_full, R.string.fullscreen); tip(R.id.btn_add, R.string.add_title); tip(R.id.btn_gear, R.string.settings); tip(R.id.btn_ext, R.string.open_fb); tip(R.id.home_settings, R.string.settings); tip(R.id.btn_more, R.string.more);
        tip(R.id.btn_prev, R.string.previous); tip(R.id.btn_next, R.string.next);
        tip(R.id.home_fab_add, R.string.add_title); tip(R.id.btn_repeat, R.string.repeat_mode);
        findViewById(R.id.btn_quality).setContentDescription(getString(R.string.quality));
    }

    void showLoadingText(String msg) {
        loadingView.setVisibility(View.VISIBLE);
        if (loadPhase == 0) { TextView sub = findViewById(R.id.loading_sub); sub.setText(msg); sub.setVisibility(View.VISIBLE); }
    }

    void js(String call) {
        if (nativeMode && player != null) {
            if (call.equals("pause()")) player.pause(); else if (call.equals("play()")) player.play();
            return;
        }
        if (web == null) return;
        if (pageMode) {   // only play/pause make sense on Facebook's own page
            if (call.equals("play()") || call.equals("pause()")) web.evaluateJavascript(asset("page_toggle.js"), null);
            return;
        }
        web.evaluateJavascript("try{window.ctl&&window.ctl." + call + "}catch(e){}", null);
    }

    void saveProgress() {
        if (store != null) store.setResume(idx, lastPos);
        if (store != null && store.single && sharedUrl != null && shared != null) shared.setPos(sharedUrl, lastPos);   // a shared video keeps its own stopped-at position
    }

    void keepScreen(boolean on) {
        if (on) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }

    void updatePlayIcon() {
        btnPlay.setImageResource(playing ? R.drawable.ic_pause : R.drawable.ic_play_arrow);
        btnPlay.setContentDescription(getString(playing ? R.string.pause : R.string.play));
        if (started && !playing && !controlsShown && !touchLocked) showControls();   // paused: tools stay visible
    }

    void setRepeat(int mode, boolean toast) {
        repeat = mode;
        prefs.edit().putInt("repeat", repeat).apply();
        updateRepeatIcon();
        if (toast) Toast.makeText(this, repeatLabel(repeat), Toast.LENGTH_SHORT).show();
    }

    String repeatLabel(int m) {
        return getString(m == REPEAT_ONE ? R.string.repeat_one : m == REPEAT_LIST ? R.string.repeat_list : R.string.repeat_none);
    }

    void updateRepeatIcon() {
        android.widget.ImageView ic = findViewById(R.id.repeat_icon);
        TextView lb = findViewById(R.id.repeat_label);
        ic.setImageResource(repeat == REPEAT_ONE ? R.drawable.ic_repeat_one : R.drawable.ic_repeat);
        ic.setColorFilter(repeat == REPEAT_NONE ? 0xFFA3ABB8 : 0xFF2E9BFF);
        lb.setText(repeatLabel(repeat));
        lb.setTextColor(repeat == REPEAT_NONE ? 0xFFA3ABB8 : 0xFF2E9BFF);
    }

    // ---------- controls: fade in/out, auto-hide after 3 s ----------

    boolean shownForStart;
    void startedUi() { if (store.single && sharedUrl != null) shared.setFailed(sharedUrl, false); if (!shownForStart) { shownForStart = true; showControls(); } }

    void showControls() {
        h.removeCallbacks(hideRunnable);
        controlsShown = true;
        applyLayout();
        h.postDelayed(hideRunnable, HIDE_DELAY_MS);
    }

    void hideControls() {
        h.removeCallbacks(hideRunnable);
        controlsShown = false;
        applyLayout();
    }

    boolean landscape() { return rootView != null && rootView.getWidth() > rootView.getHeight(); }

    /** Controls are overlaid on a full-size video (never resized). They show on tap and hide after 3 s. */
    /** Status bar: shown with the controls, and always in a full-screen landscape player. */
    boolean barsOn() { return controlsShown; }

    boolean chromeOn() { return controlsShown; }   // controls fade after a few seconds in every mode; a tap on the video brings them back

    void hudOff() { View hud = findViewById(R.id.hud); if (hud != null) hud.setVisibility(View.GONE); }

    /** Video is always full size inside the window and keeps its own aspect ratio (fitSurface). Controls: top bar and lower controls overlaid with soft scrims. */
    void applyLayout() {
        if (rootView == null) return;
        final int W = rootView.getWidth(), H = rootView.getHeight();
        if (W == 0 || H == 0) { rootView.post(this::applyLayout); return; }
        boolean chrome = chromeOn();
        android.widget.FrameLayout.LayoutParams vp = (android.widget.FrameLayout.LayoutParams) videoBox.getLayoutParams();
        android.widget.FrameLayout.LayoutParams lpw = (android.widget.FrameLayout.LayoutParams) lowerPage.getLayoutParams();
        {   // fixed 16:9 video region, centred; full window in full screen. The error panel covers the same region.
            int rw, rh;
            tallApplied = tallVideo();
            if (fullscreen || tallApplied) { rw = W; rh = H; }   // a portrait video uses the whole window (fit, never cropped or stretched)
            else if (W * 9 <= H * 16) { rw = W - dp(20); rh = Math.round(rw * 9f / 16f); }   // his card is inset from both edges
            else { rh = H; rw = Math.round(H * 16f / 9f); }
            vp.topMargin = 0; vp.width = rw; vp.height = rh; vp.gravity = Gravity.CENTER;
            videoBox.setBackgroundResource(fullscreen || tallApplied ? 0 : R.drawable.bg_video_card);
            videoBox.setClipToOutline(!fullscreen && !tallApplied);
            android.widget.FrameLayout.LayoutParams sp = (android.widget.FrameLayout.LayoutParams) statePanel.getLayoutParams();
            boolean errUp = statePanel.getVisibility() == View.VISIBLE;
            // his no-connection page is a full screen of its own, but an error over a video that is already loaded
            // keeps the video region so the message never spills over the controls
            boolean errFull = errUp && !started;
            sp.width = errFull ? W : rw; sp.height = errFull ? H : rh; sp.gravity = Gravity.CENTER; statePanel.setLayoutParams(sp);
            // the full-page error keeps its heading; the compact one over a loaded video drops it so the buttons stay in the region
            findViewById(R.id.err_title).setVisibility(errFull ? View.VISIBLE : View.GONE);
            // compact panel: two lines of message, so the buttons still sit inside the video region on a small screen with a large font
            ((android.widget.TextView) findViewById(R.id.state_msg)).setMaxLines(errFull ? 4 : 2);
            View body = ((android.view.ViewGroup) ((android.view.ViewGroup) statePanel).getChildAt(0)).getChildAt(1);
            boolean topOverlaps = (H - rh) / 2 < dp(56) + sbH;   // landscape or tall video: the top bar sits over the error text
            body.setPadding(body.getPaddingLeft(), topOverlaps ? dp(56) + sbH : dp(8), body.getPaddingRight(), dp(8));
        }
        lpw.topMargin = 0; lpw.height = -2; lpw.gravity = Gravity.BOTTOM;
        lowerPage.setBackgroundResource(R.drawable.bg_scrim_bottom);
        topBar.setBackgroundResource(R.drawable.bg_scrim_top);
        findViewById(R.id.info_box).setVisibility(View.GONE);   // the part title lives in the top bar, so the controls never cover the video with a second title
        findViewById(R.id.row2).setVisibility(View.VISIBLE);
        for (int id : new int[]{R.id.row2_left, R.id.row2_mid}) findViewById(id).setVisibility(fullscreen ? View.GONE : View.VISIBLE);
        findViewById(R.id.btn_list).setVisibility(fullscreen || store.single ? View.GONE : View.VISIBLE);   // full screen: only the exit button stays in row 2
        updateSeekEnabled();
        compactForLandscape(W > H, W);   // full screen is landscape too: same compact bottom strip
        { View eb = findViewById(R.id.err_body); eb.setPadding(eb.getPaddingLeft(), dp(W > H || fullscreen ? 52 : 8), eb.getPaddingRight(), eb.getPaddingBottom()); }   // clear the top bar only where it overlaps the video
        {   // landscape: keep the home content clear of the floating + (bottom right)
            View hc = findViewById(R.id.home_col);
            hc.setPadding(hc.getPaddingLeft(), hc.getPaddingTop(), dp(W > H ? 104 : 24), dp(112) + navH);   // the + button never covers the last row
        }
        if (!nextPending) findViewById(R.id.next_card).setVisibility(View.GONE);
        findViewById(R.id.chip).setVisibility(View.GONE);
        rootView.setBackgroundColor(Color.BLACK);
        vp.topMargin = 0;
        videoBox.setLayoutParams(vp); lowerPage.setLayoutParams(lpw);
        boolean homeUp = emptyPanel.getVisibility() == View.VISIBLE;
        View lockChip = findViewById(R.id.btn_lock);
        if (lockChip != null) lockChip.setVisibility((chrome || touchLocked) && !homeUp && statePanel.getVisibility() != View.VISIBLE ? View.VISIBLE : View.GONE);
        setFade(topBar, chrome && !homeUp && !fullscreen);
        setFade(lowerPage, chrome && !homeUp && !(statePanel.getVisibility() == View.VISIBLE && !started));
        findViewById(R.id.hud).setVisibility(View.GONE);   // progress and times show only with the controls
        applySystemUi(barsOn());
        if (nativeMode && nVidW > 0) videoBox.post(this::fitSurface);
    }

    void setFade(View v, boolean on) {
        if (on && v.getVisibility() != View.VISIBLE) { v.setAlpha(0f); v.setVisibility(View.VISIBLE); v.animate().alpha(1f).setDuration(200).start(); }
        else if (!on) { v.animate().cancel(); v.setVisibility(View.GONE); }
    }

    int nextIndex() { return PlaylistStore.nextIndex(idx, store.items.size(), repeat, false); }

    /** Title, part counter, next card and error title follow the current list and part. */
    void updateInfo() {
        if (store == null || store.items.isEmpty() || idx < 0 || idx >= store.items.size()) return;
        PlaylistStore.Item it = store.items.get(idx);
        String list = store.current().name;
        title.setText(store.single ? it.title : getString(R.string.part_title_fmt, idx + 1, it.title));
        ((TextView) findViewById(R.id.info_title)).setText(it.title);
        ((TextView) findViewById(R.id.info_sub)).setText(getString(R.string.info_sub_fmt, list, idx + 1, store.items.size()));
        ((TextView) findViewById(R.id.chip)).setText(it.title);
        ((TextView) findViewById(R.id.err_top_title)).setText(it.title);
        int nx = nextIndex();
        if (nx >= 0) {
            ((TextView) findViewById(R.id.next_title)).setText(store.items.get(nx).title);
            ((TextView) findViewById(R.id.next_sub)).setText(R.string.next_tap);
            String nd = getString(R.string.next_part_desc, store.items.get(nx).title);
            findViewById(R.id.btn_next).setContentDescription(nd);
            if (android.os.Build.VERSION.SDK_INT >= 26) findViewById(R.id.btn_next).setTooltipText(nd);
        } else findViewById(R.id.btn_next).setContentDescription(getString(R.string.next));
    }

    void showMore(View anchor) {
        android.widget.PopupMenu pm = new android.widget.PopupMenu(this, anchor);
        final View fb = findViewById(R.id.btn_fbview);
        if (!store.single) pm.getMenu().add(0, 1, 0, R.string.add_title);
        pm.getMenu().add(0, 2, 1, R.string.settings);
        if (fb.getVisibility() == View.VISIBLE) pm.getMenu().add(0, 3, 2, R.string.fb_view_short);
        pm.setOnMenuItemClickListener(m -> {
            if (m.getItemId() == 1) showAddLinks(store.current());
            else if (m.getItemId() == 2) showSettings();
            else fb.performClick();
            return true;
        });
        pm.setOnDismissListener(x -> poke());
        h.removeCallbacks(hideRunnable);
        pm.show();
    }

    void showSplash() {
        final View sp = findViewById(R.id.splash);
        sp.setAlpha(1f);
        String vn = "";
        try { vn = getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (Exception ignored) { }
        ((TextView) findViewById(R.id.splash_ver)).setText(getString(R.string.splash_version_fmt, vn));
        sp.setVisibility(View.VISIBLE);
        final View bar = findViewById(R.id.splash_bar);
        bar.setTranslationX(-dp(22));
        bar.animate().translationX(dp(36)).setDuration(1100).start();
        h.postDelayed(() -> sp.animate().alpha(0f).setDuration(250).withEndAction(() -> sp.setVisibility(View.GONE)).start(), 1200);
    }

    /** Called on any control interaction: restarts the 3 second timer. */
    void poke() {
        h.removeCallbacks(hideRunnable);
        h.postDelayed(hideRunnable, HIDE_DELAY_MS);
    }

    /** Status bar follows the controls: hidden with them, shown with them. Fullscreen also hides the navigation bar. */
    @SuppressWarnings("deprecation")
    void applySystemUi(boolean showBars) {
        int f = View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN;
        if (!showBars) f |= View.SYSTEM_UI_FLAG_FULLSCREEN;
        if (fullscreen) f |= View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY;
        getWindow().getDecorView().setSystemUiVisibility(f);
    }

    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) applySystemUi(barsOn());
    }

    void toggleFullscreen() {
        fullscreen = !fullscreen;
        ((ImageButton) findViewById(R.id.btn_full)).setImageResource(fullscreen ? R.drawable.ic_fullscreen_exit : R.drawable.ic_fullscreen);
        findViewById(R.id.btn_full).setContentDescription(getString(fullscreen ? R.string.exit_fullscreen : R.string.fullscreen));
        if (android.os.Build.VERSION.SDK_INT >= 26) findViewById(R.id.btn_full).setTooltipText(getString(fullscreen ? R.string.exit_fullscreen : R.string.fullscreen));
        if (fullscreen) {
            setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
            applySystemUi(barsOn());
        } else {
            releaseOrientationLock();
            applySystemUi(barsOn());
        }
    }
    /** Back to the normal (portrait) page after the full-screen landscape lock; the lock is lifted a moment later so auto-rotate works again. */
    void releaseOrientationLock() {
        setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
        h.removeCallbacks(unlockRun);
        h.postDelayed(unlockRun, 1500);
    }
    final Runnable unlockRun = () -> setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
    void leaveFullscreenState() {
        fullscreen = false; h.removeCallbacks(unlockRun);
        ((ImageButton) findViewById(R.id.btn_full)).setImageResource(R.drawable.ic_fullscreen);
        findViewById(R.id.btn_full).setContentDescription(getString(R.string.fullscreen));
        if (android.os.Build.VERSION.SDK_INT >= 26) findViewById(R.id.btn_full).setTooltipText(getString(R.string.fullscreen));
    }

    @Override public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        // The embed width is chosen at page load, so reload the current video at the saved position.
        rootView.post(this::applyLayout);
        if (nativeMode && started) { fitSurface(); return; }
        if (emptyPanel.getVisibility() == View.VISIBLE) return;   // Home is showing (for example the portrait lock after closing a full-screen video): rotation must not start a video
        if (!store.items.isEmpty() && (started || currentError == null)) go(idx, lastPos);
    }

    @Override public void onBackPressed() {
        if (emptyPanel.getVisibility() != View.VISIBLE && !controlsShown && chromeOn() == false) showControls();
        else if (emptyPanel.getVisibility() != View.VISIBLE) showHome();   // any player screen (loading, error or playing) goes back to the clean home page, never out of the app
        else super.onBackPressed();
    }

    @Override protected void onPause() {
        super.onPause(); bg = true; saveProgress();
        if (player != null) player.pause(); else if (started && !pageMode) js("pause()");   // leaving the app stops the video (native or embed)
        playing = false; keepScreen(false); updatePlayIcon();
        web.onPause();
    }
    @Override protected void onStop() { super.onStop(); saveProgress(); if (player != null) player.pause(); }
    @Override protected void onResume() { super.onResume(); bg = false; autoUpdateCheck(); web.onResume(); if (started && isPausedNow()) showControls(); }
    @Override protected void onDestroy() {
        h.removeCallbacksAndMessages(null);
        releasePlayer(); dropPre();
        if (resolver != null) resolver.destroy();
        if (web != null) web.destroy();
        super.onDestroy();
    }


    int dlgTheme() { return dark ? android.R.style.Theme_DeviceDefault_Dialog_NoActionBar : android.R.style.Theme_DeviceDefault_Light_Dialog_NoActionBar; }

    // ---------- design system helpers (colours come from the theme: AppDark / AppLight) ----------

    int pal(int attr) {
        android.util.TypedValue tv = new android.util.TypedValue();
        getTheme().resolveAttribute(attr, tv, true);
        return tv.data;
    }
    android.graphics.Typeface tf(int res) {
        try { return android.os.Build.VERSION.SDK_INT >= 26 ? getResources().getFont(res) : null; } catch (Exception e) { return null; }
    }
    android.graphics.drawable.GradientDrawable rr(int color, int rdp) {
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setColor(color); g.setCornerRadius(dp(rdp)); return g;
    }
    TextView tv(CharSequence s, int sp, int color, int fontRes) {
        TextView t = new TextView(this);
        t.setText(s); t.setTextSize(sp); t.setTextColor(color);
        android.graphics.Typeface f = tf(fontRes); if (f != null) t.setTypeface(f);
        return t;
    }
    LinearLayout.LayoutParams lp(int w, int hh, int l, int t, int r, int b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, hh);
        p.setMargins(dp(l), dp(t), dp(r), dp(b)); return p;
    }
    Button pillBtn(CharSequence s, int kind) { return rows().pillBtn(s, kind); }
    ImageButton iconBtn(int res, CharSequence desc, View.OnClickListener l) {
        ImageButton b = new ImageButton(this, null, 0, R.style.IconBtn);
        b.setImageResource(res); b.setContentDescription(desc); b.setOnClickListener(l); return b;
    }

    static class MaxHeightScroll extends android.widget.ScrollView {
        int max;
        MaxHeightScroll(Context c, int max) { super(c); this.max = max; }
        @Override protected void onMeasure(int w, int hs) { super.onMeasure(w, View.MeasureSpec.makeMeasureSpec(max, View.MeasureSpec.AT_MOST)); }
    }

    /** Bottom sheet in the design style: handle, title, optional subtitle and action, scrolling body. */
    Dialog makeSheet(CharSequence titleText, CharSequence subText, View action, View body) { return makeSheet(titleText, subText, action, body, true); }

    Dialog makeSheet(CharSequence titleText, CharSequence subText, View action, View body, boolean scroll) {
        final Dialog d = new Dialog(this, dark ? R.style.SheetDark : R.style.SheetLight);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        android.widget.FrameLayout fl = new android.widget.FrameLayout(this);
        fl.setOnClickListener(v -> d.dismiss());
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundResource(R.drawable.bg_sheet);
        box.setClickable(true);
        box.setPadding(dp(16), dp(14), dp(16), dp(24));
        View handle = new View(this); handle.setBackgroundResource(R.drawable.bg_handle);
        LinearLayout.LayoutParams hp = lp(dp(38), dp(4), 0, 0, 0, 14); hp.gravity = Gravity.CENTER_HORIZONTAL; box.addView(handle, hp);
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout col = new LinearLayout(this); col.setOrientation(LinearLayout.VERTICAL);
        col.addView(tv(titleText, 20, pal(R.attr.pText), R.font.tajawal_bold));
        if (subText != null) { TextView s = tv(subText, 13, pal(R.attr.pSec), R.font.tajawal_regular); s.setPadding(0, dp(2), 0, 0); col.addView(s); }
        head.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
        if (action != null) head.addView(action, new LinearLayout.LayoutParams(-2, -2));
        box.addView(head, lp(-1, -2, 0, 0, 0, 12));
        if (body != null && !scroll) {
            box.addView(body, new LinearLayout.LayoutParams(-1, -2));
        } else if (body != null) {
            MaxHeightScroll sv = new MaxHeightScroll(this, (int) (getResources().getDisplayMetrics().heightPixels * 0.62f));
            sv.setVerticalScrollBarEnabled(false);
            sv.addView(body);
            box.addView(sv, new LinearLayout.LayoutParams(-1, -2));
        }
        android.widget.FrameLayout.LayoutParams bp = new android.widget.FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        fl.addView(box, bp);
        d.setContentView(fl);
        Window w = d.getWindow();
        if (w != null) { w.setLayout(-1, -1); w.setGravity(Gravity.BOTTOM); w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE); }
        return d;
    }

    /** One design row: 80x48 thumb (dot when current), title, small subtitle. */
    Dialog page(String titleText, View body) { return page(titleText, body, null); }

    Dialog page(String titleText, View body, View trailing) {   // full screen page with a back button
        final Dialog d = new Dialog(this, Scheme.styleId(Scheme.current(prefs), dark));   // pages carry the scheme palette
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundColor(pal(R.attr.pBg));
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(12), dp(8) + sbH, dp(12), dp(6));
        top.addView(iconBtn(R.drawable.ic_back, getString(R.string.close), v -> d.dismiss()), new LinearLayout.LayoutParams(dp(48), dp(48)));
        // his pages carry the title in the bar itself, between the trailing action and the back arrow
        TextView head = tv(titleText, 20, pal(R.attr.pText), R.font.tajawal_bold);
        head.setGravity(Gravity.CENTER);
        head.setMaxLines(1);
        head.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(0, -2, 1);
        hp.setMargins(dp(4), 0, dp(4), 0);
        top.addView(head, hp);
        top.addView(trailing != null ? trailing : new View(this), new LinearLayout.LayoutParams(dp(48), dp(48)));
        box.addView(top);
        android.widget.ScrollView sv = new android.widget.ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        sv.addView(body);
        box.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1));
        d.setContentView(box);
        return d;
    }

    // ---------- lists page (the only place where lists are created, edited and deleted) ----------

    Dialog listsDialog;

    void makeCurrent(String id) {
        if (id.equals(store.curId)) return;
        saveProgress();
        store.switchTo(id);
        idx = store.resumeIdx(id); lastPos = store.resumePos(id);
        if (idx < 0 || idx >= store.items.size()) { idx = 0; lastPos = 0; }
        lastPos = PlaybackPolicy.startPos(resumeOn(), lastPos);
        pendingResume = 0;
        dropPre();
    }

    void refreshLists() {
        if (listsDialog != null) { listsDialog.dismiss(); listsDialog = null; }
        showLists();
        if (emptyPanel.getVisibility() == View.VISIBLE) refreshHomeText();
    }

    /** Rebuilds whatever shows the lists: the lists page when it is open, otherwise Home. */
    void refreshAfterListChange() { if (listsDialog != null) refreshLists(); else refreshHomeText(); }

    /** How far through a list he is, for his card's percentage: finished videos plus the position inside the current one. */
    int listPercent(String id) { return listPercent(id, store.countOf(id)); }

    /** Same, for a caller that has already read the list's items: no second parse of the same list. */
    int listPercent(String id, int n) {
        if (n <= 0) return 0;
        if (store.isFinished(id)) return 100;
        int i = Math.max(0, Math.min(n - 1, store.resumeIdx(id)));
        double pos = store.resumePos(id), dur = store.durationFor(id);
        double frac = dur > 0 ? Math.min(1, pos / dur) : (pos > 1 ? 0.5 : 0);
        return (int) Math.round(Math.min(1.0, (i + frac) / n) * 100);
    }

    void fillHomeLists() {
        LinearLayout box = findViewById(R.id.home_lists);
        box.removeAllViews();
        Rows r = rows();
        LinearLayout rowBox = null;
        int n = 0;
        for (final PlaylistStore.ListInfo l : new ArrayList<>(store.lists)) {
            if (n % 2 == 0) {   // his mockup puts the lists two per row
                rowBox = new LinearLayout(this);
                rowBox.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, -2);
                rp.setMargins(0, 0, 0, dp(12));
                box.addView(rowBox, rp);
            }
            ImageView cardThumb = r.thumbView();
            List<PlaylistStore.Item> cardItems = store.itemsOf(l.id);
            if (!cardItems.isEmpty()) {   // his cards carry the first part's picture; no picture means the neutral tile stays
                String tk = PlaylistStore.keyOf(cardItems.get(0).url);
                cardThumb.setTag(tk);
                Thumbs.show(this, cardThumb, tk);
                Thumbs.ensure(this, prefs, cardItems.get(0).url, tk, cardThumb);
            }
            View card = r.homeListCard(l.name, getString(R.string.list_count_fmt, cardItems.size()),
                    listPercent(l.id, cardItems.size()), cardThumb, v -> showManageLinks(l));
            // fixed half-width so the name always has the room his cards give it, whatever the row holds
            int half = (getResources().getDisplayMetrics().widthPixels - dp(32) - dp(12)) / 2;
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(half, -2);
            if (n % 2 == 1) cp.setMarginStart(dp(12));
            rowBox.addView(card, cp);
            if (n % 2 == 1) { View filler = new View(this); LinearLayout.LayoutParams fp = new LinearLayout.LayoutParams(0, 1, 1); fp.setMarginStart(dp(12)); rowBox.addView(filler, fp); }
            n++;
        }
    }

    void refreshHomeText() {
        boolean has = !store.items.isEmpty();
        ((TextView) findViewById(R.id.home_sub)).setText(store.current().name + "  \u00B7  " + (has ? getString(R.string.home_count_fmt, store.items.size()) : getString(R.string.home_empty_sub)));
        findViewById(R.id.home_card).setVisibility(has ? View.VISIBLE : View.GONE);
        findViewById(R.id.home_empty).setVisibility(has ? View.GONE : View.VISIBLE);
        findViewById(R.id.home_lists).setVisibility(has ? View.VISIBLE : View.GONE);
        findViewById(R.id.home_lists_header).setVisibility(has ? View.VISIBLE : View.GONE);
        fillHomeLists();
        refreshSharedCard();
        if (has) {
            if (idx < 0 || idx >= store.items.size()) idx = 0;
            ((TextView) findViewById(R.id.home_card_title)).setText(store.items.get(idx).title);
            fillResumeCard();
            android.widget.ImageView hth = findViewById(R.id.home_thumb);
            hth.setClipToOutline(true);
            String hk = PlaylistStore.keyOf(store.items.get(idx).url);
            hth.setTag(hk);
            Thumbs.show(this, hth, hk);
            Thumbs.ensure(this, prefs, store.items.get(idx).url, hk, hth);
        }
    }

    /** Second line of the continue card: part, where the user stopped and the length when known, with a thin progress bar. */
    void fillResumeCard() {
        String id = store.curId;
        double pos = store.resumeIdx(id) == idx ? store.resumePos(id) : 0;
        String part = getString(R.string.part_n_fmt, idx + 1);
        TextView detail = findViewById(R.id.home_card_detail);
        android.widget.ProgressBar bar = findViewById(R.id.home_card_bar);
        android.widget.ProgressBar listBar = findViewById(R.id.home_card_bar2);   // his card carries the list progress too
        if (listBar != null) {
            listBar.setVisibility(View.VISIBLE);
            listBar.setProgress(Math.max(0, Math.min(SeekMath.BAR_MAX, Math.round(SeekMath.BAR_MAX * listPercent(id) / 100f))));
        }
        Button cont = findViewById(R.id.home_continue);
        boolean finished = store.isFinished(id);
        boolean fresh = idx == 0 && pos <= 1 && !finished;
        String text = null; int prog = -1;
        if (finished) { text = getString(R.string.resume_finished_fmt, part); prog = SeekMath.BAR_MAX; }
        else if (!fresh && pos > 1) {
            double dur = store.durationFor(id);
            if (dur > 0) { text = getString(R.string.resume_detail_fmt, part, clock((long) (pos * 1000)), clock((long) (dur * 1000))); prog = Math.min(SeekMath.BAR_MAX, SeekMath.barFor((long) (pos * 1000), (long) (dur * 1000))); }
            else text = getString(R.string.resume_stopped_fmt, part, clock((long) (pos * 1000)));
        } else if (!fresh) text = part;
        detail.setVisibility(text == null ? View.GONE : View.VISIBLE);
        if (text != null) detail.setText(text);
        bar.setVisibility(prog >= 0 ? View.VISIBLE : View.GONE);
        if (prog >= 0) bar.setProgress(prog);
        cont.setText(fresh ? R.string.resume_from_start : R.string.home_continue);
        findViewById(R.id.home_first).setVisibility(fresh ? View.GONE : View.VISIBLE);
    }

    String listFilter = "";   // his search glyph filters the page itself

    void showLists() {
        final LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(16), dp(4), dp(16), dp(24));
        View search = iconBtn(R.drawable.ic_search, getString(R.string.lists_search), v -> askText(getString(R.string.lists_search), listFilter, getString(R.string.lists_search_hint), 60, txt -> {
            listFilter = txt.trim();
            listsDialog = null;
            showLists();
            return true;
        }));
        final Dialog d = page(getString(R.string.lists_title), body, search);
        Button nw = pillBtn("+  " + getString(R.string.lists_new), 0);
        LinearLayout nwRow = new LinearLayout(this);
        nwRow.setGravity(Gravity.CENTER_HORIZONTAL);
        nwRow.addView(nw, new LinearLayout.LayoutParams(dp(200), dp(50)));
        body.addView(nwRow, lp(-1, -2, 4, 0, 4, 16));
        nw.setOnClickListener(v -> askListName(getString(R.string.lists_new), "", name -> {
            PlaylistStore.ListInfo l = store.createList(name);
            if (l == null) { Toast.makeText(this, R.string.list_name_bad, Toast.LENGTH_LONG).show(); return false; }
            refreshLists(); return true;
        }));
        Rows r = rows();
        int shown = 0;
        for (final PlaylistStore.ListInfo l : new ArrayList<>(store.lists)) {
            if (!listFilter.isEmpty() && (l.name == null || !l.name.contains(listFilter))) continue;
            shown++;
            ImageView thumb = r.thumbView();
            List<PlaylistStore.Item> its = store.itemsOf(l.id);
            if (!its.isEmpty()) {
                String tk = PlaylistStore.keyOf(its.get(0).url);
                thumb.setTag(tk);
                Thumbs.show(this, thumb, tk);
                Thumbs.ensure(this, prefs, its.get(0).url, tk, thumb);
            }
            View more = iconBtn(R.drawable.ic_more, getString(R.string.list_actions), v -> listActions(l));
            body.addView(r.listPageCard(l.name, getString(R.string.list_count_fmt, its.size()),
                    listPercent(l.id, its.size()), thumb, more, v -> showManageLinks(l)));
        }
        if (shown == 0 && !listFilter.isEmpty()) body.addView(tv(getString(R.string.lists_no_match), 15, pal(R.attr.pTer), R.font.tajawal_regular), lp(-1, -2, 8, 8, 8, 0));
        d.setOnDismissListener(x -> { if (listsDialog == d) listsDialog = null; });
        listsDialog = d;
        d.show();
        Window w = d.getWindow();
        if (w != null) w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
    }

    /** Page for one list's links: rename, edit the address, delete. Works on any list without making it current. */
    void showManageLinks(final PlaylistStore.ListInfo l) {
        final LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(16), dp(4), dp(16), dp(24));
        final Dialog[] dref = new Dialog[1];
        final View menu = iconBtn(R.drawable.ic_more, getString(R.string.list_actions), v -> listActions(l, () -> {   // rename, reset, delete or add: reopen with the fresh state
            dref[0].dismiss(); for (PlaylistStore.ListInfo x : store.lists) if (x.id.equals(l.id)) { showManageLinks(x); break; } }));
        final Dialog d = page(l.name, body, menu); dref[0] = d;
        fillLinks(body, d, l);
        d.show();
        Window w = d.getWindow();
        if (w != null) w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
    }

    void fillLinks(final LinearLayout body, final Dialog d, final PlaylistStore.ListInfo l) {
        body.removeAllViews();
        Button use = pillBtn("\u25B6  " + getString(R.string.links_use), 0);
        body.addView(use, lp(-1, dp(50), 4, 0, 4, 10));
        use.setOnClickListener(v -> { d.dismiss(); if (listsDialog != null) { listsDialog.dismiss(); listsDialog = null; } makeCurrent(l.id); if (store.items.isEmpty()) showHome(); else go(idx, lastPos); });   // plays the list from where it was left
        Button add = pillBtn("+  " + getString(R.string.list_add_links), 1);
        body.addView(add, lp(-1, dp(46), 4, 0, 4, 14));
        add.setOnClickListener(v -> { d.dismiss(); showAddLinks(l); });
        final List<PlaylistStore.Item> its = store.itemsOf(l.id);
        if (its.isEmpty()) body.addView(tv(getString(R.string.links_empty), 15, pal(R.attr.pTer), R.font.tajawal_regular), lp(-1, -2, 8, 16, 8, 0));
        boolean isCur = l.id.equals(store.curId);
        Rows r = rows();
        for (int i = 0; i < its.size(); i++) {
            final int pos = i;
            final PlaylistStore.Item it = its.get(i);
            View more = iconBtn(R.drawable.ic_more, getString(R.string.link_actions), v -> linkActions(body, d, l, pos, it));
            ImageView thumb = r.thumbView();
            boolean playing = isCur && i == idx;
            // his list page shows the part length, and nothing at all until the app knows it
            double durS = store.durationFor(PlaylistStore.keyOf(it.url));
            CharSequence sub = durS > 0 ? clock((long) (durS * 1000)) : "";
            body.addView(r.partRowNum(i + 1, it.title, sub, playing, thumb, more, v -> linkActions(body, d, l, pos, it)));
            String tk = PlaylistStore.keyOf(it.url);
            thumb.setTag(tk);
            Thumbs.show(this, thumb, tk);
            Thumbs.ensure(this, prefs, it.url, tk, thumb);
        }
    }

    /** Keeps the player in step when the edited link is in the current list. */
    void afterLinkEdit(PlaylistStore.ListInfo l, int pos, boolean removed) {
        if (!l.id.equals(store.curId)) return;
        if (removed) {
            if (pos < idx) idx--;
            else if (pos == idx) { releasePlayer(); lastPos = 0; pendingResume = 0; }
        } else if (pos == idx) { releasePlayer(); lastPos = 0; pendingResume = 0; }
        if (idx < 0 || idx >= store.items.size()) { idx = 0; lastPos = 0; }
        dropPre();
        saveProgress();
        if (emptyPanel.getVisibility() == View.VISIBLE) refreshHomeText();
    }

    void linkActions(final LinearLayout body, final Dialog page, final PlaylistStore.ListInfo l, final int pos, final PlaylistStore.Item it) {
        final LinearLayout sheet = new LinearLayout(this); sheet.setOrientation(LinearLayout.VERTICAL);
        final Dialog dd = makeSheet(it.title, Rows.shortUrl(it.url), null, sheet);
        sheet.addView(menuRow(getString(R.string.link_rename), false, v -> { dd.dismiss(); askText(getString(R.string.link_rename), it.title, getString(R.string.part_name_hint), PlaylistStore.TITLE_MAX, txt -> {
            if (!store.renameItem(l.id, pos, txt)) { Toast.makeText(this, R.string.list_name_bad, Toast.LENGTH_LONG).show(); return false; }
            afterLinkEdit(l, pos, false); fillLinks(body, page, l); return true; }); }));
        sheet.addView(menuRow(getString(R.string.link_edit), false, v -> { dd.dismiss(); askText(getString(R.string.link_edit), it.url, getString(R.string.link_hint), 500, txt -> {
            int r = store.editUrl(l.id, pos, txt);
            if (r != PlaylistStore.URL_OK) { Toast.makeText(this, r == PlaylistStore.URL_DUP ? R.string.link_dup : R.string.link_bad, Toast.LENGTH_LONG).show(); return false; }
            afterLinkEdit(l, pos, false); fillLinks(body, page, l); return true; }); }));
        sheet.addView(menuRow(getString(R.string.link_delete), true, v -> { dd.dismiss();
            confirmSheet(getString(R.string.link_delete_fmt, it.title), getString(R.string.link_delete_msg), getString(R.string.link_delete), true, () -> {
                store.removeItem(l.id, pos); afterLinkEdit(l, pos, true); fillLinks(body, page, l); }); }));
        dd.show();
    }

    /** Single-line text sheet with OK and Cancel. The action returns true to close it. */
    void askText(String titleText, String initial, String hint, int max, NameAction act) {
        final LinearLayout body = new LinearLayout(this); body.setOrientation(LinearLayout.VERTICAL);
        final EditText et = fieldView(hint, false);
        et.setText(initial); et.setSelection(initial.length());
        et.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(max)});
        body.addView(et, lp(-1, dp(56), 0, 4, 0, 8));
        final Dialog dd = makeSheet(titleText, null, null, body);
        Button ok = pillBtn(getString(R.string.ok), 0);
        body.addView(ok, lp(-1, dp(56), 0, 8, 0, 0));
        Button cancel = pillBtn(getString(R.string.cancel), 2);
        body.addView(cancel, lp(-1, dp(48), 0, 4, 0, 0));
        ok.setOnClickListener(v -> { if (act.apply(et.getText().toString())) dd.dismiss(); });
        cancel.setOnClickListener(v -> dd.dismiss());
        dd.show();
        et.requestFocus();
    }

    interface NameAction { boolean apply(String name); }

    EditText fieldView(String hint, boolean multi) {
        EditText et = new EditText(this);
        et.setHint(hint); et.setHintTextColor(pal(R.attr.pTer)); et.setTextColor(pal(R.attr.pText)); et.setTextSize(15);
        et.setBackgroundResource(R.drawable.bg_field);
        et.setPadding(dp(16), dp(multi ? 14 : 0), dp(16), dp(multi ? 14 : 0));
        android.graphics.Typeface f = tf(R.font.tajawal_regular); if (f != null) et.setTypeface(f);
        if (multi) { et.setMinLines(4); et.setGravity(Gravity.TOP | Gravity.START); et.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE | android.text.InputType.TYPE_TEXT_VARIATION_URI); }
        else { et.setSingleLine(true); et.setGravity(Gravity.CENTER_VERTICAL | Gravity.START); }
        return et;
    }

    void askListName(String titleText, String initial, NameAction act) {
        final LinearLayout body = new LinearLayout(this); body.setOrientation(LinearLayout.VERTICAL);
        final EditText et = fieldView(getString(R.string.list_name_hint), false);
        et.setText(initial); et.setSelection(initial.length());
        et.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(PlaylistStore.NAME_MAX)});
        body.addView(et, lp(-1, dp(56), 0, 4, 0, 8));
        final Dialog dd = makeSheet(titleText, null, null, body);
        Button ok = pillBtn(getString(R.string.ok), 0);
        body.addView(ok, lp(-1, dp(56), 0, 8, 0, 0));
        Button cancel = pillBtn(getString(R.string.cancel), 2);
        body.addView(cancel, lp(-1, dp(48), 0, 4, 0, 0));
        ok.setOnClickListener(v -> { if (act.apply(et.getText().toString())) dd.dismiss(); });
        cancel.setOnClickListener(v -> dd.dismiss());
        dd.show();
        et.requestFocus();
    }

    /** Confirmation sheet: names what will change, Cancel changes nothing. */
    void confirmSheet(String titleText, String msg, String okLabel, boolean danger, Runnable ok) {
        final LinearLayout body = new LinearLayout(this); body.setOrientation(LinearLayout.VERTICAL);
        TextView m = tv(msg, 15, pal(R.attr.pSec), R.font.tajawal_regular); m.setLineSpacing(0, 1.2f);
        body.addView(m, lp(-1, -2, 0, 0, 0, 16));
        final Dialog dd = makeSheet(titleText, null, null, body);
        Button b = pillBtn(okLabel, danger ? 3 : 0);
        body.addView(b, lp(-1, dp(56), 0, 0, 0, 0));
        Button c = pillBtn(getString(R.string.cancel), 2);
        body.addView(c, lp(-1, dp(48), 0, 4, 0, 0));
        b.setOnClickListener(v -> { dd.dismiss(); ok.run(); });
        c.setOnClickListener(v -> dd.dismiss());
        dd.show();
    }

    View menuRow(CharSequence label, boolean danger, View.OnClickListener l) {
        TextView t = tv(label, 16, danger ? 0xFFFF5C6C : pal(R.attr.pText), R.font.tajawal_medium);
        t.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        t.setBackground(rr(pal(R.attr.pElev), 14));
        t.setPadding(dp(16), 0, dp(16), 0);
        t.setOnClickListener(l);
        t.setLayoutParams(lp(-1, dp(52), 0, 0, 0, 8));
        return t;
    }

    void listActions(final PlaylistStore.ListInfo l) { listActions(l, null); }

    void listActions(final PlaylistStore.ListInfo l, final Runnable done) {
        final LinearLayout body = new LinearLayout(this); body.setOrientation(LinearLayout.VERTICAL);
        final Dialog dd = makeSheet(l.name, getString(R.string.list_count_fmt, store.countOf(l.id)), null, body);
        body.addView(menuRow(getString(R.string.list_add_links), false, v -> { dd.dismiss(); showAddLinks(l, done); }));
        body.addView(menuRow(getString(R.string.list_rename), false, v -> { dd.dismiss(); askListName(getString(R.string.list_rename), l.name, name -> {
            if (!store.renameList(l.id, name)) { Toast.makeText(this, R.string.list_name_bad, Toast.LENGTH_LONG).show(); return false; }
            refreshAfterListChange(); if (done != null) done.run(); return true; }); }));
        body.addView(menuRow(getString(R.string.list_copy), false, v -> { dd.dismiss(); makeCurrent(l.id);
            ((ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("playlist", store.exportText()));
            Toast.makeText(this, R.string.copied, Toast.LENGTH_SHORT).show(); refreshAfterListChange(); }));
        body.addView(menuRow(getString(R.string.list_reset), false, v -> { dd.dismiss();
            confirmSheet(getString(R.string.list_reset_fmt, l.name), getString(R.string.list_reset_msg, store.countOf(l.id)), getString(R.string.list_reset), true, () -> {
                boolean cur = l.id.equals(store.curId);
                store.resetList(l.id);
                if (cur) { idx = 0; lastPos = 0; pendingResume = 0; dropPre(); }
                refreshAfterListChange(); if (done != null) done.run(); }); }));
        body.addView(menuRow(getString(R.string.list_delete), true, v -> { dd.dismiss();
            confirmSheet(getString(R.string.list_delete_fmt, l.name), getString(R.string.list_delete_msg, store.countOf(l.id)), getString(R.string.list_delete), true, () -> {
                boolean wasCur = l.id.equals(store.curId);
                store.deleteList(l.id);
                if (wasCur) { idx = store.resumeIdx(store.curId); lastPos = store.resumePos(store.curId); if (idx < 0 || idx >= store.items.size()) { idx = 0; lastPos = 0; } dropPre(); }
                refreshAfterListChange(); if (done != null) done.run(); }); }));
        dd.show();
    }

    /** Add video(s) sheet (design 04): several links at once are fine; the check below counts real Facebook links. */
    /** Home + button, same sheet as before: one link is added as a single video and plays; several links make a new list that holds them. */
    void showAddSmart() {
        final LinearLayout body = new LinearLayout(this); body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(16), dp(4), dp(16), dp(24));
        final Dialog dd = page(getString(R.string.add_title), body);   // his add page is a full page, not a sheet
        final EditText et = fieldView(getString(R.string.add_field_hint), false);
        et.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_link, 0, 0, 0);
        et.setCompoundDrawablePadding(dp(10));
        body.addView(et, lp(-1, dp(58), 0, 6, 0, 10));
        final TextView status = tv("", 14, pal(R.attr.pSec), R.font.tajawal_medium);
        status.setPadding(dp(4), dp(2), dp(4), 0);
        final Button add = pillBtn(getString(R.string.add_btn_single), 0);
        final Button paste = pillBtn("\uD83D\uDCCB  " + getString(R.string.paste_from_clip), 0);   // his page: the paste button comes before the validity line
        body.addView(paste, lp(-1, dp(56), 0, 0, 0, 10));
        body.addView(status, lp(-1, -2, 0, 0, 0, 12));
        body.addView(add, lp(-1, dp(56), 0, 0, 0, 8));
        Button cancel = pillBtn(getString(R.string.cancel), 2);
        body.addView(cancel, lp(-1, dp(48), 0, 0, 0, 0));
        add.setEnabled(false); add.setAlpha(0.45f);
        paste.setOnClickListener(v -> {
            CharSequence clip = null;
            android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (cm != null && cm.hasPrimaryClip() && cm.getPrimaryClip() != null && cm.getPrimaryClip().getItemCount() > 0)
                clip = cm.getPrimaryClip().getItemAt(0).coerceToText(this);
            if (clip == null || clip.length() == 0) { Toast.makeText(this, R.string.paste_clip_empty, Toast.LENGTH_SHORT).show(); return; }
            et.setText(clip);
            et.setSelection(et.getText().length());
        });
        et.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence x, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence x, int a, int b, int c) { }
            @Override public void afterTextChanged(android.text.Editable e) {
                String t = e.toString().trim();
                int n = t.isEmpty() ? 0 : PlaylistStore.extractLinks(t).size();
                add.setEnabled(n > 0); add.setAlpha(n > 0 ? 1f : 0.45f);
                add.setText(n > 1 ? R.string.add_btn_many : R.string.add_btn_single);
                if (t.isEmpty()) status.setText("");
                else if (n == 1) { status.setTextColor(0xFF34C48B); status.setText("\u2713  " + getString(R.string.add_status_single)); }
                else if (n > 1) { status.setTextColor(0xFF34C48B); status.setText("\u2713  " + getString(R.string.add_status_many_fmt, n)); }
                else { status.setTextColor(0xFFFF5C6C); status.setText(R.string.paste_none); }
            }
        });
        add.setOnClickListener(v -> {
            List<String> found = PlaylistStore.extractLinks(et.getText().toString());
            if (found.isEmpty()) { Toast.makeText(this, R.string.paste_none, Toast.LENGTH_LONG).show(); return; }
            dd.dismiss();
            if (found.size() == 1) {   // same store and path as a shared link
                shared.addAll(found, getString(R.string.single_title));
                playStandalone(found.get(0));
                return;
            }
            PlaylistStore.ListInfo l = null;
            for (int n = store.lists.size() + 1; l == null && n < store.lists.size() + 200; n++) l = store.createList(getString(R.string.list_auto_fmt, n));
            if (l == null) { Toast.makeText(this, R.string.list_name_bad, Toast.LENGTH_LONG).show(); return; }
            makeCurrent(l.id);   // adding opens the list, as before; the previous list keeps its own resume point
            int[] rr2 = store.addAll(found, getString(R.string.added_title_fmt));
            Toast.makeText(this, getString(R.string.added_fmt, rr2[0], rr2[1]), Toast.LENGTH_LONG).show();
            refreshHomeText();
            showManageLinks(l);
        });
        cancel.setOnClickListener(v -> dd.dismiss());
        dd.show();
        Window w = dd.getWindow();
        if (w != null) w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        et.requestFocus();
    }

    void showAddLinks(final PlaylistStore.ListInfo l) { showAddLinks(l, null); }

    void showAddLinks(final PlaylistStore.ListInfo l, final Runnable after) {
        final LinearLayout body = new LinearLayout(this); body.setOrientation(LinearLayout.VERTICAL);
        final Dialog dd = makeSheet(getString(R.string.add_title), getString(R.string.list_add_to_fmt, l.name), null, body);
        final EditText et = fieldView(getString(R.string.paste_hint_short), true);
        body.addView(et, lp(-1, -2, 0, 4, 0, 4));
        final TextView status = tv("", 13, pal(R.attr.pSec), R.font.tajawal_medium);
        status.setPadding(dp(4), dp(4), dp(4), 0);
        body.addView(status, lp(-1, -2, 0, 0, 0, 8));
        final Button add = pillBtn(getString(R.string.add_to_list), 0);
        body.addView(add, lp(-1, dp(56), 0, 12, 0, 0));
        Button cancel = pillBtn(getString(R.string.cancel), 2);
        body.addView(cancel, lp(-1, dp(48), 0, 4, 0, 0));
        add.setEnabled(false); add.setAlpha(0.45f);
        et.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(android.text.Editable e) {
                String t = e.toString().trim();
                int n = t.isEmpty() ? 0 : PlaylistStore.extractLinks(t).size();
                add.setEnabled(n > 0); add.setAlpha(n > 0 ? 1f : 0.45f);
                if (t.isEmpty()) status.setText("");
                else if (n > 0) { status.setTextColor(0xFF34C48B); status.setText("\u2713  " + getString(R.string.valid_links_fmt, n)); }
                else { status.setTextColor(0xFFFF5C6C); status.setText(R.string.paste_none); }
            }
        });
        add.setOnClickListener(v -> {
            List<String> found = PlaylistStore.extractLinks(et.getText().toString());
            if (found.isEmpty()) { Toast.makeText(this, R.string.paste_none, Toast.LENGTH_LONG).show(); return; }
            dd.dismiss();
            makeCurrent(l.id);   // adding to a list opens it, the previous list keeps its own resume point
            int[] r = store.addAll(found, getString(R.string.added_title_fmt));
            Toast.makeText(this, getString(R.string.added_fmt, r[0], r[1]), Toast.LENGTH_LONG).show();
            if (listsDialog != null) refreshLists(); else refreshHomeText();
            if (after != null) after.run();
        });
        cancel.setOnClickListener(v -> dd.dismiss());
        dd.show();
        et.requestFocus();
    }

    static class MaxHeightRv extends androidx.recyclerview.widget.RecyclerView {
        int max;
        MaxHeightRv(Context c, int max) { super(c); this.max = max; }
        @Override protected void onMeasure(int w, int hs) { super.onMeasure(w, View.MeasureSpec.makeMeasureSpec(max, View.MeasureSpec.AT_MOST)); }
    }

    View undoBar;
    // pending undo of the last removed part
    PlaylistStore.Item undoItem; int undoPos = -1;
    final Runnable undoExpire = () -> { undoItem = null; undoPos = -1; if (undoBar != null) undoBar.setVisibility(View.GONE); };

    /** Parts sheet: search, current part centred and marked, drag handle to reorder, swipe to remove with undo. */
    void showPlaylist(final boolean fromHome) {
        h.removeCallbacks(hideRunnable);
        final LinearLayout body = new LinearLayout(this); body.setOrientation(LinearLayout.VERTICAL);
        Button add = new Button(this, null, 0, R.style.BtnText); add.setGravity(Gravity.CENTER);
        add.setText(R.string.add_plus); add.setTextColor(pal(R.attr.pAcc)); add.setTextSize(13);
        add.setBackground(rr(pal(R.attr.pElev), 16)); add.setMinWidth(0); add.setMinimumWidth(0); add.setMinHeight(0); add.setMinimumHeight(0);
        add.setPadding(dp(14), dp(8), dp(14), dp(8)); add.setLayoutParams(new LinearLayout.LayoutParams(-2, dp(48)));
        final Dialog d = makeSheet(getString(R.string.playlist_sheet_title), store.current().name, add, body, false);
        add.setOnClickListener(v -> { d.dismiss(); showAddLinks(store.current()); });

        final EditText search = fieldView(getString(R.string.search_parts_hint), false);
        body.addView(search, lp(-1, dp(48), 0, 0, 0, 8));
        final TextView none = tv(getString(R.string.no_results), 15, pal(R.attr.pTer), R.font.tajawal_regular);
        none.setGravity(Gravity.CENTER); none.setVisibility(View.GONE); none.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        final MaxHeightRv rv = new MaxHeightRv(this, (int) (getResources().getDisplayMetrics().heightPixels * 0.42f));
        final androidx.recyclerview.widget.LinearLayoutManager lm = new androidx.recyclerview.widget.LinearLayoutManager(this);
        rv.setLayoutManager(lm);
        body.addView(rv, new LinearLayout.LayoutParams(-1, -2));
        body.addView(none, lp(-1, dp(56), 0, 0, 0, 0));
        final TextView bar = tv("", 14, pal(R.attr.pText), R.font.tajawal_medium);
        final LinearLayout undo = new LinearLayout(this); undo.setGravity(Gravity.CENTER_VERTICAL); undo.setBackground(rr(pal(R.attr.pStrong), 14));
        undo.setPadding(dp(16), 0, dp(4), 0); undo.setVisibility(View.GONE); undoBar = undo;
        bar.setText(R.string.part_deleted); bar.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        undo.addView(bar, new LinearLayout.LayoutParams(0, -2, 1));
        Button undoBtn = pillBtn(getString(R.string.undo), 2); undoBtn.setTextColor(pal(R.attr.pAcc));
        undo.addView(undoBtn, new LinearLayout.LayoutParams(dp(96), dp(48)));
        body.addView(undo, lp(-1, dp(52), 0, 8, 0, 0));
        Button manage = pillBtn(getString(R.string.lists_manage), 2);
        body.addView(manage, lp(-1, dp(48), 0, 6, 0, 0));
        manage.setOnClickListener(v -> { d.dismiss(); showHome(); showLists(); });

        final List<Integer> data = new ArrayList<>();
        final Runnable[] refill = new Runnable[1];
        final androidx.recyclerview.widget.RecyclerView.Adapter<PartVH> ad = new androidx.recyclerview.widget.RecyclerView.Adapter<PartVH>() {
            @Override public PartVH onCreateViewHolder(ViewGroup parent, int vt) { return new PartVH(MainActivity.this); }
            @Override public int getItemCount() { return data.size(); }
            @Override public void onBindViewHolder(final PartVH vh, int position) {
                final int pos = data.get(position);
                PlaylistStore.Item it = store.items.get(pos);
                boolean cur = pos == idx;
                vh.title.setText(it.title);
                vh.title.setTextColor(cur ? pal(R.attr.pAcc) : pal(R.attr.pText));
                String sub = cur && lastPos > 1 ? getString(R.string.resume_from_fmt, clock((long) (lastPos * 1000))) : "";
                vh.sub.setText(sub); vh.sub.setVisibility(sub.isEmpty() ? View.GONE : View.VISIBLE);
                vh.now.setVisibility(cur ? View.VISIBLE : View.GONE);
                vh.handle.setVisibility(search.getText().toString().trim().isEmpty() ? View.VISIBLE : View.GONE);
                vh.row.setContentDescription(cur ? it.title + "، " + getString(R.string.now_playing) : it.title);
                vh.row.setOnClickListener(v -> { d.dismiss(); go(pos, 0); });
            }
        };
        rv.setAdapter(ad);
        final androidx.recyclerview.widget.ItemTouchHelper[] helper = new androidx.recyclerview.widget.ItemTouchHelper[1];
        helper[0] = new androidx.recyclerview.widget.ItemTouchHelper(new androidx.recyclerview.widget.ItemTouchHelper.SimpleCallback(androidx.recyclerview.widget.ItemTouchHelper.UP | androidx.recyclerview.widget.ItemTouchHelper.DOWN, androidx.recyclerview.widget.ItemTouchHelper.LEFT | androidx.recyclerview.widget.ItemTouchHelper.RIGHT) {
            @Override public boolean isLongPressDragEnabled() { return false; }
            @Override public int getMovementFlags(androidx.recyclerview.widget.RecyclerView r, androidx.recyclerview.widget.RecyclerView.ViewHolder vh) {
                boolean filtered = !search.getText().toString().trim().isEmpty();
                return makeMovementFlags(filtered ? 0 : androidx.recyclerview.widget.ItemTouchHelper.UP | androidx.recyclerview.widget.ItemTouchHelper.DOWN, androidx.recyclerview.widget.ItemTouchHelper.LEFT | androidx.recyclerview.widget.ItemTouchHelper.RIGHT);
            }
            @Override public boolean onMove(androidx.recyclerview.widget.RecyclerView r, androidx.recyclerview.widget.RecyclerView.ViewHolder a, androidx.recyclerview.widget.RecyclerView.ViewHolder t) {
                int from = a.getBindingAdapterPosition(), to = t.getBindingAdapterPosition();
                if (from < 0 || to < 0 || !store.move(from, to)) return false;
                idx = PlaylistStore.idxAfterMove(idx, from, to);
                saveProgress(); dropPre();
                ad.notifyItemMoved(from, to);
                return true;
            }
            @Override public void onSwiped(androidx.recyclerview.widget.RecyclerView.ViewHolder vh, int dir) {
                int ap = vh.getBindingAdapterPosition();
                if (ap < 0 || ap >= data.size()) return;
                removePart(data.get(ap), bar);
                refill[0].run();
            }
        });
        helper[0].attachToRecyclerView(rv);
        refill[0] = () -> {
            data.clear();
            String q = search.getText().toString();
            for (int i = 0; i < store.items.size(); i++) if (PlaylistStore.matchesQuery(store.items.get(i).title, q)) data.add(i);
            ad.notifyDataSetChanged();
            none.setVisibility(data.isEmpty() ? View.VISIBLE : View.GONE);
            rv.setVisibility(data.isEmpty() ? View.GONE : View.VISIBLE);
        };
        PartVH.drag = vh -> helper[0].startDrag(vh);
        refill[0].run();
        final Runnable centre = () -> {
            int at = data.indexOf(idx);
            if (at >= 0) lm.scrollToPositionWithOffset(at, Math.max(0, rv.getHeight() / 2 - dp(28)));
        };
        rv.post(centre);
        search.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence x, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence x, int a, int b, int c) { }
            @Override public void afterTextChanged(android.text.Editable e) { refill[0].run(); rv.post(centre); }
        });
        undoBtn.setOnClickListener(v -> {
            if (undoItem == null) return;
            store.insertAt(undoPos, undoItem);
            idx = PlaylistStore.idxAfterInsert(idx, undoPos);
            saveProgress(); dropPre();
            h.removeCallbacks(undoExpire); undoItem = null; undoPos = -1; undo.setVisibility(View.GONE);
            refill[0].run();
        });
        d.setOnDismissListener(x -> { h.removeCallbacks(undoExpire); undoItem = null; undoBar = null; if (!fromHome) poke(); });
        d.show();
        openDialog = d;
    }

    /** Removes the part at pos from the current list. The playing part keeps playing unless it is the one removed: then the next part in the new order starts, or playback stops. */
    void removePart(int pos, TextView bar) {
        PlaylistStore.Item it = store.removeAt(pos);
        if (it == null) return;
        boolean wasCur = pos == idx;
        idx = PlaylistStore.idxAfterRemove(idx, pos);
        dropPre();
        undoItem = it; undoPos = pos;
        if (undoBar != null) { undoBar.setVisibility(View.VISIBLE); h.removeCallbacks(undoExpire); h.postDelayed(undoExpire, 5000); }
        boolean onPlayer = emptyPanel.getVisibility() != View.VISIBLE;
        if (wasCur) {
            lastPos = 0; pendingResume = 0;
            if (onPlayer && idx < store.items.size()) go(idx, 0);
            else {
                if (idx >= store.items.size()) idx = Math.max(0, store.items.size() - 1);
                if (onPlayer) showHome(); else refreshHomeText();
            }
        } else if (emptyPanel.getVisibility() == View.VISIBLE) refreshHomeText();
        saveProgress();
    }

    static final class PartVH extends androidx.recyclerview.widget.RecyclerView.ViewHolder {
        interface Drag { void start(PartVH vh); }
        static Drag drag;
        final LinearLayout row; final TextView title, sub; final View now; final ImageButton handle;
        PartVH(MainActivity a) { this(a, new LinearLayout(a)); }
        private PartVH(final MainActivity a, LinearLayout r) {
            super(r);
            row = r; row.setGravity(Gravity.CENTER_VERTICAL); row.setMinimumHeight(a.dp(56));
            row.setPadding(a.dp(4), a.dp(4), a.dp(8), a.dp(4));
            row.setLayoutParams(new androidx.recyclerview.widget.RecyclerView.LayoutParams(-1, -2));
            row.setBackgroundColor(a.pal(R.attr.pSurface));
            handle = new ImageButton(a); handle.setImageResource(R.drawable.ic_drag); handle.setBackgroundColor(Color.TRANSPARENT);
            handle.setContentDescription(a.getString(R.string.drag_handle));
            row.addView(handle, new LinearLayout.LayoutParams(a.dp(48), a.dp(48)));
            LinearLayout meta = new LinearLayout(a); meta.setOrientation(LinearLayout.VERTICAL);
            title = a.tv("", 16, a.pal(R.attr.pText), R.font.tajawal_medium); title.setMaxLines(1); title.setEllipsize(android.text.TextUtils.TruncateAt.END);
            sub = a.tv("", 12, a.pal(R.attr.pTer), R.font.tajawal_regular);
            meta.addView(title); meta.addView(sub);
            LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(0, -2, 1); mp.setMarginStart(a.dp(4));
            row.addView(meta, mp);
            ImageView ni = new ImageView(a); ni.setImageResource(R.drawable.ic_now_playing); ni.setContentDescription(a.getString(R.string.now_playing));
            now = ni; row.addView(ni, new LinearLayout.LayoutParams(a.dp(24), a.dp(24)));
            handle.setOnTouchListener((v, e) -> { if (e.getActionMasked() == MotionEvent.ACTION_DOWN && drag != null) drag.start(PartVH.this); return false; });
        }
    }

    /** Quality sheet: rows come from the real formats. */
    void choiceSheet(CharSequence titleText, String[] names, int cur, final java.util.function.IntConsumer pick) {
        final LinearLayout body = new LinearLayout(this); body.setOrientation(LinearLayout.VERTICAL);
        final Dialog d = makeSheet(titleText, null, null, body);
        for (int i = 0; i < names.length; i++) {
            final int which = i;
            body.addView(designRowSimple(names[i], i == cur, v -> { d.dismiss(); pick.accept(which); }));
        }
        d.setOnDismissListener(x -> poke());
        d.show();
    }

    // ---------- settings page (design 07, real settings only) ----------

    final Rows rows() { return new Rows(this); }
    View designRow(CharSequence name, CharSequence sub, boolean cur, View.OnClickListener l) { return rows().designRow(name, sub, cur, l); }
    View designRowSimple(CharSequence name, boolean cur, View.OnClickListener l) { return rows().designRowSimple(name, cur, l); }
    View settingsRow(CharSequence label, CharSequence sub, CharSequence value, View trailing, View.OnClickListener l) { return rows().settingsRow(label, sub, value, trailing, l); }
    LinearLayout settingsCard(View... r) { return rows().settingsCard(r); }
    TextView groupLabel(CharSequence t) { return rows().groupLabel(t); }
    View switchRow(String title, String sub, boolean init, Rows.BoolCb cb) { return rows().switchRow(title, sub, init, cb); }

    void showSettings() {
        h.removeCallbacks(hideRunnable);
        final LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(16), 0, dp(16), dp(24));
        final Dialog d = page(getString(R.string.settings_title), body);
        // Playback: auto-next, resume, repeat mode, default quality
        body.addView(groupLabel(getString(R.string.grp_playback)));
        body.addView(settingsCard(rows().withIcon(switchRow(getString(R.string.auto_next), null, autoNextOn(), on -> prefs.edit().putBoolean("auto_next", on).apply()), R.drawable.ic_play_arrow)));
        body.addView(spacer(8));
        body.addView(settingsCard(rows().withIcon(switchRow(getString(R.string.resume_pref), null, resumeOn(), on -> prefs.edit().putBoolean("resume", on).apply()), R.drawable.ic_clock)));
        body.addView(spacer(8));
        body.addView(settingsCard(rows().withIcon(switchRow(getString(R.string.zero_rate), null, zeroRateOn(), on -> { prefs.edit().putBoolean("zero_rate", on).apply(); FbResolver.lite = on; }), R.drawable.ic_fb_view)));
        body.addView(spacer(8));
        final TextView repVal = tv(repeatLabel(repeat), 14, pal(R.attr.pSec), R.font.tajawal_regular);
        final View repRow = settingsRow(getString(R.string.repeat_mode), null, null, repVal, v -> {
            String[] names = {repeatLabel(REPEAT_NONE), repeatLabel(REPEAT_LIST), repeatLabel(REPEAT_ONE)};
            choiceSheet(getString(R.string.repeat_mode), names, repeat, which -> { setRepeat(which, false); repVal.setText(repeatLabel(repeat)); });
        });
        body.addView(settingsCard(rows().withIcon(repRow, R.drawable.ic_repeat)));
        body.addView(spacer(8));
        final TextView qVal = tv(savedQuality() > 0 ? savedQuality() + "p" : getString(R.string.q_pill_auto), 14, pal(R.attr.pSec), R.font.tajawal_regular);
        body.addView(settingsCard(rows().withIcon(settingsRow(getString(R.string.quality_default), null, null, qVal, v -> {
            final int[] hs = {0, 1080, 720, 480, 360, 240};
            final int sq = savedQuality();
            final java.util.ArrayList<Integer> opts = new java.util.ArrayList<>();
            for (int x : hs) opts.add(x);
            if (sq > 0 && !opts.contains(sq)) opts.add(1, sq);   // keep a non-standard saved height visible
            final LinearLayout qb = new LinearLayout(this); qb.setOrientation(LinearLayout.VERTICAL);
            final Dialog qd = makeSheet(getString(R.string.quality_default), getString(R.string.quality_default_sub), null, qb);
            for (final int o : opts) {
                String nm = o == 0 ? getString(R.string.q_pill_auto) : o + "p";
                qb.addView(designRowSimple(nm, o == sq, x -> { qd.dismiss(); prefs.edit().putInt("q_height", o).apply(); qVal.setText(o == 0 ? getString(R.string.q_pill_auto) : o + "p"); }));
            }
            qd.show();
        }), R.drawable.ic_quality)));
        // Appearance
        body.addView(groupLabel(getString(R.string.grp_appearance)));
        final Switch sw = new Switch(this);
        sw.setThumbDrawable(getDrawable(R.drawable.sw_thumb)); sw.setTrackDrawable(getDrawable(R.drawable.sw_track));
        sw.setShowText(false); sw.setChecked(dark);
        body.addView(settingsCard(rows().withIcon(settingsRow(getString(R.string.dark_mode), null, null, sw, v -> sw.toggle()), R.drawable.ic_moon)));
        final TextView scVal = tv(getString(Scheme.labelRes(Scheme.current(prefs))), 14, pal(R.attr.pSec), R.font.tajawal_regular);
        body.addView(spacer(8));
        body.addView(settingsCard(rows().withIcon(settingsRow(getString(R.string.scheme_title), null, null, scVal, v -> { d.dismiss(); showSchemes(); }), R.drawable.ic_palette)));
        // About
        String vn = "";
        try { vn = getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (Exception ignored) { }
        body.addView(groupLabel(getString(R.string.grp_about)));
        body.addView(settingsCard(rows().withIcon(settingsRow(getString(R.string.version_label), getString(R.string.app_name), vn, null, null), R.drawable.ic_info)));
        body.addView(spacer(8));
        body.addView(settingsCard(rows().withIcon(settingsRow(getString(R.string.upd_row), null, null, null, v -> showUpdate()), R.drawable.ic_download)));
        body.addView(spacer(8));
        // Danger zone, last, apart from the normal rows, with its own confirmation
        View gap = spacer(28); body.addView(gap);
        TextView dz = groupLabel(getString(R.string.danger_zone)); dz.setTextColor(0xFFFF5C6C); body.addView(dz);
        View danger = settingsRow(getString(R.string.reset_all_lists), null, null, null, v -> confirmSheet(getString(R.string.reset_all_lists), getString(R.string.reset_all_msg), getString(R.string.reset_all_lists), true, () -> {
            store.resetAll();
            idx = 0; lastPos = 0; pendingResume = 0; dropPre();
            if (listsDialog != null) { listsDialog.dismiss(); listsDialog = null; }
            d.dismiss();
            refreshHomeText();
        }));
        LinearLayout dcard = new LinearLayout(this);   // his red outlined button, not a card row
        dcard.setOrientation(LinearLayout.VERTICAL);
        dcard.addView(rows().dangerButton(getString(R.string.reset_all_lists), v -> confirmSheet(getString(R.string.reset_all_lists), getString(R.string.reset_all_msg), getString(R.string.reset_all_lists), true, () -> {
            store.resetAll();
            idx = 0; lastPos = 0; pendingResume = 0; dropPre();
            if (listsDialog != null) { listsDialog.dismiss(); listsDialog = null; }
            d.dismiss();
            refreshHomeText();
        })));
        dcard.setBackground(rr(pal(R.attr.pSurface), 16));
        body.addView(dcard);
        sw.setOnCheckedChangeListener((b2, on) -> {
            prefs.edit().putBoolean("dark", on).apply();
            saveProgress();
            d.dismiss();
            recreate();
        });
        d.show();
        Window w = d.getWindow();
        if (w != null) w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
    }

    /** Colour switcher: the six schemes from his mockups, applied app-wide and remembered. Blue is the default. */
    void showSchemes() {
        final LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(16), dp(4), dp(16), dp(24));
        final Dialog d = page(getString(R.string.scheme_title), body);
        body.addView(tv(getString(R.string.scheme_sub), 13, pal(R.attr.pSec), R.font.tajawal_regular), lp(-1, -2, 4, 0, 4, 12));
        final String cur = Scheme.current(prefs);
        for (final String key : Scheme.KEYS) {
            final boolean on = key.equals(cur);
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackground(rr(on ? pal(R.attr.pElev) : pal(R.attr.pSurface), 16));
            row.setPadding(dp(16), dp(14), dp(16), dp(14));
            android.widget.ImageView dot = new android.widget.ImageView(this);
            dot.setBackground(rr(Scheme.SWATCH[Scheme.index(key)], 99));
            row.addView(dot, new LinearLayout.LayoutParams(dp(22), dp(22)));
            TextView name = tv(getString(Scheme.labelRes(key)), 16, on ? pal(R.attr.pAcc) : pal(R.attr.pText), R.font.tajawal_medium);
            name.setPadding(dp(14), 0, dp(14), 0);
            row.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
            if (on) {
                android.widget.ImageView check = new android.widget.ImageView(this);
                check.setImageResource(R.drawable.ic_check);
                check.setColorFilter(pal(R.attr.pAcc));
                row.addView(check, new LinearLayout.LayoutParams(dp(20), dp(20)));
            }
            row.setOnClickListener(v -> {
                if (key.equals(Scheme.current(prefs))) { d.dismiss(); return; }
                prefs.edit().putString("scheme", key).apply();
                saveProgress();
                d.dismiss();
                recreate();   // every screen and sheet is rebuilt in the new scheme
            });
            body.addView(row, lp(-1, dp(60), 0, 0, 0, 10));
        }
        d.show();
        Window w = d.getWindow();
        if (w != null) w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
    }

    static final String DEFAULT_UPD_URL = "https://raw.githubusercontent.com/zapks-cloud/fb-playlist/main/update.json";

    /** In-app update page: check a manifest, download, verify, then Android's own install confirmation. */
    String updUrl() {
        String u = prefs.getString("upd_url", "");
        // A URL saved by 7.9.x points at the retired manifest repo, which would hide new releases: treat it as "use the default".
        if (u.isEmpty() || u.contains("/fbplaylist-update/")) return DEFAULT_UPD_URL;
        return u;
    }

    /** The "new version" prompt, in the app's own sheet style: accent badge, version, notes card, Update (accent) and Later. */
    void showUpdatePrompt(String versionName, String notes) {
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setGravity(Gravity.CENTER_HORIZONTAL);
        final ImageView badge = new ImageView(this);
        badge.setBackgroundResource(R.drawable.bg_circle_acc);
        badge.setImageResource(R.drawable.ic_logo_play);
        badge.setPadding(dp(16), dp(16), dp(16), dp(16));
        body.addView(badge, lp(dp(64), dp(64), 0, 4, 0, 12));
        TextView ver = tv(getString(R.string.upd_available_fmt, versionName), 18, pal(R.attr.pText), R.font.tajawal_bold);
        ver.setGravity(Gravity.CENTER);
        body.addView(ver, lp(-1, -2, 0, 0, 0, 12));
        if (notes != null && !notes.isEmpty()) {
            TextView n = tv(notes, 14, pal(R.attr.pSec), R.font.tajawal_regular);
            n.setBackground(rr(pal(R.attr.pElev), 16));
            n.setPadding(dp(16), dp(12), dp(16), dp(12));
            body.addView(n, lp(-1, -2, 0, 0, 0, 16));
        }
        final Button now = pillBtn(getString(R.string.upd_auto_now), 0);
        final Button later = pillBtn(getString(R.string.upd_auto_later), 2);
        body.addView(now, lp(-1, dp(56), 0, 0, 0, 0));
        body.addView(later, lp(-1, dp(48), 0, 8, 0, 0));
        final Dialog d = makeSheet(getString(R.string.upd_auto_title), null, null, body);
        now.setOnClickListener(v -> { d.dismiss(); showUpdate(true); });
        later.setOnClickListener(v -> d.dismiss());
        d.show();
    }

    private boolean updAutoChecked;

    /** Once per app launch: look for a new version in the background and offer it in a dialog (Update now / Later). Silent when offline or up to date. */
    void autoUpdateCheck() {
        if (updAutoChecked) return;
        updAutoChecked = true;
        final String url = updUrl();
        final int cur;
        int vc = 0;
        try { vc = getPackageManager().getPackageInfo(getPackageName(), 0).versionCode; } catch (Exception ignored) { }
        cur = vc;
        new Thread(() -> {
            Updater.Info inf = null;
            try { inf = Updater.parse(Updater.fetch.get(url)); } catch (Exception ignored) { }
            final Updater.Info r = inf;
            if (!Updater.newer(r, cur)) return;
            h.post(() -> {
                if (isDestroyed() || isFinishing()) return;
                String vn = r.versionName.isEmpty() ? String.valueOf(r.versionCode) : r.versionName;
                showUpdatePrompt(vn, r.notes);
            });
        }, "upd-auto").start();
    }

    void showUpdate() { showUpdate(false); }

    void showUpdate(boolean autoCheck) {
        final LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(16), dp(8), dp(16), dp(24));
        final Dialog d = page(getString(R.string.upd_title), body);
        final java.util.concurrent.atomic.AtomicBoolean active = new java.util.concurrent.atomic.AtomicBoolean(true);
        final java.io.File updateFile = new java.io.File(getCacheDir(), "upd/app-" + java.util.UUID.randomUUID() + ".apk");
        d.setOnDismissListener(x -> { active.set(false); updateFile.delete(); });
        String vn = ""; int vc = 0;
        try { android.content.pm.PackageInfo pi = getPackageManager().getPackageInfo(getPackageName(), 0); vn = pi.versionName; vc = pi.versionCode; } catch (Exception ignored) { }
        final int curCode = vc;
        ImageView updMark = new ImageView(this);   // his update page carries the app mark above the version line
        updMark.setImageResource(R.drawable.ic_logo_ring);
        updMark.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams ump = new LinearLayout.LayoutParams(dp(76), dp(76));
        ump.gravity = android.view.Gravity.CENTER_HORIZONTAL;
        ump.bottomMargin = dp(10);
        body.addView(updMark, ump);
        body.addView(tv(getString(R.string.upd_current_fmt, vn), 16, pal(R.attr.pText), R.font.tajawal_medium), lp(-1, -2, 0, 0, 0, 8));
        // his success card: a green panel with a tick, shown once a newer version is found
        final LinearLayout okCard = new LinearLayout(this);
        okCard.setOrientation(LinearLayout.HORIZONTAL);
        okCard.setGravity(android.view.Gravity.CENTER_VERTICAL);
        okCard.setBackgroundResource(R.drawable.bg_ok_card);
        okCard.setPadding(dp(14), dp(12), dp(14), dp(12));
        okCard.setVisibility(View.GONE);
        ImageView okIcon = new ImageView(this);
        okIcon.setImageResource(R.drawable.ic_check);
        okIcon.setColorFilter(0xFF34C48B);
        okIcon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        okCard.addView(okIcon, lp(22, 22, 0, 0, 10, 0));
        final TextView okText = tv("", 14, 0xFF34C48B, R.font.tajawal_medium);
        okCard.addView(okText, new LinearLayout.LayoutParams(0, -2, 1));
        body.addView(okCard, lp(-1, -2, 0, 0, 0, 10));
        final TextView status = tv("", 14, pal(R.attr.pSec), R.font.tajawal_regular);
        body.addView(status, lp(-1, -2, 0, 0, 0, 12));
        final Button check = pillBtn(getString(R.string.upd_check), 0);
        final Button dl = pillBtn(getString(R.string.upd_download), 0);
        final Button src = pillBtn(getString(R.string.upd_set_source), 2);
        body.addView(check, lp(-1, dp(56), 0, 4, 0, 0));
        dl.setBackgroundResource(R.drawable.bg_pill_outline);   // his page has one solid action; this one is the lighter step
        dl.setTextColor(pal(R.attr.pAcc));
        body.addView(dl, lp(-1, dp(48), 0, 10, 0, 0));
        body.addView(src, lp(-1, dp(40), 0, 6, 0, 0));
        body.addView(tv(getString(R.string.upd_confirm_note), 12, pal(R.attr.pSec), R.font.tajawal_regular), lp(-1, -2, 0, 12, 0, 0));
        dl.setVisibility(View.GONE);
        final Updater.Info[] found = {null};
        final boolean[] busy = {false};
        // One place for button state: nothing can be pressed while a check or a download runs.
        final Runnable gate = () -> { check.setEnabled(!busy[0]); dl.setEnabled(!busy[0]); src.setEnabled(!busy[0]); dl.setVisibility(found[0] != null ? View.VISIBLE : View.GONE); };

        src.setOnClickListener(v -> { if (busy[0]) return; askText(getString(R.string.upd_set_source), updUrl(), getString(R.string.upd_source_hint), 300, txt -> {
            String t = txt.trim();
            if (!t.isEmpty() && !Updater.httpsUrl(t)) { Toast.makeText(this, R.string.upd_source_bad, Toast.LENGTH_LONG).show(); return false; }
            prefs.edit().putString("upd_url", t).apply();
            found[0] = null; gate.run();
            status.setText("");
            return true;
        }); });
        check.setOnClickListener(v -> {
            if (busy[0]) return;
            final String url = updUrl();
            busy[0] = true; found[0] = null; gate.run(); status.setText(R.string.upd_checking);
            okCard.setVisibility(View.GONE);
            new Thread(() -> {
                Updater.Info inf = null;
                try { inf = Updater.parse(Updater.fetch.get(url)); } catch (Exception ignored) { }
                final Updater.Info r = inf;
                h.post(() -> {
                    if (!active.get() || isDestroyed() || isFinishing()) return;
                    busy[0] = false;
                    if (r == null) { status.setText(R.string.upd_failed_net); gate.run(); return; }
                    if (!Updater.newer(r, curCode)) { status.setText(R.string.upd_latest); gate.run(); return; }
                    found[0] = r; gate.run();
                    status.setText(getString(R.string.upd_available_fmt, r.versionName.isEmpty() ? String.valueOf(r.versionCode) : r.versionName) + (r.notes.isEmpty() ? "" : "\n" + r.notes));
                    okText.setText(getString(R.string.upd_ok_fmt, r.versionName.isEmpty() ? String.valueOf(r.versionCode) : r.versionName));
                    okCard.setVisibility(View.VISIBLE);
                });
            }, "upd-check").start();
        });
        dl.setOnClickListener(v -> {
            final Updater.Info r = found[0];
            if (r == null || busy[0]) return;
            if (!Updater.canInstall.test(this)) {   // one-time Android permission for this app, granted by the user in system settings
                status.setText(R.string.upd_need_permission);
                try { startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + getPackageName()))); } catch (Exception ignored) { }
                return;
            }
            busy[0] = true; gate.run();
            status.setText(getString(R.string.upd_downloading_fmt, 0));
            final UpdProgress up = showUpdateProgress();   // the window the user watches while the file comes down
            new Thread(() -> {
                String msg = null;
                java.io.File f = updateFile;
                try {
                    f.getParentFile().mkdirs();
                    final long[] last = {0};
                    boolean ok = Updater.downloader.run(r, f, (done, total) -> {
                        long now = android.os.SystemClock.uptimeMillis();
                        final boolean end = total > 0 && done >= total;
                        if (!end && now - last[0] < 120) return;   // about eight updates a second, and always the last one
                        last[0] = now;
                        final int pc = total > 0 ? (int) Math.min(100, done * 100 / total) : 0;
                        h.post(() -> {
                            up.setProgress(pc, done, total);
                            if (active.get() && !isDestroyed() && !isFinishing()) status.setText(getString(R.string.upd_downloading_fmt, pc));
                        });
                    });
                    if (!active.get() || isDestroyed() || isFinishing()) { f.delete(); return; }
                    if (!ok) msg = getString(R.string.upd_failed_hash);
                    else if (Updater.verifier.check(this, f, r) != null) msg = getString(R.string.upd_failed_verify);
                    else {
                        h.post(() -> {
                            if (!active.get() || isDestroyed() || isFinishing()) { f.delete(); up.dismiss(); return; }
                            up.setInstalling();   // the verified file is being handed to Android's installer now
                            String result = getString(R.string.upd_confirm_note);
                            final long[] got = {0};
                            Updater.statusListener = in -> h.post(() -> {
                                got[0] = 1;
                                if (!active.get() || isDestroyed() || isFinishing()) return;
                                int st = in.getIntExtra(android.content.pm.PackageInstaller.EXTRA_STATUS, android.content.pm.PackageInstaller.STATUS_FAILURE);
                                if (st == android.content.pm.PackageInstaller.STATUS_PENDING_USER_ACTION) {
                                    Intent c = in.getParcelableExtra(Intent.EXTRA_INTENT);
                                    if (c == null) { status.setText(getString(R.string.upd_install_failed) + "\n[no prompt intent]"); return; }
                                    up.dismiss();   // the system's own install screen is in front from here on
                                    try { startActivity(c); status.setText(getString(R.string.upd_confirm_note)); }
                                    catch (Exception e) { status.setText(getString(R.string.upd_install_failed) + "\n[prompt: " + e.getClass().getSimpleName() + "]"); }
                                } else if (st != android.content.pm.PackageInstaller.STATUS_SUCCESS) {
                                    String m = in.getStringExtra(android.content.pm.PackageInstaller.EXTRA_STATUS_MESSAGE);
                                    status.setText(getString(R.string.upd_install_failed) + "\n[status " + st + (m == null ? "" : " " + (m.length() > 90 ? m.substring(0, 90) : m)) + "]");
                                }
                            });
                            h.postDelayed(() -> { if (got[0] == 0 && active.get() && !isDestroyed() && !isFinishing()) status.setText(getString(R.string.upd_install_failed) + "\n[no answer from the installer]"); }, 20000);
                            try { Updater.installer.run(this, f); } catch (Exception e) { result = getString(R.string.upd_install_failed) + "\n[" + Updater.detailOf(e) + "]"; }
                            finally { f.delete(); }
                            busy[0] = false; gate.run(); status.setText(result);
                        });
                        return;
                    }
                } catch (Exception e) { msg = getString(R.string.upd_failed_net); }
                f.delete();   // the installer has its own copy; a refused or failed file is never kept
                final String m = msg;
                h.post(() -> { if (!active.get() || isDestroyed() || isFinishing()) { up.dismiss(); return; } busy[0] = false; gate.run(); if (m != null) up.dismiss(); status.setText(m == null ? getString(R.string.upd_confirm_note) : m); });
            }, "upd-download").start();
        });
        d.show();
        Window w = d.getWindow();
        if (w != null) w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        if (autoCheck) check.performClick();
    }

    /**
     * The update download as a small window in the middle of the screen: a bar, the percentage and the bytes moved,
     * then an indeterminate bar while the verified file is handed to Android's installer. Closed when the system's own
     * install screen comes up, so the user is never left staring at a page that says nothing.
     */
    final class UpdProgress {
        Dialog d; android.widget.ProgressBar bar; TextView text;
        void setProgress(int pc, long done, long total) {
            if (d == null || !d.isShowing()) return;
            bar.setIndeterminate(false);
            bar.setProgress(pc);
            text.setText(total > 0 ? getString(R.string.upd_dl_progress_fmt, pc, mb(done), mb(total)) : getString(R.string.upd_dl_progress_unknown_fmt, mb(done)));
        }
        void setInstalling() {
            if (d == null || !d.isShowing()) return;
            bar.setIndeterminate(true);
            text.setText(R.string.upd_dl_installing);
        }
        void dismiss() { try { if (d != null && d.isShowing()) d.dismiss(); } catch (Exception ignored) { } }
    }

    /** Bytes as megabytes with one decimal, for the progress window. */
    String mb(long b) { return String.format(java.util.Locale.US, "%.1f", Math.max(0, b) / 1048576.0); }

    UpdProgress showUpdateProgress() {
        UpdProgress p = new UpdProgress();
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(22), dp(20), dp(22), dp(20));
        box.setBackground(rr(pal(R.attr.pSurface), 20));
        box.addView(tv(getString(R.string.upd_dl_title), 17, pal(R.attr.pText), R.font.tajawal_bold), lp(-1, -2, 0, 0, 0, 14));
        p.bar = new android.widget.ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        p.bar.setMax(100); p.bar.setProgress(0);
        box.addView(p.bar, lp(-1, dp(8), 0, 0, 0, 10));
        p.text = tv("", 13, pal(R.attr.pSec), R.font.tajawal_regular);
        box.addView(p.text, lp(-1, -2, 0, 0, 0, 0));
        Dialog d = new Dialog(this, Scheme.styleId(Scheme.current(prefs), dark));
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        d.setContentView(box);
        d.setCancelable(false);
        p.d = d;
        d.show();
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0x00000000));
            w.setLayout(Math.min(dp(320), getResources().getDisplayMetrics().widthPixels - dp(48)), ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        return p;
    }

    View spacer(int hDp) { View v = new View(this); v.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(hDp))); return v; }
}
