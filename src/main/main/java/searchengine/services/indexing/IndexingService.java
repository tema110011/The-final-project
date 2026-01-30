package searchengine.services.indexing;

import searchengine.dto.indexing.IndexingSuccess;

public interface IndexingService {
    IndexingSuccess startIndexing();
    IndexingSuccess stopIndexing();
}
