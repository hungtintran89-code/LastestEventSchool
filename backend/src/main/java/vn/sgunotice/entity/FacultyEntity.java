package vn.sgunotice.entity;

import jakarta.persistence.*;
import java.util.UUID;

@Entity
@Table(name = "faculties")
public class FacultyEntity {
  @Id private UUID id;

  @Column(name = "faculty_key", nullable = false, length = 64)
  private String facultyKey;

  @Column(nullable = false, columnDefinition = "text")
  private String name;

  protected FacultyEntity() {}

  public UUID getId() {
    return id;
  }

  public String getFacultyKey() {
    return facultyKey;
  }

  public String getName() {
    return name;
  }
}
