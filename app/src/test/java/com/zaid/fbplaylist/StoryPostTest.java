package com.zaid.fbplaylist;

import static org.junit.Assert.*;

import org.junit.Test;

public class StoryPostTest {
    private static final String SID = "122103798057186614";
    private static String page(String... jsons) {
        StringBuilder b = new StringBuilder("<html><head>");
        for (String j : jsons) b.append("<script type=\"application/json\" data-sjs>").append(j).append("</script>");
        return b.append("</head><body></body></html>").toString();
    }
    private static String post(String postId, String videoId) {
        return "{\"require\":[{\"node\":{\"post_id\":\"" + postId + "\",\"attachments\":[{\"media\":{\"__typename\":\"Video\",\"id\":\"" + videoId + "\"}}]}}]}";
    }

    @Test public void findsVideoOfThePost() {
        StoryPost.Outcome o = StoryPost.find(page(post(SID, "2305231253288031")), SID);
        assertEquals("2305231253288031", o.videoId);
    }

    @Test public void postIdMayBeNumberOrIdKey() {
        String j = "{\"story\":{\"id\":" + SID + ",\"attachments\":[{\"media\":{\"__typename\":\"Video\",\"id\":\"555555555\"}}]}}";
        assertEquals("555555555", StoryPost.find(page(j), SID).videoId);
    }

    @Test public void ignoresVideosOfOtherPosts() {
        String j = post("999999999999", "111111111") ;
        StoryPost.Outcome o = StoryPost.find(page(j), SID);
        assertNull(o.videoId);
        assertTrue(o.diag.contains("ids=1") && o.diag.contains("match=0"));
    }

    @Test public void recommendedVideoNextToThePostIsRejected() {
        String mine = post(SID, "222222222");
        String rec = post("888888888888", "333333333");
        assertEquals("222222222", StoryPost.find(page(mine, rec), SID).videoId);
        assertNull(StoryPost.find(page(rec), SID).videoId);
    }

    @Test public void videoOutsideAttachmentsIsIgnored() {
        String j = "{\"post_id\":\"" + SID + "\",\"related\":[{\"media\":{\"__typename\":\"Video\",\"id\":\"444444444\"}}]}";
        assertNull(StoryPost.find(page(j + "\"attachments\""), SID).videoId);
        assertNull(StoryPost.find(page("{\"post_id\":\"" + SID + "\",\"attachments\":[],\"x\":{\"media\":{\"__typename\":\"Video\",\"id\":\"444444444\"}}}"), SID).videoId);
    }

    @Test public void notAVideoTypeIsIgnored() {
        String j = "{\"post_id\":\"" + SID + "\",\"attachments\":[{\"media\":{\"__typename\":\"Photo\",\"id\":\"666666666\"}}]}";
        assertNull(StoryPost.find(page(j), SID).videoId);
    }

    @Test public void twoDifferentVideosInThePostIsAmbiguous() {
        String j = "{\"post_id\":\"" + SID + "\",\"attachments\":[{\"media\":{\"__typename\":\"Video\",\"id\":\"777777777\"}},{\"media\":{\"__typename\":\"Video\",\"id\":\"888888888\"}}]}";
        StoryPost.Outcome o = StoryPost.find(page(j), SID);
        assertNull(o.videoId);
        assertTrue(o.diag.contains("match=2"));
    }

    @Test public void sameVideoRepeatedIsNotAmbiguous() {
        String a = post(SID, "123123123"), b = post(SID, "123123123");
        assertEquals("123123123", StoryPost.find(page(a, b), SID).videoId);
    }

    @Test public void missingNodeFails() {
        assertNull(StoryPost.find(page("{\"hello\":1}"), SID).videoId);
        assertNull(StoryPost.find("<html></html>", SID).videoId);
        assertNull(StoryPost.find(null, SID).videoId);
        assertNull(StoryPost.find(page(post(SID, "2305231253288031")), null).videoId);
    }

    @Test public void escapedJsonInsideStringIsRead() {
        String inner = post(SID, "909090909");
        String asString = "\"" + inner.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
        assertEquals("909090909", StoryPost.find(page(asString), SID).videoId);
        String nested = "{\"payload\":" + asString + "}";
        assertEquals("909090909", StoryPost.find(page(nested), SID).videoId);
    }

    @Test public void storyIdIsNeverUsedAsVideoId() {
        String j = "{\"post_id\":\"" + SID + "\",\"attachments\":[{\"media\":{\"__typename\":\"Video\",\"id\":\"" + SID + "\"}}]}";
        assertNull(StoryPost.find(page(j), SID).videoId);
        assertNull(StoryPost.find(page("{\"story_fbid\":\"" + SID + "\"}"), SID).videoId);
    }

    @Test public void diagnosticsHoldOnlyCounts() {
        String secret = "tokenABCDEF123456";
        String j = "{\"post_id\":\"" + SID + "\",\"token\":\"" + secret + "\",\"attachments\":[{\"media\":{\"__typename\":\"Video\",\"id\":\"111222333\"},\"title\":\"private title\"}],\"x\":\"a@b.c\"}";
        StoryPost.Outcome ok = StoryPost.find(page(j), SID);
        StoryPost.Outcome bad = StoryPost.find(page(j), "999999999999");
        for (String d : new String[]{ok.diag, bad.diag}) {
            assertTrue(d.matches("blocks=\\d+ att=\\d+ vid=\\d+ ids=\\d+ post=\\d+ match=\\d+"));
            assertFalse(d.contains(secret) || d.contains("private") || d.contains("111222333") || d.contains(SID));
        }
    }

    @Test public void idsOfStoryAddress() {
        String[] r = StoryPost.idsOf("https://www.facebook.com/story.php?story_fbid=" + SID + "&id=61585598435912&rdid=abc");
        assertArrayEquals(new String[]{SID, "61585598435912"}, r);
        assertNull(StoryPost.idsOf("https://example.com/story.php?story_fbid=" + SID));
        assertNull(StoryPost.idsOf("https://www.facebook.com/story.php?story_fbid=abc"));
        assertNull(StoryPost.idsOf("https://www.facebook.com/login/?next=x"));
        assertNull(StoryPost.idsOf("https://www.facebook.com/61585598435912/videos/1434272458319159/"));
        assertArrayEquals(new String[]{SID, null}, StoryPost.idsOf("https://m.facebook.com/story.php?story_fbid=" + SID));
    }

    @Test public void foundVideoGetsAPlayableCanonicalAddress() {
        String c = StoryPost.canonicalFor("61585598435912", "2305231253288031");
        assertEquals("https://www.facebook.com/61585598435912/videos/2305231253288031/", c);
        assertEquals(c, PlaylistStore.canonical(c));
        assertEquals("https://www.facebook.com/watch/?v=5555555555", PlaylistStore.canonical(StoryPost.canonicalFor(null, "5555555555")));
    }
}
