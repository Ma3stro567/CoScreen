package dev.coscreen.browser;

import com.cinemamod.mcef.MCEF;
import com.cinemamod.mcef.MCEFBrowser;
import dev.coscreen.Cfg;
import dev.coscreen.CoScreenClient;
import org.cef.browser.CefBrowser;
import org.cef.browser.CefFrame;
import org.cef.handler.CefDisplayHandlerAdapter;
import org.cef.handler.CefLoadHandlerAdapter;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * One off-screen Chromium browser bound to one shared stream.
 *
 * <p>Playback state is read back out of the page through the window title: a
 * tiny JS agent writes {@code CS|<time>|<paused>|<title>} into
 * {@code document.title}, which arrives here via {@link CefDisplayHandlerAdapter}.
 * That avoids needing a CEF message router.
 */
public final class BrowserInstance {

    private static final String STATE_PREFIX = "CS|";

    /**
     * Injected once per page load. Twice a second it reports playback state
     * through the window title and enforces the volume the mod asked for —
     * enforcing on a timer is what makes it survive YouTube's SPA navigation.
     */
    private static final String AGENT_JS =
            "(function(){if(window.__csAgent)return;window.__csAgent=1;" +
            "if(typeof window.__csVol!=='number')window.__csVol=0.7;" +
            "var last='';" +
            "function pageTitle(){var m=document.querySelector('meta[property=\"og:title\"]');" +
            "if(m&&m.content)return m.content;" +
            "var h=document.querySelector('h1.ytd-watch-metadata,h1.title');" +
            "if(h&&h.innerText)return h.innerText;return window.__csBase||'';}" +
            "window.__csBase=document.title;" +
            "setInterval(function(){try{" +
            "var all=document.querySelectorAll('video,audio');" +
            "for(var i=0;i<all.length;i++){var e=all[i];" +
            "if(Math.abs(e.volume-window.__csVol)>0.01)e.volume=window.__csVol;" +
            "if(e.muted&&window.__csVol>0)e.muted=false;}" +
            "var v=document.querySelector('video');" +
            "var t=v?v.currentTime.toFixed(2):'-1';" +
            "var p=(!v||v.paused)?'1':'0';" +
            "var a=document.activeElement;" +
            "var ed=(a&&(a.tagName==='INPUT'||a.tagName==='TEXTAREA'||a.isContentEditable))?'1':'0';" +
            "var ad=(document.querySelector('.ad-showing,.video-ads,.ytp-ad-player-overlay,.ytp-ad-module')!==null)?'1':'0';" +
            "var u=window.location.href.replace(/\\|/g,'');" +
            "var s='CS|'+t+'|'+p+'|'+ed+'|'+ad+'|'+u+'|'+pageTitle().replace(/\\|/g,' ').slice(0,120);" +
            "if(s!==last){last=s;document.title=s;}" +
            "}catch(e){}},250);})();";

    public final String streamId;

    private MCEFBrowser browser;
    private boolean closed;

    /** Latest values reported by the page. */
    private volatile double playbackTime = -1;
    private volatile boolean playbackPaused = true;
    private volatile boolean editing;
    private volatile boolean isAd;
    /** Set from the CEF thread, drained on the client tick. */
    private volatile String pendingNavigate;
    private volatile String pageTitle = "";
    private volatile String currentUrl;

    /** Set while we apply a remote command, so we do not echo it back. */
    private boolean applyingRemote;

    /** Current off-screen size; the fullscreen view temporarily changes it. */
    private int surfaceWidth = Cfg.BROWSER_WIDTH;
    private int surfaceHeight = Cfg.BROWSER_HEIGHT;

    /** Last gain actually pushed into the page, 0..1; -1 means "unknown". */
    private double appliedGain = -1.0;

    public BrowserInstance(String streamId, String url) {
        this.streamId = streamId;
        this.currentUrl = url == null || url.isEmpty() ? Cfg.DEFAULT_URL : url;
    }

    // ---------------------------------------------------------------- setup //

    /** Creates the underlying browser once MCEF is up. Call from the render thread. */
    public boolean ensureCreated() {
        if (closed) {
            return false;
        }
        if (browser != null) {
            return true;
        }
        if (!MCEF.isInitialized()) {
            return false;
        }
        installHandlersOnce();
        browser = MCEF.createBrowser(currentUrl, false, surfaceWidth, surfaceHeight);
        // MCEF's default cursor listener calls glfwSetInputMode(GLFW_CURSOR_NORMAL),
        // which releases Minecraft's mouse grab: an OS cursor appears next to the
        // crosshair and the camera stops turning once it reaches a window edge.
        // We never want a page to touch the game's input mode.
        browser.setCursorChangeListener(cursorId -> { });
        LIVE.put(browser.getIdentifier(), this);
        return true;
    }

    /**
     * MCEF exposes only a single shared {@code CefClient}, so handlers are
     * installed exactly once and dispatched by browser identifier. Registering
     * them per browser would leak a handler on every spawn.
     */
    private static final Map<Integer, BrowserInstance> LIVE = new ConcurrentHashMap<>();
    private static boolean handlersInstalled;

    private static BrowserInstance lookup(CefBrowser b) {
        return b == null ? null : LIVE.get(b.getIdentifier());
    }

    private static void installHandlersOnce() {
        if (handlersInstalled) {
            return;
        }
        handlersInstalled = true;

        MCEF.getClient().addLoadHandler(new CefLoadHandlerAdapter() {
            @Override
            public void onLoadEnd(CefBrowser b, CefFrame frame, int httpStatusCode) {
                BrowserInstance self = lookup(b);
                if (self != null) {
                    self.injectAgent();
                }
            }
        });

        MCEF.getClient().addDisplayHandler(new CefDisplayHandlerAdapter() {
            @Override
            public void onTitleChange(CefBrowser b, String title) {
                BrowserInstance self = lookup(b);
                if (self == null || title == null) {
                    return;
                }
                if (title.startsWith(STATE_PREFIX)) {
                    self.parseState(title);
                } else {
                    self.pageTitle = title;
                }
            }

            @Override
            public void onAddressChange(CefBrowser b, CefFrame frame, String url) {
                BrowserInstance self = lookup(b);
                if (self == null || (frame != null && !frame.isMain())) {
                    return;
                }
                self.currentUrl = url;
                if (!self.applyingRemote) {
                    // CEF thread — never touch mod state from here
                    self.pendingNavigate = url;
                }
            }
        });
    }

    private void injectAgent() {
        if (browser != null) {
            browser.executeJavaScript(AGENT_JS, browser.getURL(), 0);
            // fresh page: whatever we pushed before is gone, so push it again
            appliedGain = -1.0;
        }
    }

    /**
     * Sets the playback gain, 0..1. Cheap to call every few ticks — the JS is
     * only sent when the value actually moved.
     */
    public void applyGain(double gain) {
        double g = Math.max(0.0, Math.min(1.0, gain));
        if (appliedGain >= 0.0 && Math.abs(g - appliedGain) < 0.015) {
            return;
        }
        appliedGain = g;
        js("window.__csVol=" + String.format(java.util.Locale.ROOT, "%.3f", g) + ";");
    }

    public double appliedGain() {
        return Math.max(0.0, appliedGain);
    }

    private void parseState(String title) {
        String[] parts = title.split("\\|", 7);
        if (parts.length < 4) {
            return;
        }
        try {
            playbackTime = Double.parseDouble(parts[1]);
            playbackPaused = "1".equals(parts[2]);
            editing = "1".equals(parts[3]);
            if (parts.length > 4) {
                isAd = "1".equals(parts[4]);
            }
            if (parts.length > 5) {
                String pageUrl = parts[5];
                if (pageUrl != null && !pageUrl.isBlank() && !pageUrl.equals(currentUrl)) {
                    currentUrl = pageUrl;
                    if (!applyingRemote) {
                        // CEF thread — never touch mod state from here
                        pendingNavigate = pageUrl;
                    }
                }
            }
            if (parts.length > 6) {
                pageTitle = parts[6];
            }
        } catch (NumberFormatException ignored) {
            // page wrote something unexpected; keep the previous state
        }
    }

    // ---------------------------------------------------------------- access //

    public MCEFBrowser raw() {
        return browser;
    }

    public boolean ready() {
        return browser != null && browser.getRenderer().getTextureID() != 0;
    }

    public int textureId() {
        return browser == null ? 0 : browser.getRenderer().getTextureID();
    }

    public double playbackTime() {
        return playbackTime;
    }

    public boolean playbackPaused() {
        return playbackPaused;
    }

    /** Resizes the off-screen surface. Used by the fullscreen browser view. */
    public void resize(int width, int height) {
        if (width <= 0 || height <= 0 || (width == surfaceWidth && height == surfaceHeight)) {
            return;
        }
        surfaceWidth = width;
        surfaceHeight = height;
        if (browser != null) {
            browser.resize(width, height);
        }
    }

    public void resetSurface() {
        resize(Cfg.BROWSER_WIDTH, Cfg.BROWSER_HEIGHT);
    }

    public boolean isAd() {
        return isAd;
    }

    /**
     * Takes the navigation the page reported on the CEF thread, or null.
     * Called from the client tick, so mod state is only ever touched from the
     * game thread.
     */
    public String consumePendingNavigate() {
        String url = pendingNavigate;
        if (url != null) {
            pendingNavigate = null;
        }
        return url;
    }

    /**
     * Identity of what a URL is actually showing: the YouTube video id when
     * there is one, otherwise the address without its query string.
     *
     * <p>YouTube keeps rewriting its own address bar, so comparing URLs as plain
     * strings says "different page" every few seconds and reloads forever.
     */
    public static String videoKey(String url) {
        if (url == null) {
            return "";
        }
        String u = url.trim();
        int hash = u.indexOf('#');
        if (hash >= 0) {
            u = u.substring(0, hash);
        }
        String id = youtubeId(u);
        if (!id.isEmpty()) {
            return "yt:" + id;
        }
        int q = u.indexOf('?');
        return q >= 0 ? u.substring(0, q) : u;
    }

    private static String youtubeId(String u) {
        for (String marker : new String[]{"?v=", "&v="}) {
            int i = u.indexOf(marker);
            if (i >= 0) {
                return cut(u.substring(i + marker.length()));
            }
        }
        for (String marker : new String[]{"youtu.be/", "/embed/", "/shorts/", "/live/"}) {
            int i = u.indexOf(marker);
            if (i >= 0) {
                return cut(u.substring(i + marker.length()));
            }
        }
        return "";
    }

    private static String cut(String s) {
        int end = s.length();
        for (char c : new char[]{'?', '&', '/'}) {
            int p = s.indexOf(c);
            if (p >= 0 && p < end) {
                end = p;
            }
        }
        return s.substring(0, end);
    }

    /** True when both URLs point at the same video / page, ignoring query churn. */
    public static boolean sameVideo(String a, String b) {
        String ka = videoKey(a);
        return !ka.isEmpty() && ka.equals(videoKey(b));
    }

    public boolean hasVideo() {
        return playbackTime >= 0;
    }

    /**
     * True while the page has a text field focused. The mod only steals the
     * keyboard from the game while this is set, so WASD keeps working the rest
     * of the time.
     */
    public boolean isEditing() {
        return editing;
    }

    public String pageTitle() {
        return pageTitle == null ? "" : pageTitle;
    }

    public String url() {
        return currentUrl == null ? "" : currentUrl;
    }

    // ---------------------------------------------------------------- control //

    public void navigate(String url, boolean remote) {
        if (browser == null || url == null || url.isEmpty()) {
            return;
        }
        applyingRemote = remote;
        currentUrl = url;
        playbackTime = -1;
        appliedGain = -1.0;
        browser.loadURL(url);
        applyingRemote = false;
    }

    public void js(String code) {
        if (browser != null) {
            browser.executeJavaScript(code, browser.getURL(), 0);
        }
    }

    public void play() {
        js("(function(){var v=document.querySelector('video');if(v)v.play();})()");
    }

    public void pause() {
        js("(function(){var v=document.querySelector('video');if(v)v.pause();})()");
    }

    public void togglePlay() {
        js("(function(){var v=document.querySelector('video');if(!v)return;" +
           "if(v.paused)v.play();else v.pause();})()");
    }

    public void seekBy(double seconds) {
        js("(function(){var v=document.querySelector('video');if(v)v.currentTime=Math.max(0,v.currentTime+("
           + seconds + "));})()");
    }

    public void seekTo(double seconds) {
        js("(function(){var v=document.querySelector('video');if(v)v.currentTime=Math.max(0,"
           + seconds + ");})()");
    }

    public void setPaused(boolean paused) {
        if (paused) {
            pause();
        } else {
            play();
        }
    }

    public void reload() {
        if (browser != null) {
            browser.reload();
        }
    }

    public void goBack() {
        if (browser != null) {
            browser.goBack();
        }
    }

    public void close() {
        closed = true;
        if (browser != null) {
            LIVE.remove(browser.getIdentifier());
            try {
                browser.close();
            } catch (Exception ex) {
                CoScreenClient.LOG.warn("failed to close browser: {}", ex.toString());
            }
            browser = null;
        }
    }

    public boolean isClosed() {
        return closed;
    }
}
