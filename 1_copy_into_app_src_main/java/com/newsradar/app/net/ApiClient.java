package com.newsradar.app.net;

import android.content.Context;

import com.newsradar.app.util.Prefs;

import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

/** Builds the Retrofit service for the server address saved in Settings. */
public final class ApiClient {
    private static ApiService service;
    private static String builtFor;

    private ApiClient() {}

    public static synchronized ApiService get(Context context) {
        String base = new Prefs(context).getServerUrl();
        if (service == null || !base.equals(builtFor)) {
            // The backend can take a while: it reads the news and asks the AI to rate it.
            OkHttpClient http = new OkHttpClient.Builder()
                    .connectTimeout(15, TimeUnit.SECONDS)
                    .readTimeout(90, TimeUnit.SECONDS)
                    .build();
            service = new Retrofit.Builder()
                    .baseUrl(base)
                    .client(http)
                    .addConverterFactory(GsonConverterFactory.create())
                    .build()
                    .create(ApiService.class);
            builtFor = base;
        }
        return service;
    }
}
