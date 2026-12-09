package com.newsradar.app.util;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;

/** Everything the app remembers: the user's choices and the ids of stories already notified. */
public class Prefs {

    /** Stories with a score at or above this value trigger a notification. */
    public static final int NOTIFY_MIN = 10;

    /** 10.0.2.2 is how the Android emulator reaches the computer it runs on. */
    public static final String DEFAULT_SERVER = "http://10.0.2.2:8000/";

    public static final String[] LANGS = {"en", "fr", "ar"};
    public static final String[] COUNTRIES = {"US", "GB", "FR", "TN", "DZ", "MA", "EG", "SA", "AE", "CA"};
    /** Must match the topic keys of the backend. */
    public static final String[] TOPICS = {
            "economy", "energy", "technology", "business", "crypto",
            "science", "health", "sports", "entertainment", "world"};

    private static final String FILE = "newsradar";
    private static final String K_TOPICS = "topics";
    private static final String K_LANG = "lang";
    private static final String K_COUNTRY = "country";
    private static final String K_SERVER = "server";
    private static final String K_SEEN = "seen";
    private static final int MAX_SEEN = 200;

    private final SharedPreferences sp;

    public Prefs(Context context) {
        sp = context.getApplicationContext().getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    // ----- language -----
    public String getLang() {
        String device = Locale.getDefault().getLanguage();
        String value = sp.getString(K_LANG, contains(LANGS, device) ? device : "en");
        return contains(LANGS, value) ? value : "en";
    }

    public void setLang(String lang) {
        sp.edit().putString(K_LANG, lang).apply();
    }

    // ----- country (decides which Google News edition is used) -----
    public String getCountry() {
        String device = Locale.getDefault().getCountry();
        String value = sp.getString(K_COUNTRY, contains(COUNTRIES, device) ? device : "US");
        return contains(COUNTRIES, value) ? value : "US";
    }

    public void setCountry(String country) {
        sp.edit().putString(K_COUNTRY, country).apply();
    }

    // ----- topics -----
    public List<String> getTopics() {
        String csv = sp.getString(K_TOPICS, "economy,energy");
        List<String> out = new ArrayList<>();
        for (String t : csv.split(",")) {
            t = t.trim();
            if (contains(TOPICS, t) && !out.contains(t)) {
                out.add(t);
            }
        }
        return out;
    }

    public String getTopicsCsv() {
        return TextUtils.join(",", getTopics());
    }

    public void setTopics(List<String> topics) {
        sp.edit().putString(K_TOPICS, TextUtils.join(",", topics)).apply();
    }

    // ----- server address -----
    public String getServerUrl() {
        return normalizeUrl(sp.getString(K_SERVER, DEFAULT_SERVER));
    }

    public void setServerUrl(String url) {
        sp.edit().putString(K_SERVER, normalizeUrl(url)).apply();
    }

    public static String normalizeUrl(String raw) {
        String u = raw == null ? "" : raw.trim();
        if (u.isEmpty()) {
            return DEFAULT_SERVER;
        }
        if (!u.startsWith("http://") && !u.startsWith("https://")) {
            u = "http://" + u;
        }
        if (!u.endsWith("/")) {
            u = u + "/";
        }
        return u;
    }

    // ----- stories already notified (so the user is never notified twice) -----
    public LinkedHashSet<String> getNotified() {
        LinkedHashSet<String> out = new LinkedHashSet<>();
        String csv = sp.getString(K_SEEN, "");
        if (!csv.isEmpty()) {
            out.addAll(Arrays.asList(csv.split(",")));
        }
        return out;
    }

    public void setNotified(LinkedHashSet<String> seen) {
        int skip = Math.max(0, seen.size() - MAX_SEEN);
        List<String> keep = new ArrayList<>();
        int i = 0;
        for (String s : seen) {
            if (i++ >= skip) {
                keep.add(s);
            }
        }
        sp.edit().putString(K_SEEN, TextUtils.join(",", keep)).apply();
    }

    private static boolean contains(String[] values, String wanted) {
        for (String v : values) {
            if (v.equals(wanted)) {
                return true;
            }
        }
        return false;
    }
}
