package searchengine.services.statistics;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import searchengine.config.Site;
import searchengine.config.SitesList;
import searchengine.dto.statistics.DetailedStatisticsItem;
import searchengine.dto.statistics.StatisticsData;
import searchengine.dto.statistics.StatisticsResponse;
import searchengine.dto.statistics.TotalStatistics;
import searchengine.model.SiteModel;
import searchengine.model.StatusEnum;
import searchengine.repositoryes.LemmaRepository;
import searchengine.repositoryes.PageRepository;
import searchengine.repositoryes.SiteRepository;

import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class StatisticsServiceImpl implements StatisticsService {

    private final SitesList sites;
    private final PageRepository pageRepository;
    private final LemmaRepository lemmaRepository;
    private final SiteRepository siteRepository;

    @Override
    public StatisticsResponse getStatistics() {
        TotalStatistics total = new TotalStatistics();
        total.setSites(sites.getSites().size());
        total.setPages((int) pageRepository.count());
        total.setLemmas((int) lemmaRepository.count());

        total.setIndexing(isStatusSites());

        List<DetailedStatisticsItem> detailed = new ArrayList<>();
        List<Site> sitesList = sites.getSites();
        for(int i = 0; i < sitesList.size(); i++) {
            Site site = sitesList.get(i);
            SiteModel siteModel = siteRepository.findByUrl(site.getUrl()).orElseThrow();
            DetailedStatisticsItem item = new DetailedStatisticsItem();
            item.setName(siteModel.getName());
            item.setUrl(siteModel.getUrl());
            item.setPages(pageRepository.countBySite(siteModel));
            item.setLemmas((int) lemmaRepository.countBySite(siteModel));
            item.setStatus(siteModel.getStatus());
            item.setError(siteModel.getLastError());
            item.setStatusTime(siteModel.getStatusTime());
            detailed.add(item);
        }

        StatisticsResponse response = new StatisticsResponse();
        StatisticsData data = new StatisticsData();
        data.setTotal(total);
        data.setDetailed(detailed);
        response.setStatistics(data);
        response.setResult(true);
        return response;
    }

    private boolean isStatusSites(){
        boolean result = true;
        List<SiteModel> listSitesRepositories = siteRepository.findAll();
        for (SiteModel sitesRepository : listSitesRepositories) {
            if (!sitesRepository.getStatus().equals(StatusEnum.INDEXED)){
                result = false;
            }
        }
        return result;
    }
}
