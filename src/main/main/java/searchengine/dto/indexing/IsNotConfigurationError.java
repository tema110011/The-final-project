package searchengine.dto.indexing;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class IsNotConfigurationError {
    private boolean result;
    String error;

    public IsNotConfigurationError() {
        result = false;
        error = "Данная страница находится за пределами сайтов, указанных в конфигурационном файле";
    }
}
