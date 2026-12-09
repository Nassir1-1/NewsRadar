package com.newsradar.app.model;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/** One story, exactly as returned by the backend's /feed endpoint. */
public class NewsItem implements Serializable {
    public String id = "";
    public String title = "";
    public String summary = "";
    public String source = "";
    public String url = "";
    public String published = "";
    public String category = "";
    public int score;
    public List<String> markets = new ArrayList<>();
    public String why = "";
    /** "none", "watch", "high" or "critical" */
    public String level = "none";
}
