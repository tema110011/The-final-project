package searchengine.services.search;

import lombok.RequiredArgsConstructor;
import org.apache.lucene.morphology.LuceneMorphology;
import org.apache.lucene.morphology.english.EnglishLuceneMorphology;
import org.apache.lucene.morphology.russian.RussianLuceneMorphology;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.springframework.stereotype.Service;
import searchengine.dto.search.SearchResponse;
import searchengine.dto.search.SearchResult;
import searchengine.model.*;
import searchengine.repositoryes.IndexRepository;
import searchengine.repositoryes.LemmaRepository;
import searchengine.repositoryes.PageRepository;
import searchengine.repositoryes.SiteRepository;

import java.io.IOException;
import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class SearchServiceImpl implements SearchService {
    private final SiteRepository siteRepository;
    private final PageRepository pageRepository;
    private final LemmaRepository lemmaRepository;
    private final IndexRepository indexRepository;

    private LuceneMorphology russianMorphology;
    private LuceneMorphology englishMorphology;
    private static final double MAX_FREQUENCY_PERCENT = 0.8; // 80% - слишком частые леммы исключаем


    {
        try {
            russianMorphology = new RussianLuceneMorphology();
            englishMorphology = new EnglishLuceneMorphology();
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    @Override
    public SearchResponse search(String query, String siteUrl, int offset, int limit) {
        try {
            if (query == null || query.trim().isEmpty()) {
                return SearchResponse.error("Задан пустой поисковый запрос");
            }

            List<SiteModel> sites;
            if (siteUrl != null && !siteUrl.isEmpty()) {
                SiteModel site = siteRepository.findByUrl(siteUrl)
                        .orElseThrow(() -> new RuntimeException("Сайт не найден"));
                sites = Collections.singletonList(site);
            } else {
                sites = siteRepository.findByStatus(StatusEnum.INDEXED);
                if (sites.isEmpty()) {
                    return SearchResponse.error("Нет проиндексированных сайтов");
                }
            }

            List<String> queryLemmas = extractLemmasFromQuery(query);

            if (queryLemmas.isEmpty()) {
                return SearchResponse.error("По запросу не найдено значимых слов");
            }

            List<SearchResult> allResults = new ArrayList<>();

            for (SiteModel site : sites) {
                List<SearchResult> siteResults = searchInSite(site, queryLemmas, query);
                allResults.addAll(siteResults);
            }

            allResults.sort((a, b) -> Double.compare(b.getRelevance(), a.getRelevance()));

            int endIndex = Math.min(offset + limit, allResults.size());
            List<SearchResult> paginatedResults = allResults.stream()
                    .skip(offset)
                    .limit(limit)
                    .collect(Collectors.toList());

            SearchResponse response = SearchResponse.success(paginatedResults);
            response.setCount(allResults.size());

            return response;

        } catch (Exception e) {
            return SearchResponse.error(e.getMessage());
        }

    }

    private List<SearchResult> searchInSite(SiteModel site, List<String> queryLemmas, String originalQuery) {
        List<Lemma> foundLemmas = lemmaRepository.findBySiteAndLemmaIn(site, queryLemmas);

        if (foundLemmas.isEmpty()) {
            return Collections.emptyList();
        }

        long totalPages = pageRepository.count();
        List<Lemma> filteredLemmas = foundLemmas.stream()
                .filter(lemma -> {
                    double frequencyPercent = (double) lemma.getFrequency() / totalPages;
                    return frequencyPercent < MAX_FREQUENCY_PERCENT;
                })
                .sorted(Comparator.comparingInt(Lemma::getFrequency)) // Сортируем по возрастанию частоты
                .collect(Collectors.toList());

        if (filteredLemmas.isEmpty()) {
            return Collections.emptyList();
        }

        List<Page> pages = findPagesWithAllLemmas(site, filteredLemmas);

        if (pages.isEmpty()) {
            return Collections.emptyList();
        }

        Map<Page, Double> relevanceMap = calculateRelevance(pages, filteredLemmas);

        return pages.stream()
                .map(page -> {
                    SearchResult result = new SearchResult();
                    result.setSite(site.getUrl());
                    result.setSiteName(site.getName());
                    result.setUri(page.getPath());
                    result.setTitle(extractTitle(page.getContent()));
                    result.setSnippet(generateSnippet(page.getContent(), originalQuery));
                    result.setRelevance(relevanceMap.getOrDefault(page, 0.0));
                    return result;
                })
                .sorted((a, b) -> Double.compare(b.getRelevance(), a.getRelevance()))
                .collect(Collectors.toList());
    }

    private List<Page> findPagesWithAllLemmas(SiteModel site, List<Lemma> lemmas) {
        if (lemmas.isEmpty()) {
            return Collections.emptyList();
        }

        Lemma firstLemma = lemmas.get(0);
        List<Index> firstIndexes = indexRepository.findByLemma(firstLemma);

        Set<Integer> pageIds = firstIndexes.stream()
                .map(index -> index.getPage().getId())
                .collect(Collectors.toSet());

        for (int i = 1; i < lemmas.size() && !pageIds.isEmpty(); i++) {
            Lemma lemma = lemmas.get(i);
            List<Index> indexes = indexRepository.findByLemma(lemma);

            Set<Integer> lemmaPageIds = indexes.stream()
                    .map(index -> index.getPage().getId())
                    .collect(Collectors.toSet());

            pageIds.retainAll(lemmaPageIds);
        }
        return pageRepository.findAllById(pageIds);
    }

    private Map<Page, Double> calculateRelevance(List<Page> pages, List<Lemma> lemmas) {
        Map<Page, Double> relevanceMap = new HashMap<>();

        double maxAbsRelevance = 0.0;

        for (Page page : pages) {
            double absRelevance = 0.0;

            for (Lemma lemma : lemmas) {
                Index index = indexRepository.findByPageAndLemma(page, lemma);
                if (index != null) {
                    absRelevance += index.getRank();
                }
            }

            relevanceMap.put(page, absRelevance);
            maxAbsRelevance = Math.max(maxAbsRelevance, absRelevance);
        }

        if (maxAbsRelevance > 0) {
            for (Page page : pages) {
                double absRelevance = relevanceMap.get(page);
                double relativeRelevance = absRelevance / maxAbsRelevance;
                relevanceMap.put(page, relativeRelevance);
            }
        }

        return relevanceMap;
    }

    private List<String> extractLemmasFromQuery(String query) {
        Map<String, Integer> lemmasMap = new HashMap<>();
        String[] words = query.toLowerCase()
                .replaceAll("[^a-zA-Zа-яА-ЯёЁ\\s]", " ")
                .split("\\s+");

        for (String word : words) {
            if (word.length() < 2) {
                continue;
            }

            try {
                boolean isRussian = Pattern.matches("[а-яё]+", word);
                boolean isEnglish = Pattern.matches("[a-z]+", word);

                if (!isRussian && !isEnglish) {
                    continue;
                }

                LuceneMorphology morphology = isRussian ? russianMorphology : englishMorphology;
                List<String> normalForms = morphology.getNormalForms(word);

                List<String> morphInfo = morphology.getMorphInfo(word);
                if (isServiceWord(morphInfo)) {
                    continue;
                }

                if (!normalForms.isEmpty()) {
                    String lemma = normalForms.get(0);
                    lemmasMap.put(lemma, lemmasMap.getOrDefault(lemma, 0) + 1);
                }

            } catch (Exception e) {
                e.printStackTrace();
            }
        }

        return new ArrayList<>(lemmasMap.keySet());
    }

    private boolean isServiceWord(List<String> morphInfo) {
        String[] excludedTags = {"МЕЖД", "ПРЕДЛ", "СОЮЗ", "ЧАСТ", "МС"};

        for (String info : morphInfo) {
            for (String tag : excludedTags) {
                if (info.contains(tag)) {
                    return true;
                }
            }
        }
        return false;
    }

    private String extractTitle(String html) {
        try {
            Document doc = Jsoup.parse(html);
            String title = doc.title();
            return title != null && !title.isEmpty() ? title : "Без заголовка";
        } catch (Exception e) {
            return "Без заголовка";
        }
    }

    private String generateSnippet(String html, String query) {
        try {
            Document doc = Jsoup.parse(html);
            String text = doc.body().text();
            if (text.length() < 200) {
                return text;
            }

            String[] queryWords = query.toLowerCase().split("\\s+");

            int snippetStart = -1;
            for (String word : queryWords) {
                int index = text.toLowerCase().indexOf(word.toLowerCase());
                if (index > -1) {
                    snippetStart = Math.max(0, index - 100);
                    break;
                }
            }

            if (snippetStart == -1) {
                snippetStart = 0;
            }

            int snippetEnd = Math.min(text.length(), snippetStart + 200);
            String snippet = text.substring(snippetStart, snippetEnd);

            for (String word : queryWords) {
                if (word.length() > 2) {
                    String pattern = "(?i)(" + Pattern.quote(word) + ")";
                    snippet = snippet.replaceAll(pattern, "<b>$1</b>");
                }
            }

            if (snippetStart > 0) {
                snippet = "..." + snippet;
            }
            if (snippetEnd < text.length()) {
                snippet = snippet + "...";
            }
            return snippet;
        } catch (Exception e) {
            return "Не удалось сгенерировать сниппет";
        }
    }
}
