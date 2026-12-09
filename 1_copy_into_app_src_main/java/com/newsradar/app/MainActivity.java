package com.newsradar.app;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.newsradar.app.model.NewsItem;
import com.newsradar.app.net.ApiClient;
import com.newsradar.app.ui.NewsAdapter;
import com.newsradar.app.util.Prefs;
import com.newsradar.app.util.Ui;

import java.util.ArrayList;
import java.util.List;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class MainActivity extends AppCompatActivity {

    private Prefs prefs;
    private NewsAdapter adapter;
    private SwipeRefreshLayout swipe;
    private RecyclerView recycler;
    private TextView emptyView;
    private ChipGroup chips;

    /** Everything the server returned; the chips only filter what is shown. */
    private final List<NewsItem> all = new ArrayList<>();
    /** Category key of the selected chip, or "" for all. */
    private String filter = "";
    private Call<List<NewsItem>> call;

    private final ActivityResultLauncher<Intent> settingsLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RESULT_OK) {
                    buildChips();
                    load();
                }
            });

    private final ActivityResultLauncher<String> notificationPermission = registerForActivityResult(
            new ActivityResultContracts.RequestPermission(), granted -> { });

    private final ChipGroup.OnCheckedStateChangeListener chipListener = (group, checkedIds) -> {
        if (checkedIds.isEmpty()) {
            return;
        }
        Chip chip = group.findViewById(checkedIds.get(0));
        filter = chip == null ? "" : String.valueOf(chip.getTag());
        applyFilter();
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        prefs = new Prefs(this);

        swipe = findViewById(R.id.swipeRefresh);
        recycler = findViewById(R.id.recyclerNews);
        emptyView = findViewById(R.id.emptyView);
        chips = findViewById(R.id.chipGroupTopics);

        swipe.setColorSchemeResources(R.color.accent);
        swipe.setProgressBackgroundColorSchemeResource(R.color.surface);
        swipe.setOnRefreshListener(this::load);

        adapter = new NewsAdapter(item -> {
            Intent i = new Intent(this, DetailActivity.class);
            i.putExtra(DetailActivity.EXTRA_ITEM, item);
            startActivity(i);
        });
        recycler.setLayoutManager(new LinearLayoutManager(this));
        recycler.setAdapter(adapter);

        findViewById(R.id.btnSettings).setOnClickListener(
                v -> settingsLauncher.launch(new Intent(this, SettingsActivity.class)));

        buildChips();
        load();
        askNotificationPermission();
    }

    @Override
    protected void onDestroy() {
        if (call != null) {
            call.cancel();
        }
        super.onDestroy();
    }

    /** "All", "Politics" (always there) and one chip per topic chosen in Settings. */
    private void buildChips() {
        chips.setOnCheckedStateChangeListener(null);
        chips.removeAllViews();
        chips.setSingleSelection(true);
        chips.setSelectionRequired(true);

        addChip("", getString(R.string.chip_all), true);
        addChip("politics", Ui.topicLabel(this, "politics"), false);
        for (String topic : prefs.getTopics()) {
            addChip(topic, Ui.topicLabel(this, topic), false);
        }

        filter = "";
        chips.setOnCheckedStateChangeListener(chipListener);
    }

    private void addChip(String key, String label, boolean checked) {
        Chip chip = (Chip) getLayoutInflater().inflate(R.layout.chip_topic, chips, false);
        chip.setId(View.generateViewId());
        chip.setText(label);
        chip.setTag(key);
        chip.setChecked(checked);
        chips.addView(chip);
    }

    private void load() {
        if (call != null) {
            call.cancel();
        }
        swipe.setRefreshing(true);
        emptyView.setVisibility(View.GONE);

        call = ApiClient.get(this).feed(prefs.getTopicsCsv(), prefs.getLang(), prefs.getCountry(), 5);
        call.enqueue(new Callback<List<NewsItem>>() {
            @Override
            public void onResponse(@NonNull Call<List<NewsItem>> c, @NonNull Response<List<NewsItem>> r) {
                swipe.setRefreshing(false);
                if (!r.isSuccessful() || r.body() == null) {
                    showError();
                    return;
                }
                all.clear();
                all.addAll(r.body());
                applyFilter();
            }

            @Override
            public void onFailure(@NonNull Call<List<NewsItem>> c, @NonNull Throwable t) {
                if (c.isCanceled()) {
                    return;
                }
                swipe.setRefreshing(false);
                showError();
            }
        });
    }

    private void applyFilter() {
        List<NewsItem> out = new ArrayList<>();
        for (NewsItem item : all) {
            if (filter.isEmpty() || filter.equals(item.category)) {
                out.add(item);
            }
        }
        adapter.submitList(out, () -> recycler.scrollToPosition(0));
        emptyView.setText(R.string.empty_feed);
        emptyView.setVisibility(out.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private void showError() {
        if (all.isEmpty()) {
            emptyView.setText(R.string.error_network);
            emptyView.setVisibility(View.VISIBLE);
        } else {
            Toast.makeText(this, R.string.error_network, Toast.LENGTH_LONG).show();
        }
    }

    private void askNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33
                && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS);
        }
    }
}
