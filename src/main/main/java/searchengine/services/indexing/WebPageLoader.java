package searchengine.services.indexing;

import lombok.RequiredArgsConstructor;
import org.jsoup.Connection;
import org.jsoup.Jsoup;
import org.springframework.stereotype.Component;
import searchengine.config.CrawlerProperties;

import java.io.IOException;
import java.util.List;
import java.util.Random;

@Component
@RequiredArgsConstructor
public class WebPageLoader {
    private final CrawlerProperties properties;

    public Connection.Response loadPage (String url) throws IOException {
        return Jsoup.connect(url)
                .userAgent(randomUserAgent(properties.getUserAgents()))
                .referrer(properties.getReferrer())
                .timeout(properties.getTimeout())
                .ignoreHttpErrors(true)
                .ignoreContentType(true)
                .execute();
    }

    private String randomUserAgent(List<String> list){
        Random random = new Random();
        int randomIndex = random.nextInt(list.size());
        String randomElement = list.get(randomIndex);
        return randomElement;
    }
}
