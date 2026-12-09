package com.newsradar.app.net;

import com.newsradar.app.model.ExplainRequest;
import com.newsradar.app.model.ExplainResponse;
import com.newsradar.app.model.NewsItem;

import java.util.List;

import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.GET;
import retrofit2.http.POST;
import retrofit2.http.Query;

public interface ApiService {

    @GET("feed")
    Call<List<NewsItem>> feed(
            @Query("topics") String topics,
            @Query("lang") String lang,
            @Query("country") String country,
            @Query("min_score") int minScore);

    @POST("explain")
    Call<ExplainResponse> explain(@Body ExplainRequest body);
}
