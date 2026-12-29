package com.basa.bashgram;

import java.io.UnsupportedEncodingException;
import java.net.IDN;
import java.net.URLDecoder;
import java.util.Locale;

/** Pravila za adrese i povlacenje prstom. Bez Androida, da se moze testirati na racunaru. */
final class Sections {
    static final int CHAT = 0;
    static final int FEED = 1;
    static final int REELS = 2;
    /** Prijava, provjere i sl. */
    static final int NONE = -1;

    static final String[] PATHS = {"/direct/inbox/", "/", "/reels/"};
    static final String[] NAMES = {"Chat", "Početna", "Reels"};
    static final String HOME = "https://www.instagram.com";

    static final int STAY = 0;
    static final int BACK = 1;
    static final int OPEN = 2;

    private Sections() {}

    static String host(String url) {
        if (url == null || !url.startsWith("https://")) return "";
        String rest = url.substring(8);
        int end = rest.length();
        for (char c : new char[] {'/', '?', '#'}) {
            int i = rest.indexOf(c);
            if (i >= 0 && i < end) end = i;
        }
        String authority = rest.substring(0, end);
        int at = authority.lastIndexOf('@');
        if (at >= 0) authority = authority.substring(at + 1);
        int colon = authority.indexOf(':');
        if (colon >= 0) authority = authority.substring(0, colon);
        return authority.toLowerCase(Locale.ROOT);
    }

    static String path(String url) {
        if (url == null || !url.startsWith("https://")) return "";
        int slash = url.indexOf('/', 8);
        if (slash < 0) return "/";
        String path = url.substring(slash);
        int q = path.indexOf('?');
        if (q >= 0) path = path.substring(0, q);
        int h = path.indexOf('#');
        if (h >= 0) path = path.substring(0, h);
        return path;
    }

    /** Samo Instagram i Metina prijava ostaju u aplikaciji. */
    static boolean allowed(String url) {
        if (url == null) return false;
        if (url.equals("about:blank") || url.startsWith("blob:https://www.instagram.com/")) return true;
        String host = host(url);
        // l.instagram.com i l.facebook.com samo preusmjeravaju na tudje stranice
        if (host.startsWith("l.")) return false;
        for (String ok : new String[] {"instagram.com", "facebook.com", "meta.com"}) {
            if (host.equals(ok) || host.endsWith("." + ok)) return true;
        }
        return false;
    }

    /**
     * Pravo odrediste vanjskog linka, za telefon. Instagram ga pakuje u l.instagram.com/?u=...
     * null ako nije obican http(s) link.
     */
    static String external(String url) {
        if (url == null) return null;
        String host = host(url);
        if (host.equals("l.instagram.com") || host.equals("l.facebook.com")) {
            int from = url.indexOf("?u=");
            if (from < 0) from = url.indexOf("&u=");
            if (from < 0) return null;
            int to = url.indexOf('&', from + 3);
            try {
                url = URLDecoder.decode(url.substring(from + 3, to < 0 ? url.length() : to), "UTF-8");
            } catch (IllegalArgumentException | UnsupportedEncodingException e) {
                return null;
            }
        }
        for (int i = 0; i < url.length(); i++) {
            char c = url.charAt(i);
            if (c <= ' ' || c == '\\' || c == 0x7f) return null;
        }
        return site(url).isEmpty() ? null : url;
    }

    /** Domena za prikaz. Slova nalik na latinicna pokazuju se kao xn--, da se vidi prevara. */
    static String site(String url) {
        String host = host(url.startsWith("http://") ? "https://" + url.substring(7) : url);
        try {
            return IDN.toASCII(host);
        } catch (IllegalArgumentException e) {
            return "";
        }
    }

    static boolean thread(String url) {
        return instagram(url) && path(url).startsWith("/direct/t/");
    }

    static boolean instagram(String url) {
        String host = host(url);
        return host.equals("instagram.com") || host.endsWith(".instagram.com");
    }

    static int of(String url) {
        if (!instagram(url)) return NONE;
        String p = path(url);
        if (p.startsWith("/direct")) return CHAT;
        if (p.startsWith("/reels")) return REELS;
        if (p.startsWith("/accounts/activity")) return FEED; // obavijesti
        for (String s : new String[] {"/accounts/", "/challenge", "/auth_platform", "/consent", "/two_factor"}) {
            if (p.startsWith(s)) return NONE;
        }
        return FEED;
    }

    /** Podstranica: otvoren razgovor, profil, objava... Udesno tada znaci "nazad". */
    static boolean sub(String url) {
        String p = path(url);
        int section = of(url);
        if (section == CHAT) return p.startsWith("/direct/t/") || p.startsWith("/direct/new")
                || p.startsWith("/direct/requests");
        return section == FEED && !p.equals("/");
    }

    /** Chat i prijava se uvlace od ivice, da okrugli ekran ne odsijece tekst. */
    static boolean inset(String url) {
        int section = of(url);
        return section == CHAT || section == NONE;
    }

    /**
     * @param right prst je isao udesno
     * @param roomLeft karusel pod prstom ima jos sadrzaja lijevo
     * @param roomRight ... odnosno desno
     */
    static int action(String url, boolean right, boolean roomLeft, boolean roomRight) {
        int section = of(url);
        if (section == NONE) return STAY;
        if (right ? roomLeft : roomRight) return STAY;
        if (right && sub(url)) return BACK;
        int next = section + (right ? -1 : 1);
        return next < CHAT || next > REELS ? STAY : OPEN;
    }

    static int target(String url, boolean right) {
        return of(url) + (right ? -1 : 1);
    }

    static boolean horizontal(float dx, float dy, float width, long ms) {
        return ms < 900 && Math.abs(dx) > width * 0.22f && Math.abs(dx) > Math.abs(dy) * 1.7f;
    }

    /** Lista poruka: tu stoji i traka sa obavijestima, profilom i menijem. */
    static boolean inbox(String url) {
        return of(url) == CHAT && !sub(url);
    }

    /** Putanja profila koju javi stranica, npr. "/basa.gtm/". */
    static boolean profile(String path) {
        return path.matches("/[A-Za-z0-9._]{1,30}/");
    }

    /** "v1.0.12" -> 12, -1 ako nije nas format. */
    static int build(String tag) {
        if (tag == null) return -1;
        int dot = tag.lastIndexOf('.');
        try {
            return Integer.parseInt(tag.substring(dot + 1).trim());
        } catch (NumberFormatException e) {
            return -1;
        }
    }
}
