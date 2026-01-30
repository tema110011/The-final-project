package searchengine.dto.indexing;

import lombok.Getter;
import lombok.Setter;

@Setter
@Getter
public class StartIndexingError {
    private boolean result;
    String error;

    public StartIndexingError() {
        result = result;
        error = "Индексация уже запущена";
    }
}
