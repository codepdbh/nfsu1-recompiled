package com.nfsu1.androidevolved;

public final class AppLanguageTest {
    private static void expect(String expected, String saved, String device) {
        String actual = AppLanguage.resolve(saved, device);
        if (!expected.equals(actual)) throw new AssertionError(expected + " != " + actual);
    }

    public static void main(String[] args) {
        expect("de", null, "de");
        expect("es", null, "es");
        expect("en", null, "fr");
        expect("de", "de", "es");
        expect("en", "en", "de");
        expect("es", "es", "de");
        expect("de", "German", "de");
        expect("en", "", "it");
    }
}
