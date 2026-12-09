package com.newsradar.app.util;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import com.newsradar.app.R;
import com.newsradar.app.model.NewsItem;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Small helpers shared by the screens and the notifications. */
public final class Ui {

    private static final Map<String, Integer> TOPIC_LABELS = new HashMap<>();
    private static final Map<String, Integer> MARKET_LABELS = new HashMap<>();

    static {
        TOPIC_LABELS.put("politics", R.string.topic_politics);
        TOPIC_LABELS.put("economy", R.string.topic_economy);
        TOPIC_LABELS.put("energy", R.string.topic_energy);
        TOPIC_LABELS.put("technology", R.string.topic_technology);
        TOPIC_LABELS.put("business", R.string.topic_business);
        TOPIC_LABELS.put("crypto", R.string.topic_crypto);
        TOPIC_LABELS.put("science", R.string.topic_science);
        TOPIC_LABELS.put("health", R.string.topic_health);
        TOPIC_LABELS.put("sports", R.string.topic_sports);
        TOPIC_LABELS.put("entertainment", R.string.topic_entertainment);
        TOPIC_LABELS.put("world", R.string.topic_world);

        MARKET_LABELS.put("oil", R.string.market_oil);
        MARKET_LABELS.put("gold", R.string.market_gold);
        MARKET_LABELS.put("stocks", R.string.market_stocks);
        MARKET_LABELS.put("currencies", R.string.market_currencies);
        MARKET_LABELS.put("crypto", R.string.market_crypto);
    }

    private Ui() {}

    public static String topicLabel(Context c, String key) {
        Integer id = TOPIC_LABELS.get(key);
        return id == null ? key : c.getString(id);
    }

    /** Color of an alert level: gray, yellow, orange or red. */
    public static int levelColor(Context c, String level) {
        int res;
        if ("critical".equals(level)) {
            res = R.color.level_critical;
        } else if ("high".equals(level)) {
            res = R.color.level_high;
        } else if ("watch".equals(level)) {
            res = R.color.level_watch;
        } else {
            res = R.color.level_none;
        }
        return ContextCompat.getColor(c, res);
    }

    /** String resource with the name of the level, or 0 when the story is below the alert levels. */
    public static int levelLabel(String level) {
        if ("critical".equals(level)) {
            return R.string.level_critical;
        } else if ("high".equals(level)) {
            return R.string.level_high;
        } else if ("watch".equals(level)) {
            return R.string.level_watch;
        }
        return 0;
    }

    /** Fills the rounded score badge, e.g. "12/15 · HIGH", tinted with the level color. */
    public static void styleBadge(Context c, TextView badge, NewsItem item) {
        int label = levelLabel(item.level);
        if (label == 0) {
            badge.setText(c.getString(R.string.badge_plain, item.score));
            badge.setTextColor(ContextCompat.getColor(c, R.color.text_primary));
        } else {
            badge.setText(c.getString(R.string.badge_level, item.score, c.getString(label)));
            badge.setTextColor(Color.BLACK);
        }
        badge.setBackgroundTintList(ColorStateList.valueOf(levelColor(c, item.level)));
    }

    /** "Oil · Gold" with a chart emoji in front, or an empty string. */
    public static String marketsText(Context c, List<String> markets) {
        if (markets == null || markets.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder("📈 ");
        boolean first = true;
        for (String m : markets) {
            Integer id = MARKET_LABELS.get(m);
            if (id == null) {
                continue;
            }
            if (!first) {
                sb.append(" · ");
            }
            sb.append(c.getString(id));
            first = false;
        }
        return first ? "" : sb.toString();
    }

    /** "5 min", "3 h", "2 d" from the RSS date, or an empty string if it cannot be read. */
    public static String timeAgo(Context c, String published) {
        if (published == null || published.isEmpty()) {
            return "";
        }
        try {
            SimpleDateFormat f = new SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss zzz", Locale.ENGLISH);
            Date d = f.parse(published);
            if (d == null) {
                return "";
            }
            long minutes = Math.max(0, (System.currentTimeMillis() - d.getTime()) / 60000L);
            if (minutes < 1) {
                return c.getString(R.string.time_now);
            }
            if (minutes < 60) {
                return c.getString(R.string.time_min, minutes);
            }
            long hours = minutes / 60;
            if (hours < 24) {
                return c.getString(R.string.time_hours, hours);
            }
            return c.getString(R.string.time_days, hours / 24);
        } catch (Exception e) {
            return "";
        }
    }
}
