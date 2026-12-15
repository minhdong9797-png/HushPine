/*
 * Copyright 2026 HushPine contributors
 * https://github.com/SysAdminDoc/HushPine
 *
 * Built on icysymmetra/tiktok-patches-for-morphe (GPL-3.0).
 */
package app.morphe.extension.pinedrama.captions;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import app.morphe.extension.pinedrama.settings.Settings;
import app.morphe.extension.shared.Utils;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Issue #8: original voices with Vietnamese subtitles. The player gets PineDrama's own file in
 * place of the copy dubbed into Vietnamese, only when a Vietnamese caption track came with it.
 */
@RunWith(RobolectricTestRunner.class)
@Config(manifest = Config.NONE, sdk = 28)
public class VietnameseOriginalAudioTest {
    public static final class Address {
        private final String uri;
        private final List<String> urlList;
        Address(String uri, String... urls) { this.uri = uri; this.urlList = List.of(urls); }
        public String getUri() { return uri; }
        public List<String> getUrlList() { return urlList; }
        public String getUrlKey() { return null; }
        public String getFileHash() { return "hash-" + uri; }
        public int getWidth() { return 540; }
        public int getHeight() { return 960; }
        public long getSize() { return 1234L; }
    }

    public static final class Gear {
        public final Address playAddr;
        Gear(Address address) { playAddr = address; }
    }

    public static final class Caption {
        public Integer subId;
        public String languageCode;
        public String url;
        public boolean isOriginalCaption;
        Caption(int id, String code, String url, boolean original) {
            subId = id; languageCode = code; this.url = url; isOriginalCaption = original;
        }
    }

    public static final class CaptionModel {
        public List<Caption> captionList = new ArrayList<>();
        public List<String> duplicateLanguages;
    }

    public static final class Video {
        final List<Gear> gears = new ArrayList<>();
        public Address downloadNoWatermarkAddr;
        public Address downloadAddr;
        public CaptionModel captionModel = new CaptionModel();
        boolean dash;
        public List<Gear> getRawBitRate() { return gears; }
        public Address getPlayAddr() { return gears.isEmpty() ? null : gears.get(0).playAddr; }
        public boolean hasDashBitrate() { return dash; }
    }

    public static final class TtsInfos { public String languageCode; }

    public static final class Audio {
        public List<?> TtsInfos;
        public List<?> getTtsInfos() { return TtsInfos; }
    }

    public static final class Aweme {
        final Video video;
        Audio audio;
        Aweme(Video video) { this.video = video; }
        public String getAid() { return "7100"; }
        public Video getVideo() { return video; }
        public Audio getAudio() { return (Audio) OriginalSound.audio(this, audio); }
    }

    /** The player's file address, with the setters PineDrama's converter calls. */
    public static class PlayerAddress {
        String uri, urlKey, fileHash, sourceId, format;
        List<?> urlList, bitRate;
        int width, height;
        long size;
        double duration;
        public PlayerAddress() {}
        public void setUri(String value) { uri = value; }
        public void setUrlKey(String value) { urlKey = value; }
        public void setUrlList(List<String> value) { urlList = value; }
        public void setFileHash(String value) { fileHash = value; }
        public void setWidth(int value) { width = value; }
        public void setHeight(int value) { height = value; }
        public void setSize(long value) { size = value; }
        public void setSourceId(String value) { sourceId = value; }
        public String getSourceId() { return sourceId; }
        public void setDuration(double value) { duration = value; }
        public double getDuration() { return duration; }
        public void setFormat(String value) { format = value; }
        public void setBitRate(List<?> value) { bitRate = value; }
    }

    /** The player's video as it was before a build dropped one of its setters. */
    public static class PlayerWithoutAudioRates {
        PlayerAddress playAddr = new PlayerAddress();
        PlayerAddress h264;
        PlayerAddress bytevc1 = new PlayerAddress();
        List<?> bitRate = List.of("dubbed gear");
        Object model = "model", modelMap = Map.of("a", "b");
        String modelStr = "dubbed model", format = "dash";
        public PlayerWithoutAudioRates() {
            playAddr.uri = "dubbed";
            playAddr.sourceId = "7100";
            playAddr.duration = 93.5;
        }
        public PlayerAddress getPlayAddr() { return playAddr; }
        public void setPlayAddr(PlayerAddress value) { playAddr = value; }
        public void setPlayAddrH264(PlayerAddress value) { h264 = value; }
        public void setPlayAddrBytevc1(PlayerAddress value) { bytevc1 = value; }
        public void setBitRate(List<?> value) { bitRate = value; }
        public void setVideoModelStr(String value) { modelStr = value; }
        public void setVideoModelMap(Map<String, String> value) { modelMap = value; }
        public void setVideoModel(Object value) { model = value; }
        public void setFormat(String value) { format = value; }
    }

    public static class Player extends PlayerWithoutAudioRates {
        List<?> audioRates = List.of("dubbed audio");
        public Player() {}
        public void setAudioBitRate(List<?> value) { audioRates = value; }
    }

    enum Choice { NOT_OVERWRITTEN, OVERRIDE_TO_ORIGINAL }

    private static Caption vietnamese(boolean original) {
        return new Caption(31, "vie-VN", "https://example.com/vi.vtt", original);
    }

    /** A copy dubbed into Vietnamese, as the server sends it to a Vietnamese app. */
    private static Video dubbedCopy(Caption... captions) {
        Video video = new Video();
        video.gears.add(new Gear(new Address("dubbed", "https://example.com/dubbed")));
        video.downloadNoWatermarkAddr = new Address("source", "https://example.com/clean");
        video.captionModel.captionList.addAll(List.of(captions));
        return video;
    }

    @Before
    public void setUp() {
        Utils.setContext(RuntimeEnvironment.getApplication());
        reset();
        Settings.VIETNAMESE_ORIGINAL_AUDIO.save(true);
    }

    @After
    public void reset() {
        Settings.VIETNAMESE_ORIGINAL_AUDIO.resetToDefault();
        Settings.FORCE_ORIGINAL_DUB.resetToDefault();
        Settings.ORIGINAL_SOUND_TRACK.resetToDefault();
        Settings.FORCE_ORIGINAL_SUBTITLE.resetToDefault();
        Settings.SUBTITLE_PRIORITY.resetToDefault();
        TrackPreference.captionSwitch(true);
        TrackPreference.forgetDubs();
        OriginalSound.forget();
        VietnameseOriginalAudio.forget();
    }

    private static void assertUntouched(Player player) {
        assertEquals("dubbed", player.playAddr.uri);
        assertEquals(List.of("dubbed gear"), player.bitRate);
        assertEquals(List.of("dubbed audio"), player.audioRates);
        assertEquals("dubbed model", player.modelStr);
    }

    @Test
    public void theOriginalFileBecomesTheOnlyThingToPlay() {
        Player player = new Player();
        PlayerAddress before = player.playAddr;
        VietnameseOriginalAudio.playOriginal(dubbedCopy(vietnamese(false)), player);

        assertNotSame(before, player.playAddr);
        assertEquals("source", player.playAddr.uri);
        assertEquals("a key of its own, so the copy's cached bytes aren't reused", "source", player.playAddr.urlKey);
        assertEquals(List.of("https://example.com/clean"), player.playAddr.urlList);
        assertEquals("hash-source", player.playAddr.fileHash);
        assertEquals("7100", player.playAddr.sourceId);
        assertEquals(93.5, player.playAddr.duration, 0);
        assertEquals(1234L, player.playAddr.size);
        assertSame(player.playAddr, player.h264);
        assertNull(player.bytevc1);
        assertTrue("no second stream beside it", player.bitRate.isEmpty() && player.audioRates.isEmpty());
        assertNull(player.modelStr);
        assertNull(player.modelMap);
        assertNull(player.model);
        assertEquals("mp4", player.format);
    }

    @Test
    public void aSplitTrackCopyIsReplacedWhole() {
        Video video = dubbedCopy(vietnamese(false));
        video.dash = true;
        Player player = new Player();
        VietnameseOriginalAudio.playOriginal(video, player);
        assertEquals("source", player.playAddr.uri);
        assertTrue(player.bitRate.isEmpty() && player.audioRates.isEmpty());
    }

    @Test
    public void aCopyWithOnlyDrawnSubtitlesStaysAsSent() {
        Video other = dubbedCopy(new Caption(7, "eng-US", "https://example.com/en.vtt", true));
        Video noFile = dubbedCopy(new Caption(8, "vi", null, false));
        for (Video video : List.of(dubbedCopy(), other, noFile)) {
            Player player = new Player();
            VietnameseOriginalAudio.playOriginal(video, player);
            assertUntouched(player);
            assertFalse(VietnameseOriginalAudio.swaps(new Aweme(video)));
            assertFalse(VietnameseOriginalAudio.showsCaption(new Aweme(video)));
            assertEquals(-1, TrackPreference.overlaySubtitle(new Aweme(video), -1, Choice.NOT_OVERWRITTEN));
        }
    }

    @Test
    public void nothingChangesWhileItsOffOrTheFileIsAlreadyTheOriginal() {
        Video same = dubbedCopy(vietnamese(false));
        same.downloadNoWatermarkAddr = new Address("dubbed", "https://example.com/clean");
        Player player = new Player();
        VietnameseOriginalAudio.playOriginal(same, player);
        assertUntouched(player);

        Settings.VIETNAMESE_ORIGINAL_AUDIO.save(false);
        VietnameseOriginalAudio.playOriginal(dubbedCopy(vietnamese(false)), player);
        assertUntouched(player);
        Aweme aweme = new Aweme(dubbedCopy(vietnamese(false)));
        assertEquals("vi", TrackPreference.dubTarget(aweme, "vi"));
        assertEquals(-1, TrackPreference.overlaySubtitle(aweme, -1, Choice.NOT_OVERWRITTEN));
        assertFalse(TrackPreference.captionsOn(aweme, false));
    }

    /** A build that renamed a setter must play the server's copy, not half of each. */
    @Test
    public void aMissingSetterLeavesTheCopyWhole() {
        PlayerWithoutAudioRates player = new PlayerWithoutAudioRates();
        VietnameseOriginalAudio.playOriginal(dubbedCopy(vietnamese(false)), player);
        assertEquals("dubbed", player.playAddr.uri);
        assertEquals(List.of("dubbed gear"), player.bitRate);
        assertEquals("dubbed model", player.modelStr);
        VietnameseOriginalAudio.playOriginal(dubbedCopy(vietnamese(false)), null);
        VietnameseOriginalAudio.playOriginal(null, player);
    }

    @Test
    public void theVietnameseTrackShowsAtEveryStep() {
        Caption chinese = new Caption(12, "zho-CN", "https://example.com/zh.vtt", true);
        Aweme aweme = new Aweme(dubbedCopy(chinese, vietnamese(false)));
        // The copy's picture has the subtitles drawn in. The original's doesn't.
        aweme.video.captionModel.duplicateLanguages = List.of("vi");
        Settings.SUBTITLE_PRIORITY.save("en");
        Settings.FORCE_ORIGINAL_SUBTITLE.save(true);

        assertEquals(31, TrackPreference.subtitleId(aweme, aweme.video.captionModel, -1, Choice.NOT_OVERWRITTEN));
        assertEquals(31, TrackPreference.overlaySubtitle(aweme, 12, Choice.NOT_OVERWRITTEN));
        assertTrue(TrackPreference.captionsOn(aweme, false));
        assertFalse(TrackPreference.staleSubtitle(aweme, 31, true));
        assertFalse(TrackPreference.originalStaysShown(aweme));
        assertEquals("a choice made on the video wins", 12,
            TrackPreference.overlaySubtitle(aweme, 12, Choice.OVERRIDE_TO_ORIGINAL));
        TrackPreference.captionSwitch(false);
        assertFalse("so does turning captions off", TrackPreference.captionsOn(aweme, false));
    }

    /** PineDrama can mark the caption it generated in the app's language as the original one. */
    @Test
    public void aVietnameseTrackMarkedOriginalCounts() {
        Aweme aweme = new Aweme(dubbedCopy(vietnamese(true)));
        assertEquals(31, TrackPreference.overlaySubtitle(aweme, -1, Choice.NOT_OVERWRITTEN));
        assertTrue(TrackPreference.originalStaysShown(aweme));
    }

    @Test
    public void aPictureThatKeepsItsOwnVietnameseTextGetsNoSecondSet() {
        Video video = dubbedCopy(vietnamese(false));
        video.downloadNoWatermarkAddr = null;
        video.captionModel.duplicateLanguages = List.of("vi");
        Aweme aweme = new Aweme(video);
        assertFalse(VietnameseOriginalAudio.showsCaption(aweme));
        assertEquals(-1, TrackPreference.overlaySubtitle(aweme, -1, Choice.NOT_OVERWRITTEN));
    }

    @Test
    public void noDubIsPickedAndNoSecondCopyIsStreamed() {
        Aweme aweme = new Aweme(dubbedCopy(vietnamese(false)));
        TtsInfos dub = new TtsInfos();
        dub.languageCode = "vi";
        aweme.audio = new Audio();
        aweme.audio.TtsInfos = List.of(dub);
        Settings.FORCE_ORIGINAL_DUB.save(true);
        Settings.ORIGINAL_SOUND_TRACK.save(true);

        assertSame("the server's audio as it came", aweme.audio, aweme.getAudio());
        Settings.FORCE_ORIGINAL_DUB.save(false);
        assertEquals("", TrackPreference.dubTarget(aweme, "vi"));
        assertFalse(TrackPreference.dubForced(aweme));
        assertNull(TrackPreference.dubLanguage(aweme, "vi", Choice.NOT_OVERWRITTEN));
        assertTrue(TrackPreference.dubLabelOff(aweme, Choice.NOT_OVERWRITTEN));
    }
}
