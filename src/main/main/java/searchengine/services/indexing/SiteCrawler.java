package searchengine.services.indexing;

import lombok.RequiredArgsConstructor;
import org.jsoup.Connection;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;
import org.springframework.stereotype.Component;
import searchengine.config.CrawlerProperties;
import searchengine.model.Page;
import searchengine.model.SiteModel;
import searchengine.repositoryes.PageRepository;
import searchengine.repositoryes.SiteRepository;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.RecursiveAction;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

@Component
@RequiredArgsConstructor
public class SiteCrawler {
    private  final PageRepository pageRepository;
    private  final SiteRepository siteRepository;
    private final CrawlerProperties properties;
    private final PageIndexerService pageIndexerService;
    private final WebPageLoader webPageLoader;
    private  AtomicBoolean isIndexing = new AtomicBoolean(true);
    private ForkJoinPool pool;


    public void crawSite(SiteModel site, Set<String> lemmas){
        isIndexing.set(true);
        if(!isIndexing.get()){
            return;
        }
        String normalizeBaseUrl = normalizeBaseUrl(site.getUrl());
        Set<String> visitedUrls = ConcurrentHashMap.newKeySet();

        pool = new ForkJoinPool();

        try{
            pool.invoke(new PageCrawlerTask(
                    site,
                    normalizeBaseUrl,
                    "/",
                    visitedUrls,
                    isIndexing,
                    pageRepository,
                    siteRepository,
                    pageIndexerService,
                    lemmas

            ));
        } finally {
            if(pool != null){
                pool.shutdown();
                try {
                    pool.awaitTermination(1, TimeUnit.SECONDS);
                } catch (InterruptedException exception){
                    Thread.currentThread().interrupt();
                }
            }

        }
    }
    public void stopCrawling(){
        isIndexing.set(false);
        if (pool != null) {
        }
    }

    public boolean isIndexing(){
        return isIndexing.get();
    }

    private String normalizeBaseUrl(String url){
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }

    @RequiredArgsConstructor
    private class PageCrawlerTask extends RecursiveAction{
        private final SiteModel site;
        private final String baseUrl;
        private final String path;
        private final Set<String> visitedUrls;
        private final AtomicBoolean isIndexing;
        private final PageRepository pageRepository;
        private final SiteRepository siteRepository;
        private final PageIndexerService pageIndexerService;
        private final Set<String> lemmas;

        @Override
        protected void compute() {
            if(!isIndexing.get() || Thread.currentThread().isInterrupted()){
                return;
            }
            String fullUrl = baseUrl + path;

            if(!visitedUrls.add(fullUrl)){
                return;
            }
            try {
                if(!isIndexing.get() || Thread.currentThread().isInterrupted()){
                    return;
                }
                Thread.sleep(properties.getDelay());
                if (!isIndexing.get() || Thread.currentThread().isInterrupted()) {
                    return;
                }
                Connection.Response response = webPageLoader.loadPage(fullUrl);
                int statusCode = response.statusCode();
                String html = response.body();

                saveDatabase(site, path, statusCode, html);
                site.setStatusTime(LocalDateTime.now());
                siteRepository.save(site);

                if (!isIndexing.get() || Thread.currentThread().isInterrupted()) {
                    return;
                }
                creatingTask(statusCode, response);
            } catch (IOException ex){
                if (isIndexing.get() && !Thread.currentThread().isInterrupted()) {
                    saveDatabase(site, path, 500, "");
                }
            } catch (InterruptedException ex){
                Thread.currentThread().interrupt();
            }
        }

        private void saveDatabase(SiteModel site, String path, int statusCode, String html){
            Page page = new Page();
            page.setSite(site);
            page.setPath(path);
            page.setCode(statusCode);
            page.setContent(html);
            synchronized (this){
                pageRepository.save(page);
            }
            try {
                pageIndexerService.indexPage(page, lemmas);
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
        private void creatingTask(int statusCode, Connection.Response response) throws IOException {
            if (!isIndexing.get() || Thread.currentThread().isInterrupted()) {
                return;
            }

            if(statusCode == 200){

                Document document = response.parse();
                Set<String> links =extractLinks(document, baseUrl);

                Set<PageCrawlerTask> tasks = new HashSet<>();
                for (String link : links) {
                    if (!isIndexing.get() || Thread.currentThread().isInterrupted()) {
                        break;
                    }
                    String fullLink = baseUrl + link;

                    if(!visitedUrls.contains(fullLink)){
                        tasks.add(new PageCrawlerTask(
                                site,
                                baseUrl,
                                link,
                                visitedUrls,
                                isIndexing,
                                pageRepository,
                                siteRepository,
                                pageIndexerService,
                                lemmas
                        ));
                    }
                }
                if (isIndexing.get() && !Thread.currentThread().isInterrupted()) {
                    invokeAll(tasks);
                }
            }
        }

        private Set<String> extractLinks(Document doc, String baseUrl){
            Set<String> links = new HashSet<>();
            Elements linkElements = doc.select("a[href]");

            for (Element link : linkElements) {
                if (!isIndexing.get() || Thread.currentThread().isInterrupted()) {
                    break;
                }

                String href = link.attr("href");

                if(href.isEmpty() || href.startsWith("#") || href.startsWith("javascript:")){
                    continue;
                }

                String normalizedLink = normalizedLink(href, baseUrl);
                    if(normalizedLink != null && !normalizedLink.isEmpty()){
                        links.add(normalizedLink);
                    }
                }
            return links;
        }

        private  String normalizedLink(String href, String baseUrl){
            try{
                if(href.startsWith("http://") || href.startsWith("https://")){
                    if(href.startsWith(baseUrl)){
                        return href.substring(baseUrl.length());
                    }
                    return null;
                }
                if(href.startsWith("/")){
                    return href;
                }
                return "/" + href;
            } catch (Exception e){
                e.printStackTrace();
                return null;
            }
        }
    }
}