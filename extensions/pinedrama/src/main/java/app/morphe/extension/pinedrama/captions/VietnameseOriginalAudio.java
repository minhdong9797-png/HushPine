/*
 * Copyright 2026 HushPine contributors
 * https://github.com/SysAdminDoc/HushPine
 *
 * Built on icysymmetra/tiktok-patches-for-morphe (GPL-3.0).
 */
package app.morphe.extension.pinedrama.captions;

import app.morphe.extension.pinedrama.blockauthor.Reflect;
import app.morphe.extension.pinedrama.download.VideoDownloads;
import app.morphe.extension.pinedrama.feedfilter.CaptionLanguageFilter;
import app.morphe.extension.pinedrama.settings.Settings;
import app.morphe.extension.shared.Logger;
import app.morphe.extension.shared.diagnostics.HookStatus;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Original voices with Vietnamese subtitles, from one stream (#8).
 *
 * <p>With PineDrama in Vietnamese the server answers many dramas with a copy made for that
 * language: the dub is mixed into its sound and the subtitles are drawn into its picture. The same
 * answer also carries PineDrama's download file, which has the original sound, and often a separate
 * Vietnamese caption track. When it has all of that, the player gets the download file in place of
 * the copy and PineDrama's own caption overlay shows the Vietnamese track over it.
 *
 * <p>The player opens one file, as it does for any plain video. That is the difference from
 * {@link OriginalSound}, which streams a second whole file beside the picture and stuttered.
 *
 * <p>A copy whose only Vietnamese subtitles are the ones in its picture is left as the server sent
 * it, because the original file would play with no Vietnamese subtitles at all.
 */
public final class VietnameseOriginalAudio {
    static final String FAMILY = "vietnamese original audio";
    /** The caption language, as a primary tag. */
    static final String LANGUAGE = "vi";
    private static final int REMEMBERED = 64;

    /** What the server sent for a video, as far as this patch is concerned. */
    enum Plan {
        /** The video already plays PineDrama's own file, or has none to compare with. */
        OWN_FILE,
        /** A copy made for the app's language, with a Vietnamese caption track to show instead. */
        SWAP,
        /** Such a copy, with Vietnamese subtitles in its picture only. */
        NO_CAPTION
    }

    /** Plans already logged, by the played file, so preloads don't repeat the line. */
    private static final Map<String, Boolean> LOGGED = Collections.synchronizedMap(
        new LinkedHashMap<String, Boolean>() {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, Boolean> eldest) {
                return size() > REMEMBERED;
            }
        });

    private VietnameseOriginalAudio() {}

    public static boolean on() {
        return Settings.VIETNAMESE_ORIGINAL_AUDIO.get();
    }

    static Plan plan(Object video) {
        if (video == null) return Plan.OWN_FILE;
        if (VideoDownloads.originalAddress(video, OriginalSound.played(video)) == null) return Plan.OWN_FILE;
        return hasCaption(video) ? Plan.SWAP : Plan.NO_CAPTION;
    }

    /** Whether this video plays from the original file in place of the copy the server picked. */
    static boolean swaps(Object aweme) {
        return on() && plan(Reflect.property(aweme, "getVideo", "video")) == Plan.SWAP;
    }

    /**
     * Whether the Vietnamese caption track is the one to show. Not over a picture that keeps its
     * own Vietnamese subtitles, where they'd be there twice.
     */
    static boolean showsCaption(Object aweme) {
        if (!on()) return false;
        Object video = Reflect.property(aweme, "getVideo", "video");
        if (!hasCaption(video)) return false;
        return plan(video) == Plan.SWAP || !drawnIn(video);
    }

    /** Whether the server sent a Vietnamese caption track the player can fetch. */
    static boolean hasCaption(Object video) {
        Object model = Reflect.property(video, "getCaptionModel", "captionModel");
        Object list = Reflect.readField(model, "captionList");
        if (!(list instanceof List<?>)) return false;
        for (Object caption : (List<?>) list) {
            if (!LANGUAGE.equals(CaptionLanguageFilter.primary(
                    Reflect.string(caption, "getLanguageCode", "languageCode")))) continue;
            if (!(Reflect.readField(caption, "subId") instanceof Integer)) continue;
            if (Reflect.string(caption, "getUrl", "url") != null) return true;
            Object mirrors = Reflect.readField(caption, "urlList");
            if (mirrors instanceof List<?> && !((List<?>) mirrors).isEmpty()) return true;
        }
        return false;
    }

    /** Whether the server says the picture has Vietnamese text drawn into it. */
    private static boolean drawnIn(Object video) {
        Object model = Reflect.property(video, "getCaptionModel", "captionModel");
        Object list = Reflect.readField(model, "duplicateLanguages");
        if (!(list instanceof List<?>)) return false;
        for (Object code : (List<?>) list) {
            if (code instanceof String && LANGUAGE.equals(CaptionLanguageFilter.primary((String) code))) return true;
        }
        return false;
    }

    /**
     * The player's copy of a video has just been built from the feed's, for playback or preload.
     * Points it at the original file when {@link #plan} says so. Never throws into the player.
     */
    public static void playOriginal(Object video, Object player) {
        HookStatus.bound(FAMILY, "player video");
        if (player == null || video == null || !on()) return;
        try {
            Plan plan = plan(video);
            if (plan == Plan.OWN_FILE) return;
            Object played = OriginalSound.played(video);
            String own = Reflect.string(played, "getUri", "uri");
            String result;
            if (plan == Plan.NO_CAPTION) {
                result = "stays, the server sent no Vietnamese caption track";
            } else {
                Object original = VideoDownloads.originalAddress(video, played);
                result = swap(player, original)
                    ? "gives way to " + Reflect.string(original, "getUri", "uri")
                    : "stays, the player's copy can't take another file";
            }
            if (LOGGED.put(own + '/' + result, Boolean.TRUE) == null) {
                Logger.printDebug(() -> "Vietnamese original audio: " + own + ' ' + result
                    + ", dash=" + Reflect.invoke(video, "hasDashBitrate"));
            }
        } catch (RuntimeException | LinkageError error) {
            Logger.printException(() -> "Vietnamese original audio could not change a video", error);
        }
    }

    /**
     * Makes {@code original} the only file the player's copy names. Every setter is found before
     * any is called, so a build that renamed one plays the server's copy whole rather than a mix.
     */
    private static boolean swap(Object player, Object original) {
        Object address = playerAddress(Reflect.invoke(player, "getPlayAddr"), original);
        if (address == null) return false;
        // The renditions, the separate audio files and the video models all belong to the copy.
        // The addresses come last, after anything the other setters derive from the old ones.
        String[] names = {"setBitRate", "setAudioBitRate", "setVideoModelStr", "setVideoModelMap",
            "setVideoModel", "setFormat", "setPlayAddrBytevc1", "setPlayAddrH264", "setPlayAddr"};
        Object[] values = {new ArrayList<>(), new ArrayList<>(), null, null, null, "mp4", null, address, address};
        Method[] setters = new Method[names.length];
        for (int i = 0; i < names.length; i++) {
            setters[i] = setter(player.getClass(), names[i], values[i]);
            if (setters[i] == null) {
                HookStatus.missingMember(FAMILY, "method", player.getClass().getName(), names[i]);
                return false;
            }
        }
        for (int i = 0; i < setters.length; i++) {
            if (!call(setters[i], player, values[i])) return false;
        }
        return true;
    }

    /**
     * The player's address for the original file: a new one of the same kind as {@code template},
     * filled the way PineDrama fills its own. Null when it can't name the file.
     */
    static Object playerAddress(Object template, Object original) {
        if (template == null) return null;
        Object address;
        try {
            address = template.getClass().getConstructor().newInstance();
        } catch (ReflectiveOperationException exception) {
            return null;
        }
        String uri = Reflect.string(original, "getUri", "uri");
        String key = Reflect.string(original, "getUrlKey", "urlKey");
        Object[][] fields = {
            {"setUri", uri},
            {"setUrlKey", key == null || key.isEmpty() ? uri : key},
            {"setUrlList", new ArrayList<>(VideoDownloads.urls(original))},
            {"setFileHash", Reflect.invoke(original, "getFileHash")},
            {"setWidth", Reflect.invoke(original, "getWidth")},
            {"setHeight", Reflect.invoke(original, "getHeight")},
            {"setSize", Reflect.invoke(original, "getSize")},
            {"setSourceId", Reflect.invoke(template, "getSourceId")},
            {"setDuration", Reflect.invoke(template, "getDuration")},
            {"setFormat", "mp4"},
            {"setBitRate", new ArrayList<>()},
        };
        for (Object[] field : fields) {
            String name = (String) field[0];
            boolean set = call(setter(address.getClass(), name, field[1]), address, field[1]);
            if (!set && ("setUri".equals(name) || "setUrlList".equals(name))) return null;
        }
        return address;
    }

    /** A public one-argument method of that name taking {@code value}, or null. */
    private static Method setter(Class<?> type, String name, Object value) {
        for (Method method : type.getMethods()) {
            if (!method.getName().equals(name) || method.getParameterTypes().length != 1) continue;
            Class<?> parameter = method.getParameterTypes()[0];
            if (value == null ? !parameter.isPrimitive() : boxed(parameter).isInstance(value)) return method;
        }
        return null;
    }

    private static boolean call(Method setter, Object target, Object value) {
        if (setter == null) return false;
        try {
            setter.invoke(target, value);
            return true;
        } catch (ReflectiveOperationException | RuntimeException exception) {
            return false;
        }
    }

    private static Class<?> boxed(Class<?> type) {
        if (type == int.class) return Integer.class;
        if (type == long.class) return Long.class;
        if (type == double.class) return Double.class;
        if (type == float.class) return Float.class;
        if (type == boolean.class) return Boolean.class;
        return type;
    }

    /** Forgets the logged plans, for tests. */
    static void forget() {
        LOGGED.clear();
    }
}
