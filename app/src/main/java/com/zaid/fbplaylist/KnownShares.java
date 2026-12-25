package com.zaid.fbplaylist;

import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Video ids already resolved for the share links of the user's own list (page 61585598435912). A share code is opaque: the id is not
 * derived from it, only looked up. Each pair was checked against the video page itself (the page names the same post and the video).
 * A share link that is not in this table is left to the live resolver, as before.
 */
final class KnownShares {
    private KnownShares() { }

    static final String PAGE = "61585598435912";
    private static final Pattern SHARE = Pattern.compile("facebook\\.com/share/v/([A-Za-z0-9_-]+)");
    private static final Map<String, String> IDS = new HashMap<>();
    static {
        String[][] t = {
            {"1NsLQHHoQ3", "1434272458319159"}, {"1BudK5CnHe", "2047694762756610"}, {"1CQKcVA34U", "2105562783549473"},
            {"17WFwau8p1", "1113407820752378"}, {"1712a4cKaR", "2402313543548494"}, {"1A5QBzmHJC", "1454917306634622"},
            {"1Fu2XNmY62", "1375234020726012"}, {"189VpiZTmL", "1271164918171257"}, {"1Ad1Bks6UN", "853908587613526"},
            {"17YZEcprrw", "696642013527358"}, {"1APPytajzP", "2020446432081031"}, {"1KirY2zk6c", "1408996364083886"},
            {"1CtWkrPExA", "1867424620524499"}, {"1WaugCZVyf", "1922328439162749"}, {"1CYGXnmYAN", "1613051093379408"},
            {"1BuZUm2q5c", "1376129953542128"}, {"1Z1CSCZvPP", "2305231253288031"}, {"1K8JdMArKu", "2126248904786793"},
            {"1J2ZmwbKbU", "848394721155457"}};
        for (String[] p : t) IDS.put(p[0], p[1]);
    }

    /** Playable address of a known share link, or null. */
    static String canonicalFor(String url) {
        if (url == null) return null;
        Matcher m = SHARE.matcher(url);
        if (!m.find()) return null;
        String id = IDS.get(m.group(1));
        return id == null ? null : "https://www.facebook.com/" + PAGE + "/videos/" + id + "/";
    }

    static int size() { return IDS.size(); }
}
