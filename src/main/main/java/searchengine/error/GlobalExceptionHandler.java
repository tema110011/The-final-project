package searchengine.error;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import searchengine.dto.indexing.IsNotConfigurationError;
import searchengine.dto.indexing.StartIndexingError;
import searchengine.dto.indexing.StopIndexingError;

@ControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(StartIndexingErrorException.class)
    public ResponseEntity startIndexingError(StartIndexingErrorException startIndexingErrorException){
        StartIndexingError startIndexingError = new StartIndexingError();
        return ResponseEntity.status(200).body(startIndexingError);
    }

    @ExceptionHandler(StopIndexingErrorException.class)
    public ResponseEntity stopIndexingError(StopIndexingErrorException stopIndexingErrorException){
        StopIndexingError stopIndexingError = new StopIndexingError();
        return ResponseEntity.status(200).body(stopIndexingError);
    }

    @ExceptionHandler(IsNotConfigurationException.class)
    public ResponseEntity isNotConfiguration(IsNotConfigurationException isNotConfigurationException){
        IsNotConfigurationError notConfigurationError = new IsNotConfigurationError();
        return ResponseEntity.status(200).body(notConfigurationError);
    }

}
