package com.newsradar.app.work;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import com.newsradar.app.model.NewsItem;
import com.newsradar.app.net.ApiClient;
import com.newsradar.app.util.Notifier;
import com.newsradar.app.util.Prefs;

import java.io.IOException;
import java.util.LinkedHashSet;
import java.util.List;

import retrofit2.Response;

/** Runs in the background about every 15 minutes and notifies about important new stories. */
public class NewsWorker extends Worker {

    /** Never flood the phone: at most this many notifications per check. */
    private static final int MAX_PER_RUN = 3;

    public NewsWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    @NonNull
    @Override
    public Result doWork() {
        Context ctx = getApplicationContext();
        Prefs prefs = new Prefs(ctx);
        try {
            Response<List<NewsItem>> r = ApiClient.get(ctx)
                    .feed(prefs.getTopicsCsv(), prefs.getLang(), prefs.getCountry(), Prefs.NOTIFY_MIN)
                    .execute();
            List<NewsItem> items = r.body();
            if (!r.isSuccessful() || items == null) {
                return Result.retry();
            }

            Notifier.createChannels(ctx);
            LinkedHashSet<String> seen = prefs.getNotified();
            int sent = 0;
            // The backend returns the most important stories first.
            for (NewsItem item : items) {
                if (item.score < Prefs.NOTIFY_MIN || item.id == null || seen.contains(item.id)) {
                    continue;
                }
                seen.add(item.id);
                if (sent < MAX_PER_RUN) {
                    Notifier.show(ctx, item);
                    sent++;
                }
            }
            prefs.setNotified(seen);
            return Result.success();
        } catch (IOException e) {
            return Result.retry();
        } catch (RuntimeException e) {
            return Result.failure();
        }
    }
}
