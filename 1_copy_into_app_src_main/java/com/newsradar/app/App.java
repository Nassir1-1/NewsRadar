package com.newsradar.app;

import android.app.Application;

import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.os.LocaleListCompat;
import androidx.work.Constraints;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;

import com.newsradar.app.util.Notifier;
import com.newsradar.app.util.Prefs;
import com.newsradar.app.work.NewsWorker;

import java.util.concurrent.TimeUnit;

public class App extends Application {

    @Override
    public void onCreate() {
        super.onCreate();

        // Apply the language chosen in Settings (English, French or Arabic; Arabic switches to right-to-left).
        AppCompatDelegate.setApplicationLocales(
                LocaleListCompat.forLanguageTags(new Prefs(this).getLang()));

        Notifier.createChannels(this);

        // 15 minutes is the shortest period Android allows for background work.
        PeriodicWorkRequest check = new PeriodicWorkRequest.Builder(NewsWorker.class, 15, TimeUnit.MINUTES)
                .setConstraints(new Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build();
        WorkManager.getInstance(this)
                .enqueueUniquePeriodicWork("news_check", ExistingPeriodicWorkPolicy.KEEP, check);
    }
}
