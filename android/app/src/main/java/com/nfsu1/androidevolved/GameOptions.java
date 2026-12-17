package com.nfsu1.androidevolved;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Launcher options. GameActivity reads them when the game process starts and hands them to the native
 * runtime before the guest boots; changing one takes effect on the next JUGAR.
 */
final class GameOptions {
    static final class Option {
        final String key, defaultValue;
        final int title;
        final String[] values;
        private final int[] labels;
        Option(String key, int title, String defaultValue, String[] values, int[] labels) {
            this.key = key; this.title = title; this.defaultValue = defaultValue; this.values = values; this.labels = labels;
        }
        String[] labels(Context context) {
            String[] localized = new String[labels.length];
            for (int i = 0; i < labels.length; i++) localized[i] = context.getString(labels[i]);
            return localized;
        }
        String label(Context context, String value) {
            for (int i = 0; i < values.length; i++)
                if (values[i].equals(value)) return context.getString(labels[i]);
            return value;
        }
    }

    static final String RESOLUTION = "resolution", FPS = "fps", WIDESCREEN = "widescreen", LATENCY = "latency",
            TEXTURES = "textures", MINIMAP = "minimap", LANGUAGE = "language", GAMEPAD = "gamepad", MODS = "mods";

    static final Option[] ALL = {
            new Option(RESOLUTION, R.string.option_resolution, "75",
                    new String[] {"100", "75", "50", "720"},
                    new int[] {R.string.option_resolution_native, R.string.option_resolution_balanced, R.string.option_resolution_performance, R.string.option_resolution_720p}),
            new Option(FPS, R.string.option_fps, "120",
                    new String[] {"30", "60", "90", "120", "0"},
                    new int[] {R.string.option_fps_30, R.string.option_fps_60, R.string.option_fps_90, R.string.option_fps_120, R.string.option_fps_unlimited}),
            new Option(WIDESCREEN, R.string.option_widescreen, "on",
                    new String[] {"on", "off"},
                    new int[] {R.string.option_widescreen_on, R.string.option_widescreen_off}),
            new Option(MINIMAP, R.string.option_minimap, "top",
                    new String[] {"top", "bottom"},
                    new int[] {R.string.option_minimap_top, R.string.option_minimap_bottom}),
            new Option(LATENCY, R.string.option_latency, "2",
                    new String[] {"2", "1"},
                    new int[] {R.string.option_latency_performance, R.string.option_latency_low}),
            new Option(TEXTURES, R.string.option_textures, "auto",
                    new String[] {"auto", "cpu"},
                    new int[] {R.string.option_textures_auto, R.string.option_textures_cpu}),
            // As keyboard: RT accelerates, LT brakes, A handbrake, B nitrous, the
            // layout players expect. The game's own joystick defaults put
            // accelerate/brake on B/A (issue #45).
            new Option(GAMEPAD, R.string.option_controller, "keys",
                    new String[] {"keys", "directinput"},
                    new int[] {R.string.option_controller_keys, R.string.option_controller_directinput}),
            new Option(MODS, R.string.option_mods, "on",
                    new String[] {"on", "off"},
                    new int[] {R.string.option_mods_on, R.string.option_mods_off}),
    };

    private static final String PREFS = "nfsu1_game";

    private GameOptions() {}

    static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static Option find(String key) {
        for (Option o : ALL) if (o.key.equals(key)) return o;
        throw new IllegalArgumentException(key);
    }

    static String get(Context context, String key) {
        Option o = find(key);
        String value = prefs(context).getString(key, o.defaultValue);
        for (String allowed : o.values) if (allowed.equals(value)) return value;
        return o.defaultValue;
    }

    static void set(Context context, String key, String value) {
        prefs(context).edit().putString(key, value).apply();
    }

    static final String ONLINE_SERVER = "online_server", DEFAULT_ONLINE_SERVER = "eahub.eu";

    /** EA Nation replacement server: the game's *.ea.com hosts resolve to this name or IPv4 address. */
    static String onlineServer(Context context) {
        String value = prefs(context).getString(ONLINE_SERVER, DEFAULT_ONLINE_SERVER);
        return validServer(value) ? value : DEFAULT_ONLINE_SERVER;
    }

    static boolean validServer(String value) {
        return value != null && value.length() <= 253 && value.matches("[A-Za-z0-9]([A-Za-z0-9-]*[A-Za-z0-9])?(\\.[A-Za-z0-9]([A-Za-z0-9-]*[A-Za-z0-9])?)*");
    }

    /** The game's language folder name (LANGUAGES/<file>.bin) chosen in the launcher. */
    static String language(Context context) {
        return prefs(context).getString(LANGUAGE, "Spanish");
    }

    /** Render size for the selected resolution on a display of width × height (landscape). */
    static int[] renderSize(Context context, int width, int height) {
        String value = get(context, RESOLUTION);
        if (value.equals("720")) return new int[] {1280, 720};
        float scale = Integer.parseInt(value) / 100f;
        return new int[] {Math.round(width * scale / 2f) * 2, Math.round(height * scale / 2f) * 2};
    }
}
