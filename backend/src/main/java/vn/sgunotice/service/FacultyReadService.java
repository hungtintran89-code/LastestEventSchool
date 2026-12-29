package vn.sgunotice.service;

import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.sgunotice.dto.FacultyView;
import vn.sgunotice.repository.FacultyRepository;

@Service
@Profile("!foundation")
public class FacultyReadService {
  private final FacultyRepository repository;

  public FacultyReadService(FacultyRepository repository) {
    this.repository = repository;
  }

  @Transactional(readOnly = true)
  public List<FacultyView> listFaculties() {
    return repository.findAllByOrderByNameAscIdAsc().stream()
        .map(f -> new FacultyView(f.getId(), f.getFacultyKey(), f.getName()))
        .toList();
  }

  @Transactional(readOnly = true)
  public void requireExists(UUID id) {
    if (id != null && !repository.existsById(id)) throw new FacultyNotFoundException();
  }

  @Transactional(readOnly = true)
  public void requireAllExist(Collection<UUID> ids) {
    if (ids == null || ids.isEmpty()) return;
    for (UUID id : ids) {
      if (id == null || !repository.existsById(id)) {
        throw new FacultyNotFoundException();
      }
    }
  }
}
