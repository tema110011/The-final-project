package searchengine.repositoryes;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import searchengine.model.Lemma;
import searchengine.model.SiteModel;

import java.util.List;
import java.util.Optional;

@Repository
public interface LemmaRepository extends JpaRepository<Lemma, Integer> {
    @Transactional
    Optional<Lemma> findBySiteAndLemma(SiteModel site, String lemma);
    List<Lemma> findBySiteAndLemmaIn(SiteModel site, List<String> lemmas);
    @Transactional
    void deleteBySite(SiteModel site);
    long countBySite(SiteModel site);
}
