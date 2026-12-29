package vn.sgunotice.repository;

import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.sgunotice.entity.FacultyEntity;

public interface FacultyRepository extends JpaRepository<FacultyEntity, UUID> {
  List<FacultyEntity> findAllByOrderByNameAscIdAsc();
}
