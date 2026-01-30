package searchengine.services.indexing;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import searchengine.error.StartIndexingErrorException;
import searchengine.error.StopIndexingErrorException;
import searchengine.config.CrawlerProperties;
import searchengine.config.Site;
import searchengine.config.SitesList;
import searchengine.dto.indexing.IndexingSuccess;
import searchengine.model.SiteModel;
import searchengine.model.StatusEnum;
import searchengine.repositoryes.IndexRepository;
import searchengine.repositoryes.LemmaRepository;
import searchengine.repositoryes.PageRepository;
import searchengine.repositoryes.SiteRepository;

import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

@Service
@RequiredArgsConstructor
public class IndexingServiceImpl implements IndexingService{
    private final SitesList sites;
    private final SiteRepository siteRepository;
    private final PageRepository pageRepository;
    private final CrawlerProperties properties;
    private final PageIndexerService pageIndexerService;
    private final LemmaRepository lemmaRepository;
    private final IndexRepository indexRepository;
    private final WebPageLoader webPageLoader;

    private ExecutorService executorService;
    private final List<CompletableFuture<Void>> futures = new ArrayList<>();

    private volatile AtomicBoolean isIndexing = new AtomicBoolean(false);
    private final List<SiteCrawler> activeCrawlers = new ArrayList<>();
    private Set<String> lemmas;

    @Override
    public IndexingSuccess startIndexing(){

        synchronized (this){
            if(isIndexing.get()){
                throw new StartIndexingErrorException();
            }
            isIndexing.set(true);
        }

        executorService = Executors.newFixedThreadPool(sites.getSites().size());
        List<Site> siteList = sites.getSites();

        for (Site site : siteList) {
            /**
             * TODO
             */
            //lemmas = new ConcurrentHashMap<>();
            lemmas =  ConcurrentHashMap.newKeySet();
            CompletableFuture<Void> future = CompletableFuture.runAsync(() ->
                processIndexingSite(site, lemmas), executorService).whenComplete((r,e) -> {
                if(e != null){
                    //TODO придумать что будет в случае ошибки
                    System.err.println("Ошибка при индексации сайта" + e);
                }
            } );
            futures.add(future);
        }

        CompletableFuture<Void> allFutures = CompletableFuture.allOf(
                futures.toArray(new CompletableFuture[0]));
        allFutures.thenRun(() -> isIndexing.set(false));

        return new IndexingSuccess();
    }

    @Override
    public synchronized IndexingSuccess stopIndexing() {
        if(!isIndexing.get()){
            throw  new StopIndexingErrorException();
        }

        isIndexing.set(false);

        for (SiteCrawler crawler : activeCrawlers) {
            crawler.stopCrawling();
        }

        for (CompletableFuture<Void> future : futures) {
            future.cancel(true);
        }

        List<SiteModel> indexingSites = siteRepository.findByStatus(StatusEnum.INDEXING);
        for (SiteModel site : indexingSites) {
            site.setStatus(StatusEnum.FAILED);
            site.setLastError("Индексация остановлена пользователем");
            site.setStatusTime(LocalDateTime.now());
            siteRepository.save(site);
        }
        cleanup();
        return new IndexingSuccess();
    }

    private void cleanup() {
        futures.clear();
        activeCrawlers.clear();
        isIndexing.set(false);
        if (executorService != null) {
            executorService.shutdown();
            executorService = null;
        }
    }

    private void processIndexingSite(Site site, Set<String> lemmas){
        SiteModel existingSite = siteRepository.findByUrl(site.getUrl()).orElse(null);
        if(existingSite != null){
            pageRepository.deleteBySite(existingSite);
            siteRepository.delete(existingSite);
            lemmaRepository.deleteBySite(existingSite);
            indexRepository.deleteAll();

        }

        SiteModel siteNew = new SiteModel();
        siteNew.setUrl(site.getUrl());
        siteNew.setName(site.getName());
        siteNew.setStatus(StatusEnum.INDEXING);
        siteNew.setStatusTime(LocalDateTime.now());
        siteNew.setLastError(null);
        siteRepository.save(siteNew);
        SiteCrawler siteCrawler = new SiteCrawler(
                pageRepository,
                siteRepository,
                properties,
                pageIndexerService,
                webPageLoader
        );

        synchronized (activeCrawlers) {
            activeCrawlers.add(siteCrawler);
        }
        successOrError(siteNew, siteCrawler, lemmas);

        synchronized (activeCrawlers) {
            activeCrawlers.remove(siteCrawler);
        }
    }

    private void successOrError(SiteModel siteNew, SiteCrawler siteCrawler, Set<String> lemmas){
        try {
            if (!Thread.currentThread().isInterrupted()) {
                siteCrawler.crawSite(siteNew, lemmas);
                if (!Thread.currentThread().isInterrupted() && siteCrawler.isIndexing()) {
                    siteNew.setStatus(StatusEnum.INDEXED);
                    siteNew.setStatusTime(LocalDateTime.now());
                    siteRepository.save(siteNew);
                } else {
                    siteNew.setStatus(StatusEnum.FAILED);
                    siteNew.setLastError("Индексация остановлена пользователем");
                    siteNew.setStatusTime(LocalDateTime.now());
                    siteRepository.save(siteNew);
                }
            }
        } catch (Exception ex){
            ex.printStackTrace();
            if (!Thread.currentThread().isInterrupted()) {
                siteNew.setStatus(StatusEnum.FAILED);
                siteNew.setLastError(ex.getMessage());
                siteNew.setStatusTime(LocalDateTime.now());
                siteRepository.save(siteNew);
            }
        }
    }
}