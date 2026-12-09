package com.newsradar.app.util;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Color;
import android.os.Build;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.app.TaskStackBuilder;
import androidx.core.content.ContextCompat;

import com.newsradar.app.DetailActivity;
import com.newsradar.app.R;
import com.newsradar.app.model.NewsItem;

import java.util.Arrays;
import java.util.Locale;

/**
 * One notification channel per alert level, so the user can set a different sound
 * for each one in the phone settings:
 * watch (10-11, quiet), high (12-13, sound), critical (14-15, sound + vibration).
 */
public final class Notifier {

    public static final String CH_WATCH = "watch";
    public static final String CH_HIGH = "high";
    public static final String CH_CRITICAL = "critical";

    private Notifier() {}

    /** A context in the language chosen in Settings (a background job does not get it automatically). */
    private static Context localized(Context base) {
        Configuration cfg = new Configuration(base.getResources().getConfiguration());
        cfg.setLocale(Locale.forLanguageTag(new Prefs(base).getLang()));
        return base.createConfigurationContext(cfg);
    }

    /** Safe to call many times: it also updates the channel names after a language change. */
    public static void createChannels(Context base) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return;
        }
        Context c = localized(base);
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm == null) {
            return;
        }

        NotificationChannel watch = new NotificationChannel(
                CH_WATCH, c.getString(R.string.channel_watch), NotificationManager.IMPORTANCE_LOW);
        watch.setDescription(c.getString(R.string.channel_watch_desc));

        NotificationChannel high = new NotificationChannel(
                CH_HIGH, c.getString(R.string.channel_high), NotificationManager.IMPORTANCE_DEFAULT);
        high.setDescription(c.getString(R.string.channel_high_desc));

        NotificationChannel critical = new NotificationChannel(
                CH_CRITICAL, c.getString(R.string.channel_critical), NotificationManager.IMPORTANCE_HIGH);
        critical.setDescription(c.getString(R.string.channel_critical_desc));
        critical.enableVibration(true);
        critical.setVibrationPattern(new long[]{0, 400, 200, 400});
        critical.enableLights(true);
        critical.setLightColor(Color.RED);

        nm.createNotificationChannels(Arrays.asList(watch, high, critical));
    }

    @SuppressLint("MissingPermission")
    public static void show(Context base, NewsItem item) {
        Context c = localized(base);

        // Android 13+ needs the user's permission; without it we simply stay silent.
        if (Build.VERSION.SDK_INT >= 33
                && ContextCompat.checkSelfPermission(c, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            return;
        }

        String channel;
        int priority;
        if ("critical".equals(item.level)) {
            channel = CH_CRITICAL;
            priority = NotificationCompat.PRIORITY_HIGH;
        } else if ("high".equals(item.level)) {
            channel = CH_HIGH;
            priority = NotificationCompat.PRIORITY_DEFAULT;
        } else {
            channel = CH_WATCH;
            priority = NotificationCompat.PRIORITY_LOW;
        }

        // Tapping opens the story, and "back" goes to the feed.
        Intent open = new Intent(c, DetailActivity.class).putExtra(DetailActivity.EXTRA_ITEM, item);
        PendingIntent pi = TaskStackBuilder.create(c)
                .addNextIntentWithParentStack(open)
                .getPendingIntent(item.id.hashCode(), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);

        int label = Ui.levelLabel(item.level);
        String title = label == 0
                ? c.getString(R.string.badge_plain, item.score)
                : c.getString(R.string.notif_title, c.getString(label), item.score);
        String big = item.why == null || item.why.isEmpty() ? item.title : item.title + "\n" + item.why;

        NotificationCompat.Builder b = new NotificationCompat.Builder(c, channel)
                .setSmallIcon(R.drawable.ic_notification)
                .setColor(Ui.levelColor(c, item.level))
                .setContentTitle(title)
                .setContentText(item.title)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(big).setSummaryText(item.source))
                .setContentIntent(pi)
                .setAutoCancel(true)
                .setPriority(priority);

        NotificationManagerCompat.from(c).notify(item.id.hashCode(), b.build());
    }
}
