package searchengine.dto.search;

import lombok.Getter;
import lombok.Setter;

import java.util.List;

@Setter
@Getter
public class SearchResponse {
    private boolean result;
    private int count;
    private List<SearchResult> data;
    private String error;

    public SearchResponse(boolean result, List<SearchResult> data, String error) {
        this.result = result;
        this.data = data;
        this.error = error;
        this.count = data != null ? data.size() : 0;
    }

    public static SearchResponse success(List<SearchResult> data) {
        return new SearchResponse(true, data, null);
    }

    public static SearchResponse error(String error) {
        return new SearchResponse(false, null, error);
    }
}
