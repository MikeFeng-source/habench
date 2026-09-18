package com.github.habench.ui.api;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import com.github.habench.metric.DataPoint;
import com.github.habench.metric.TimeSeriesStore;
import com.github.habench.ui.JsonUtil;
import com.github.habench.ui.api.TimeSeriesDtos.DataPointDto;
import com.github.habench.ui.api.TimeSeriesDtos.QueryRequest;
import com.github.habench.ui.api.TimeSeriesDtos.QueryResponse;
import com.github.habench.ui.api.TimeSeriesDtos.QueryResult;
import com.github.habench.ui.api.TimeSeriesDtos.QuerySpec;

public class TimeSeriesQueryServlet extends HttpServlet {
  private static final long serialVersionUID = 1L;

  private final TimeSeriesStore store;

  public TimeSeriesQueryServlet(TimeSeriesStore store) {
    this.store = store;
  }

  @Override
  protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
    QueryRequest request = JsonUtil.fromJson(JsonUtil.readBody(req.getReader()), QueryRequest.class);
    QueryResponse response = new QueryResponse();
    if (request != null && request.queries != null) {
      long start = request.start_nanos > 0 ? request.start_nanos : 0;
      long end = request.end_nanos > 0 ? request.end_nanos : System.currentTimeMillis() * 1_000_000L;
      long sample = request.sample_nanos > 0 ? request.sample_nanos : 10_000_000_000L;
      for (QuerySpec spec : request.queries) {
        if (spec == null || spec.name == null) {
          continue;
        }
        QueryResult result = new QueryResult();
        result.query = spec;
        TimeSeriesStore.Aggregation agg = TimeSeriesStore.Aggregation.parse(spec.aggregation);
        List<DataPoint> points = store.query(spec.name, start, end, sample, agg);
        for (DataPoint p : points) {
          result.datapoints.add(new DataPointDto(p.timestampNanos, p.value));
        }
        response.results.add(result);
      }
    }
    resp.setContentType("application/json;charset=UTF-8");
    resp.setCharacterEncoding("UTF-8");
    resp.getOutputStream().write(JsonUtil.toJson(response).getBytes(StandardCharsets.UTF_8));
  }
}
