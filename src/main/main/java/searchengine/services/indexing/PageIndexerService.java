package searchengine.services.indexing;

import lombok.RequiredArgsConstructor;
import org.jsoup.Connection;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import searchengine.config.Site;
import searchengine.config.SitesList;
import searchengine.dto.indexing.IndexingSuccess;
import searchengine.error.IsNotConfigurationException;
import searchengine.model.Index;
import searchengine.model.Lemma;
import searchengine.model.Page;
import searchengine.model.SiteModel;
import searchengine.repositoryes.IndexRepository;
import searchengine.repositoryes.LemmaRepository;
import searchengine.repositoryes.PageRepository;
import searchengine.repositoryes.SiteRepository;
import searchengine.services.Lemma.LemmaService;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class PageIndexerService {
    private final LemmaService lemmaService;
    private final LemmaRepository lemmaRepository;
    private final IndexRepository indexRepository;
    private final SiteRepository siteRepository;
    private final SitesList sites;
    private final PageRepository pageRepository;
    private final WebPageLoader webPageLoader;
    private final Map<Integer, Object> siteLocks = new ConcurrentHashMap<>();

    public IndexingSuccess indexPadeController(String url) {
        try {
            List<Site> siteList = sites.getSites();
            Connection.Response response = webPageLoader.loadPage(url);
            for (Site site : siteList) {
                SiteModel siteModel = siteRepository.findByUrl(site.getUrl()).orElseThrow();
                if (url.contains(site.getUrl())){
                    String path = url.replace(site.getUrl(),"");
                    Page page = pageRepository.findByPath(path);
                    if(page != null){
                        removePageIndex(page);
                        //TODO разобраться какой lemmas всавить
                        //indexPage(page, lt);
                        System.out.println("Переиндексация прошла успешно");
                    } else {
                        Page pageNew = new Page();
                        pageNew.setContent(response.body());
                        pageNew.setSite(siteModel);
                        pageNew.setCode(response.statusCode());
                        pageNew.setPath(path);
                        System.out.println("Такой страницы нет в базе. Произошла индексация страницы");
                        // TODO разобраться какой lemmas всавить
                        //indexPage(pageNew);
                    }
                    return new IndexingSuccess();

                } else {
                    throw new IsNotConfigurationException();
                }
            }

        } catch (IOException ex){
            ex.printStackTrace();
        }
        return null;
    }

    @Transactional
    public void indexPage(Page page, Set<String> lemmasMap){
        if(page == null || page.getContent() == null){
            return;
        }

        String text = lemmaService.clearHtml(page.getContent());
        Set<String> lemmas = lemmaService.collectLemmas(text, lemmasMap, page.getSite());

        if (lemmas.isEmpty()) {
            return;
        }
        Integer siteId = page.getSite().getId();
        Object lock = siteLocks.computeIfAbsent(siteId, k -> new Object());

        synchronized (lock) {
            lemmas.forEach(lemmaText -> {

                Lemma lemma = lemmaRepository.findBySiteAndLemma(page.getSite(), lemmaText)
                        .orElseGet(() -> {
                            Lemma newLemma = new Lemma();
                            newLemma.setSite(page.getSite());
                            newLemma.setLemma(lemmaText);
                            newLemma.setFrequency(1);
                            return lemmaRepository.save(newLemma);
                        });
                lemma.setFrequency(lemma.getFrequency() + 1);
                lemmaRepository.save(lemma);

                Index index = new Index();
                index.setPage(page);
                index.setLemma(lemma);
                index.setRank(lemma.getFrequency());
                indexRepository.save(index);
            });
        }

    }

    @Transactional
    public void removePageIndex(Page page){
        if (page == null) {
            return;
        }

        List<Index> indexes = indexRepository.findByPage(page);

        Map<Lemma, Integer> lemmaCountMap = indexes.stream()
                .collect(Collectors.groupingBy(
                        index -> index.getLemma(),
                                Collectors.summingInt(index -> 1)));

        indexRepository.deleteByPage(page);
        for (Map.Entry<Lemma, Integer> entry : lemmaCountMap.entrySet()){
            Lemma lemma = entry.getKey();
            Integer count = entry.getValue();
            lemma.setFrequency(lemma.getFrequency() - count);
            if (lemma.getFrequency() <= 0) {
                lemmaRepository.delete(lemma);
            } else {
                lemmaRepository.save(lemma);
            }
        }

    }
}
