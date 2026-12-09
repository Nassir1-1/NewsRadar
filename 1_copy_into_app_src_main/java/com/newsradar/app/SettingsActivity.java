package com.newsradar.app;

import android.os.Bundle;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.RadioGroup;
import android.widget.Spinner;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.content.ContextCompat;
import androidx.core.os.LocaleListCompat;

import com.google.android.material.textfield.TextInputEditText;
import com.newsradar.app.util.Notifier;
import com.newsradar.app.util.Prefs;
import com.newsradar.app.util.Ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import okhttp3.HttpUrl;

/** Language, country, topics and server address. */
public class SettingsActivity extends AppCompatActivity {

    private Prefs prefs;
    private RadioGroup rgLang;
    private Spinner spCountry;
    private LinearLayout layoutTopics;
    private TextInputEditText etServer;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);
        prefs = new Prefs(this);

        rgLang = findViewById(R.id.rgLang);
        spCountry = findViewById(R.id.spCountry);
        layoutTopics = findViewById(R.id.layoutTopics);
        etServer = findViewById(R.id.etServer);

        findViewById(R.id.btnBack).setOnClickListener(v -> finish());
        findViewById(R.id.btnSave).setOnClickListener(v -> save());

        // language
        String lang = prefs.getLang();
        if ("fr".equals(lang)) {
            rgLang.check(R.id.rbFr);
        } else if ("ar".equals(lang)) {
            rgLang.check(R.id.rbAr);
        } else {
            rgLang.check(R.id.rbEn);
        }

        // country names are written in the app language by Android itself
        Locale shown = Locale.forLanguageTag(lang);
        List<String> names = new ArrayList<>();
        int selected = 0;
        for (int i = 0; i < Prefs.COUNTRIES.length; i++) {
            names.add(new Locale("", Prefs.COUNTRIES[i]).getDisplayCountry(shown));
            if (Prefs.COUNTRIES[i].equals(prefs.getCountry())) {
                selected = i;
            }
        }
        ArrayAdapter<String> countryAdapter =
                new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, names);
        countryAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spCountry.setAdapter(countryAdapter);
        spCountry.setSelection(selected);

        // topics
        List<String> chosen = prefs.getTopics();
        for (String key : Prefs.TOPICS) {
            CheckBox cb = new CheckBox(this);
            cb.setText(Ui.topicLabel(this, key));
            cb.setTag(key);
            cb.setChecked(chosen.contains(key));
            cb.setTextColor(ContextCompat.getColor(this, R.color.text_primary));
            cb.setTextSize(16);
            layoutTopics.addView(cb);
        }

        etServer.setText(prefs.getServerUrl());
    }

    private void save() {
        List<String> topics = new ArrayList<>();
        for (int i = 0; i < layoutTopics.getChildCount(); i++) {
            CheckBox cb = (CheckBox) layoutTopics.getChildAt(i);
            if (cb.isChecked()) {
                topics.add((String) cb.getTag());
            }
        }

        String url = Prefs.normalizeUrl(String.valueOf(etServer.getText()));
        if (HttpUrl.parse(url) == null) {
            etServer.setError(getString(R.string.error_url));
            return;
        }

        String oldLang = prefs.getLang();
        int checked = rgLang.getCheckedRadioButtonId();
        String lang = checked == R.id.rbFr ? "fr" : checked == R.id.rbAr ? "ar" : "en";

        prefs.setTopics(topics);
        prefs.setCountry(Prefs.COUNTRIES[spCountry.getSelectedItemPosition()]);
        prefs.setServerUrl(url);
        prefs.setLang(lang);

        setResult(RESULT_OK);
        if (!lang.equals(oldLang)) {
            // Rebuilds the screens in the new language (and flips to right-to-left for Arabic).
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(lang));
            Notifier.createChannels(this);
        }
        finish();
    }
}
