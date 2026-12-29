# M02 — dependency và kiểm chứng

dependency mới theo BOM Spring Boot 4.2.1 đã ghim: JPA/Hibernate, Flyway và PostgreSQL JDBC. lấy qua Maven Central, strict checksum; nạp cache rồi quét Defender trước format/verify local. không cài repo scraping, không đổi Java/Node toàn máy.

- [Spring Boot initialization](https://docs.spring.io/spring-boot/how-to/data-initialization.html): dùng starter Flyway, Hibernate validate thay vì tự tạo schema.
- [Flyway PostgreSQL](https://documentation.red-gate.com/flyway/reference/database-driver-reference/postgresql-database): cần module `flyway-database-postgresql` riêng.
- [DataSource auto configuration](https://docs.spring.io/spring-boot/4.0/api/java/org/springframework/boot/jdbc/autoconfigure/DataSourceAutoConfiguration.html): profile foundation loại datasource để smoke M01 không phụ thuộc DB; profile data kiểm chứng JPA/Flyway thật.

image PostgreSQL 17 lấy từ `docker.io/library/postgres`, ghim digest trong toolchains. DB test dùng network/PGDATA tạm riêng, không host port, không volume sản xuất, không Docker socket trong JVM container. digest/origin không phải chứng nhận image hoàn toàn không có mã độc/CVE; chưa có full image vulnerability attestation.

fixtures chỉ là dữ liệu tổng hợp với domain `example.invalid`, không phải bài đăng SGU thật. log/audit tạm dưới `tests/reports/` hoặc file `.log` bỏ qua Git; kết quả cuối ghi `progress/evidence/` sau khi chạy thực tế.
