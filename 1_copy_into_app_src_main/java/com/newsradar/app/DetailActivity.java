package com.newsradar.app;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.google.android.material.button.MaterialButton;
import com.newsradar.app.model.ExplainRequest;
import com.newsradar.app.model.ExplainResponse;
import com.newsradar.app.model.NewsItem;
import com.newsradar.app.net.ApiClient;
import com.newsradar.app.util.Prefs;
import com.newsradar.app.util.Ui;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/** One story, with the two choices: search more, or what happened in the world because of it. */
public class DetailActivity extends AppCompatActivity {

    public static final String EXTRA_ITEM = "item";

    private NewsItem item;
    private Prefs prefs;
    private ProgressBar progress;
    private TextView tvResult;
    private LinearLayout sourcesBox;
    private MaterialButton btnSearch;
    private MaterialButton btnImpact;
    private Call<ExplainResponse> call;

    @SuppressWarnings("deprecation")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_detail);

        item = (NewsItem) getIntent().getSerializableExtra(EXTRA_ITEM);
        if (item == null) {
            finish();
            return;
        }
        prefs = new Prefs(this);

        progress = findViewById(R.id.progress);
        tvResult = findViewById(R.id.tvResult);
        sourcesBox = findViewById(R.id.layoutResultSources);
        btnSearch = findViewById(R.id.btnSearchMore);
        btnImpact = findViewById(R.id.btnWorldImpact);

        findViewById(R.id.btnBack).setOnClickListener(v -> finish());
        Ui.styleBadge(this, (TextView) findViewById(R.id.tvBadge), item);
        ((TextView) findViewById(R.id.tvTitle)).setText(item.title);

        String time = Ui.timeAgo(this, item.published);
        ((TextView) findViewById(R.id.tvSource)).setText(time.isEmpty() ? item.source : item.source + " · " + time);
        findViewById(R.id.btnOpenSource).setOnClickListener(v -> openUrl(item.url));

        // The AI's one-line reason, or the feed's own summary when there is none.
        TextView tvWhy = findViewById(R.id.tvWhy);
        String why = item.why.isEmpty() ? item.summary : item.why;
        tvWhy.setText(why);
        tvWhy.setVisibility(why.isEmpty() ? View.GONE : View.VISIBLE);

        TextView tvMarkets = findViewById(R.id.tvMarkets);
        String markets = Ui.marketsText(this, item.markets);
        tvMarkets.setText(markets);
        tvMarkets.setVisibility(markets.isEmpty() ? View.GONE : View.VISIBLE);

        btnSearch.setOnClickListener(v -> ask("search"));
        btnImpact.setOnClickListener(v -> ask("impact"));
    }

    @Override
    protected void onDestroy() {
        if (call != null) {
            call.cancel();
        }
        super.onDestroy();
    }

    private void ask(String mode) {
        if (call != null) {
            call.cancel();
        }
        setLoading(true);
        ExplainRequest req = new ExplainRequest(item.title, item.summary, item.source, prefs.getLang(), mode);
        call = ApiClient.get(this).explain(req);
        call.enqueue(new Callback<ExplainResponse>() {
            @Override
            public void onResponse(@NonNull Call<ExplainResponse> c, @NonNull Response<ExplainResponse> r) {
                setLoading(false);
                if (r.isSuccessful() && r.body() != null) {
                    showAnswer(r.body());
                } else {
                    showMessage(getString(R.string.error_explain));
                }
            }

            @Override
            public void onFailure(@NonNull Call<ExplainResponse> c, @NonNull Throwable t) {
                if (c.isCanceled()) {
                    return;
                }
                setLoading(false);
                showMessage(getString(R.string.error_explain));
            }
        });
    }

    private void setLoading(boolean loading) {
        progress.setVisibility(loading ? View.VISIBLE : View.GONE);
        btnSearch.setEnabled(!loading);
        btnImpact.setEnabled(!loading);
        if (loading) {
            tvResult.setVisibility(View.GONE);
            sourcesBox.removeAllViews();
        }
    }

    private void showMessage(String text) {
        tvResult.setText(text);
        tvResult.setVisibility(View.VISIBLE);
        sourcesBox.removeAllViews();
    }

    private void showAnswer(ExplainResponse body) {
        showMessage(body.text);
        if (body.sources == null || body.sources.isEmpty()) {
            return;
        }

        TextView header = new TextView(this);
        header.setText(R.string.sources_title);
        header.setTextColor(ContextCompat.getColor(this, R.color.text_secondary));
        header.setTextSize(13);
        header.setPadding(0, dp(8), 0, dp(4));
        sourcesBox.addView(header);

        for (ExplainResponse.Source s : body.sources) {
            TextView link = new TextView(this);
            link.setText("• " + s.title + " (" + s.source + ")");
            link.setTextColor(ContextCompat.getColor(this, R.color.accent));
            link.setTextSize(14);
            link.setPadding(0, dp(6), 0, dp(6));
            link.setOnClickListener(v -> openUrl(s.url));
            sourcesBox.addView(link);
        }
    }

    private void openUrl(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, R.string.error_open_link, Toast.LENGTH_SHORT).show();
        }
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
