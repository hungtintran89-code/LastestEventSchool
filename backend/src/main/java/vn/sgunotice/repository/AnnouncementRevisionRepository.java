package vn.sgunotice.repository;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.sgunotice.entity.AnnouncementRevisionEntity;

public interface AnnouncementRevisionRepository
    extends JpaRepository<AnnouncementRevisionEntity, UUID> {
  List<AnnouncementRevisionEntity> findByAnnouncementIdOrderByRevisionNoAsc(UUID announcementId);

  @Query(
      "SELECT coalesce(max(r.revisionNo), 0) FROM AnnouncementRevisionEntity r WHERE r.announcementId = :announcementId")
  int findMaxRevisionNo(@Param("announcementId") UUID announcementId);
}
