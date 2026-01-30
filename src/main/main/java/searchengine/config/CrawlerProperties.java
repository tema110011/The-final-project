package searchengine.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@Configuration
@ConfigurationProperties(prefix = "crawler")
public class CrawlerProperties {
    private List<String> userAgents = new ArrayList<>();
    private String referrer;
    private int timeout = 10000; // 10 секунд
    private int delay = 500; // 500 мс задержка между запросами
}
