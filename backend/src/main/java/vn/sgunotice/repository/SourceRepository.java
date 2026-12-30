package vn.sgunotice.repository;

import jakarta.persistence.QueryHint;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;
import vn.sgunotice.entity.SourceEntity;

public interface SourceRepository extends JpaRepository<SourceEntity, UUID> {
  @Query(value = "select 1 from pg_advisory_xact_lock(60949, 1)", nativeQuery = true)
  @QueryHints(@QueryHint(name = "jakarta.persistence.query.timeout", value = "30000"))
  int acquireArchiveImportLock();

  Optional<SourceEntity> findBySourceKey(String sourceKey);

  List<SourceEntity> findAllByOrderByNameAscIdAsc();

  @Query(
      value = "SELECT s.* FROM sources s WHERE s.university_wide ORDER BY s.name ASC, s.id ASC",
      nativeQuery = true)
  List<SourceEntity> findCommonOnly();

  @Query(
      value =
          """
          SELECT s.* FROM sources s WHERE s.university_wide OR EXISTS
            (SELECT 1 FROM source_faculties sf WHERE sf.source_id=s.id AND sf.faculty_id IN (:facultyIds))
          ORDER BY s.name ASC,s.id ASC
          """,
      nativeQuery = true)
  List<SourceEntity> findForFaculties(@Param("facultyIds") Collection<UUID> facultyIds);

  @Query(
      value =
          """
          SELECT s.* FROM sources s WHERE EXISTS
            (SELECT 1 FROM source_faculties sf WHERE sf.source_id=s.id AND sf.faculty_id IN (:facultyIds))
          ORDER BY s.name ASC,s.id ASC
          """,
      nativeQuery = true)
  List<SourceEntity> findForFacultiesOnly(@Param("facultyIds") Collection<UUID> facultyIds);
}
