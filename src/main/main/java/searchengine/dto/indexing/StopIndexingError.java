package searchengine.dto.indexing;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class StopIndexingError {
    private boolean result;
    String error;

    public StopIndexingError() {
        result = result;
        error = "Индексация не запущена";
    }
}
