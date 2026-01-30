package searchengine.services.Lemma;

import searchengine.model.SiteModel;
import java.util.Set;

public interface LemmaService {
    Set<String> collectLemmas(String text, Set<String> map, SiteModel siteModel);
    String clearHtml(String html);
}
