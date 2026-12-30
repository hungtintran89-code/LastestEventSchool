package vn.sgunotice.repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.sgunotice.entity.AnnouncementEntity;

public interface AnnouncementRepository extends JpaRepository<AnnouncementEntity, UUID> {
  @Query(
      value =
          """
          SELECT a.* FROM announcements a JOIN sources s ON s.id=a.source_id
          WHERE a.hidden_at IS NULL AND a.first_seen_at <= :snapshotAt
            AND a.has_drl IS TRUE AND a.drl_status='CLASSIFIED' AND a.drl_input_hash=a.content_hash
            AND (CAST(:sourceId AS uuid) IS NULL OR a.source_id=CAST(:sourceId AS uuid))
            AND (:commonOnly=false OR s.university_wide)
            AND (:hasFaculties=false OR (:includeCommon=true AND s.university_wide) OR EXISTS
              (SELECT 1 FROM source_faculties sf WHERE sf.source_id=s.id AND sf.faculty_id IN (:facultyIds)))
            AND (:hasCursor=false OR (coalesce(a.published_at,a.first_seen_at),a.id)<(:displayTime,:cursorId))
          ORDER BY coalesce(a.published_at,a.first_seen_at) DESC,a.id DESC LIMIT :limit
          """,
      nativeQuery = true)
  List<AnnouncementEntity> findDrlPage(
      @Param("sourceId") UUID sourceId,
      @Param("snapshotAt") Instant snapshotAt,
      @Param("commonOnly") boolean commonOnly,
      @Param("includeCommon") boolean includeCommon,
      @Param("hasFaculties") boolean hasFaculties,
      @Param("facultyIds") Collection<UUID> facultyIds,
      @Param("hasCursor") boolean hasCursor,
      @Param("displayTime") Instant displayTime,
      @Param("cursorId") UUID cursorId,
      @Param("limit") int limit);

  @Query(
      value =
          """
          SELECT a.* FROM announcements a
          WHERE a.hidden_at IS NULL AND a.first_seen_at <= :snapshotAt
            AND (CAST(:sourceId AS uuid) IS NULL OR a.source_id = CAST(:sourceId AS uuid))
            AND EXISTS (SELECT 1 FROM sources s WHERE s.id = a.source_id AND s.university_wide)
          ORDER BY coalesce(a.published_at,a.first_seen_at) DESC,a.id DESC LIMIT :limit
          """,
      nativeQuery = true)
  List<AnnouncementEntity> findFirstVisiblePageCommonOnly(
      @Param("sourceId") UUID sourceId,
      @Param("snapshotAt") Instant snapshotAt,
      @Param("limit") int limit);

  @Query(
      value =
          """
          SELECT a.* FROM announcements a
          WHERE a.hidden_at IS NULL AND a.first_seen_at <= :snapshotAt
            AND (CAST(:sourceId AS uuid) IS NULL OR a.source_id = CAST(:sourceId AS uuid))
            AND (coalesce(a.published_at,a.first_seen_at),a.id) < (:cursorDisplayTime,:cursorId)
            AND EXISTS (SELECT 1 FROM sources s WHERE s.id = a.source_id AND s.university_wide)
          ORDER BY coalesce(a.published_at,a.first_seen_at) DESC,a.id DESC LIMIT :limit
          """,
      nativeQuery = true)
  List<AnnouncementEntity> findNextVisiblePageCommonOnly(
      @Param("sourceId") UUID sourceId,
      @Param("snapshotAt") Instant snapshotAt,
      @Param("cursorDisplayTime") Instant cursorDisplayTime,
      @Param("cursorId") UUID cursorId,
      @Param("limit") int limit);

  @Query(
      value =
          """
          SELECT a.* FROM announcements a
          WHERE a.hidden_at IS NULL AND a.first_seen_at <= :snapshotAt
            AND (CAST(:sourceId AS uuid) IS NULL OR a.source_id = CAST(:sourceId AS uuid))
            AND EXISTS (SELECT 1 FROM sources s WHERE s.id = a.source_id AND
              (s.university_wide OR EXISTS (SELECT 1 FROM source_faculties sf
                WHERE sf.source_id = s.id AND sf.faculty_id IN (:facultyIds))))
          ORDER BY coalesce(a.published_at,a.first_seen_at) DESC,a.id DESC LIMIT :limit
          """,
      nativeQuery = true)
  List<AnnouncementEntity> findFirstVisiblePageByFaculties(
      @Param("facultyIds") Collection<UUID> facultyIds,
      @Param("sourceId") UUID sourceId,
      @Param("snapshotAt") Instant snapshotAt,
      @Param("limit") int limit);

  @Query(
      value =
          """
          SELECT a.* FROM announcements a
          WHERE a.hidden_at IS NULL AND a.first_seen_at <= :snapshotAt
            AND (CAST(:sourceId AS uuid) IS NULL OR a.source_id = CAST(:sourceId AS uuid))
            AND (coalesce(a.published_at,a.first_seen_at),a.id) < (:cursorDisplayTime,:cursorId)
            AND EXISTS (SELECT 1 FROM sources s WHERE s.id = a.source_id AND
              (s.university_wide OR EXISTS (SELECT 1 FROM source_faculties sf
                WHERE sf.source_id = s.id AND sf.faculty_id IN (:facultyIds))))
          ORDER BY coalesce(a.published_at,a.first_seen_at) DESC,a.id DESC LIMIT :limit
          """,
      nativeQuery = true)
  List<AnnouncementEntity> findNextVisiblePageByFaculties(
      @Param("facultyIds") Collection<UUID> facultyIds,
      @Param("sourceId") UUID sourceId,
      @Param("snapshotAt") Instant snapshotAt,
      @Param("cursorDisplayTime") Instant cursorDisplayTime,
      @Param("cursorId") UUID cursorId,
      @Param("limit") int limit);

  @Query(
      value =
          """
          SELECT a.* FROM announcements a
          WHERE a.hidden_at IS NULL AND a.first_seen_at <= :snapshotAt
            AND (CAST(:sourceId AS uuid) IS NULL OR a.source_id = CAST(:sourceId AS uuid))
            AND EXISTS (SELECT 1 FROM source_faculties sf
              WHERE sf.source_id = a.source_id AND sf.faculty_id IN (:facultyIds))
          ORDER BY coalesce(a.published_at,a.first_seen_at) DESC,a.id DESC LIMIT :limit
          """,
      nativeQuery = true)
  List<AnnouncementEntity> findFirstVisiblePageByFacultiesOnly(
      @Param("facultyIds") Collection<UUID> facultyIds,
      @Param("sourceId") UUID sourceId,
      @Param("snapshotAt") Instant snapshotAt,
      @Param("limit") int limit);

  @Query(
      value =
          """
          SELECT a.* FROM announcements a
          WHERE a.hidden_at IS NULL AND a.first_seen_at <= :snapshotAt
            AND (CAST(:sourceId AS uuid) IS NULL OR a.source_id = CAST(:sourceId AS uuid))
            AND (coalesce(a.published_at,a.first_seen_at),a.id) < (:cursorDisplayTime,:cursorId)
            AND EXISTS (SELECT 1 FROM source_faculties sf
              WHERE sf.source_id = a.source_id AND sf.faculty_id IN (:facultyIds))
          ORDER BY coalesce(a.published_at,a.first_seen_at) DESC,a.id DESC LIMIT :limit
          """,
      nativeQuery = true)
  List<AnnouncementEntity> findNextVisiblePageByFacultiesOnly(
      @Param("facultyIds") Collection<UUID> facultyIds,
      @Param("sourceId") UUID sourceId,
      @Param("snapshotAt") Instant snapshotAt,
      @Param("cursorDisplayTime") Instant cursorDisplayTime,
      @Param("cursorId") UUID cursorId,
      @Param("limit") int limit);

  Optional<AnnouncementEntity> findBySourceIdAndExternalId(UUID sourceId, String externalId);

  @Query(
      value =
          """
          SELECT * FROM announcements
          WHERE hidden_at IS NULL
            AND first_seen_at <= :snapshotAt
          ORDER BY coalesce(published_at, first_seen_at) DESC, id DESC
          LIMIT :limit
          """,
      nativeQuery = true)
  List<AnnouncementEntity> findFirstVisiblePage(
      @Param("snapshotAt") Instant snapshotAt, @Param("limit") int limit);

  @Query(
      value =
          """
          SELECT * FROM announcements
          WHERE hidden_at IS NULL
            AND first_seen_at <= :snapshotAt
            AND (coalesce(published_at, first_seen_at), id) < (:cursorDisplayTime, :cursorId)
          ORDER BY coalesce(published_at, first_seen_at) DESC, id DESC
          LIMIT :limit
          """,
      nativeQuery = true)
  List<AnnouncementEntity> findNextVisiblePage(
      @Param("snapshotAt") Instant snapshotAt,
      @Param("cursorDisplayTime") Instant cursorDisplayTime,
      @Param("cursorId") UUID cursorId,
      @Param("limit") int limit);

  @Query(
      value =
          """
          SELECT * FROM announcements
          WHERE hidden_at IS NULL
            AND source_id = :sourceId
            AND first_seen_at <= :snapshotAt
          ORDER BY coalesce(published_at, first_seen_at) DESC, id DESC
          LIMIT :limit
          """,
      nativeQuery = true)
  List<AnnouncementEntity> findFirstVisiblePageBySource(
      @Param("sourceId") UUID sourceId,
      @Param("snapshotAt") Instant snapshotAt,
      @Param("limit") int limit);

  @Query(
      value =
          """
          SELECT * FROM announcements
          WHERE hidden_at IS NULL
            AND source_id = :sourceId
            AND first_seen_at <= :snapshotAt
            AND (coalesce(published_at, first_seen_at), id) < (:cursorDisplayTime, :cursorId)
          ORDER BY coalesce(published_at, first_seen_at) DESC, id DESC
          LIMIT :limit
          """,
      nativeQuery = true)
  List<AnnouncementEntity> findNextVisiblePageBySource(
      @Param("sourceId") UUID sourceId,
      @Param("snapshotAt") Instant snapshotAt,
      @Param("cursorDisplayTime") Instant cursorDisplayTime,
      @Param("cursorId") UUID cursorId,
      @Param("limit") int limit);
}
