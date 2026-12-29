package vn.sgunotice.repository;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import vn.sgunotice.entity.CrawlRunEntity;

public interface CrawlRunRepository extends JpaRepository<CrawlRunEntity, UUID> {
  @Query(
      value =
          """
          SELECT DISTINCT ON (source_id) *
          FROM crawl_runs
          ORDER BY source_id, started_at DESC, id DESC
          """,
      nativeQuery = true)
  List<CrawlRunEntity> findLatestRunPerSource();

  List<CrawlRunEntity> findBySourceIdOrderByStartedAtDesc(UUID sourceId);
}
