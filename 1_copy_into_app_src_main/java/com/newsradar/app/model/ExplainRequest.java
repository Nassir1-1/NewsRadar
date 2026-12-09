package com.newsradar.app.model;

/** Body of POST /explain. mode is "search" (more info) or "impact" (what happened in the world). */
public class ExplainRequest {
    public String title;
    public String summary;
    public String source;
    public String lang;
    public String mode;

    public ExplainRequest(String title, String summary, String source, String lang, String mode) {
        this.title = title;
        this.summary = summary;
        this.source = source;
        this.lang = lang;
        this.mode = mode;
    }
}
