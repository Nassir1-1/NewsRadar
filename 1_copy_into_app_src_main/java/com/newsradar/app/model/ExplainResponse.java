package com.newsradar.app.model;

import java.util.ArrayList;
import java.util.List;

/** Answer of POST /explain: a short text plus the related reports it was based on. */
public class ExplainResponse {
    public String text = "";
    public List<Source> sources = new ArrayList<>();

    public static class Source {
        public String title = "";
        public String source = "";
        public String url = "";
    }
}
