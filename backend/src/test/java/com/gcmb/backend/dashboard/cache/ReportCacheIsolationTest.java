package com.gcmb.backend.dashboard.cache;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.util.LinkedCaseInsensitiveMap;

class ReportCacheIsolationTest {
    @Test
    void callersCannotMutateCachedListsMapsOrCaseInsensitiveValues() {
        var cache = new ReportCache(60);
        var lines = new ArrayList<>(List.of("first"));
        var row = new LinkedCaseInsensitiveMap<List<String>>();
        row.put("Paid", lines);
        var original = new LinkedHashMap<String, Object>();
        original.put("row", row);
        cache.get("report", () -> original, "A", null);
        lines.add("mutation");

        var result = cache.get("report", () -> Map.<String, Object>of(), "A", null);
        var cachedRow = (Map<?, ?>) result.get("row");
        assertThat(cachedRow.get("pAiD")).isEqualTo(List.of("first"));
        result.clear();
        assertThat(cache.get("report", () -> Map.<String, Object>of(), "A", null)).containsKey("row");
    }

    @Test
    void invalidationDuringLoadPreventsStaleResultsFromBeingCached() {
        var cache = new ReportCache(60);
        assertThat(cache.get("report", () -> { cache.clear(); return "old snapshot"; })).isEqualTo("old snapshot");
        assertThat(cache.get("report", () -> "new snapshot")).isEqualTo("new snapshot");
        assertThat(cache.get("report", () -> "unexpected")).isEqualTo("new snapshot");
        cache.clear();
        assertThat(cache.get("report", () -> "after write")).isEqualTo("after write");
    }

    @Test
    void disabledCachingReturnsFreshResultsAndScopeParametersPartitionEntries() {
        var disabled = new ReportCache(0);
        var count = new AtomicInteger();
        assertThat(disabled.get("report", count::incrementAndGet)).isEqualTo(1);
        assertThat(disabled.get("report", count::incrementAndGet)).isEqualTo(2);
        var enabled = new ReportCache(60);
        assertThat(enabled.get("report", count::incrementAndGet, "A")).isEqualTo(3);
        assertThat(enabled.get("report", count::incrementAndGet, "B")).isEqualTo(4);
        assertThat(enabled.get("report", count::incrementAndGet, "A")).isEqualTo(3);
    }
}
