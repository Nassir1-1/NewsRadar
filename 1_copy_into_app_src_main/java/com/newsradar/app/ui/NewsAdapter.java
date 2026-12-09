package com.newsradar.app.ui;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.newsradar.app.R;
import com.newsradar.app.model.NewsItem;
import com.newsradar.app.util.Ui;

public class NewsAdapter extends ListAdapter<NewsItem, NewsAdapter.VH> {

    public interface OnItemClick {
        void onClick(NewsItem item);
    }

    private static final DiffUtil.ItemCallback<NewsItem> DIFF = new DiffUtil.ItemCallback<NewsItem>() {
        @Override
        public boolean areItemsTheSame(@NonNull NewsItem a, @NonNull NewsItem b) {
            return a.id.equals(b.id);
        }

        @Override
        public boolean areContentsTheSame(@NonNull NewsItem a, @NonNull NewsItem b) {
            return a.score == b.score && a.title.equals(b.title) && a.why.equals(b.why);
        }
    };

    private final OnItemClick listener;

    public NewsAdapter(OnItemClick listener) {
        super(DIFF);
        this.listener = listener;
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_news, parent, false);
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int position) {
        NewsItem item = getItem(position);
        Context c = h.itemView.getContext();

        String time = Ui.timeAgo(c, item.published);
        h.source.setText(time.isEmpty() ? item.source : item.source + " · " + time);
        Ui.styleBadge(c, h.badge, item);
        h.title.setText(item.title);

        h.why.setText(item.why);
        h.why.setVisibility(item.why.isEmpty() ? View.GONE : View.VISIBLE);

        String markets = Ui.marketsText(c, item.markets);
        h.markets.setText(markets);
        h.markets.setVisibility(markets.isEmpty() ? View.GONE : View.VISIBLE);

        h.itemView.setOnClickListener(v -> listener.onClick(item));
    }

    static class VH extends RecyclerView.ViewHolder {
        final TextView source;
        final TextView badge;
        final TextView title;
        final TextView why;
        final TextView markets;

        VH(@NonNull View v) {
            super(v);
            source = v.findViewById(R.id.tvSource);
            badge = v.findViewById(R.id.tvBadge);
            title = v.findViewById(R.id.tvTitle);
            why = v.findViewById(R.id.tvWhy);
            markets = v.findViewById(R.id.tvMarkets);
        }
    }
}
