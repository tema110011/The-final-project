package searchengine.repositoryes;

import org.springframework.data.jpa.repository.JpaRepository;
import searchengine.model.SiteModel;
import searchengine.model.StatusEnum;

import java.util.List;
import java.util.Optional;

public interface SiteRepository extends JpaRepository<SiteModel, Integer> {
    Optional<SiteModel> findByUrl(String url);
    List<SiteModel> findByStatus(StatusEnum status);
}
