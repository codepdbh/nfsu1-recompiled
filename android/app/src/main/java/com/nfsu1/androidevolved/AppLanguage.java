package com.nfsu1.androidevolved;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.content.res.Resources;

import java.util.Locale;

/** Android UI language only; the original game's LANGUAGES files are independent. */
final class AppLanguage {
    private static final String KEY = "language";

    private AppLanguage() {}

    private static SharedPreferences preferences(Context context) {
        return context.getSharedPreferences("nfsu1_ui", Context.MODE_PRIVATE);
    }

    private static boolean supported(String tag) {
        return "en".equals(tag) || "de".equals(tag) || "es".equals(tag);
    }

    static String resolve(String saved, String device) {
        if (supported(saved)) return saved;
        return supported(device) ? device : "en";
    }

    static String current(Context context) {
        return resolve(preferences(context).getString(KEY, null),
                Resources.getSystem().getConfiguration().getLocales().get(0).getLanguage());
    }

    static boolean save(Context context, String tag) {
        return supported(tag) && preferences(context).edit().putString(KEY, tag).commit();
    }

    static Context wrap(Context base) {
        Configuration override = new Configuration();
        override.setLocale(Locale.forLanguageTag(current(base)));
        return base.createConfigurationContext(override);
    }
}
