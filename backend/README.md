# backend — Spring Boot

Spring Boot 4.2.1, Java target 21, Maven parent tại root. `Application` chỉ cung cấp Actuator health tối thiểu; chưa DB, feed REST, job hoặc Telegram. [lệnh build/chạy và profile](../ops/local/README.md), [kết quả kiểm chứng](../progress/STATUS.md).

test tại `src/test/java`: chạy app trên port ngẫu nhiên và gọi HTTP thật để kiểm tra health/readiness, bảo đảm env/beans không được expose. cấu hình mặc định bind `127.0.0.1`; `prod` vẫn cần chỉ định bind address tường minh khi chạy container.

M01 scaffold/CI, M02 schema/contract, M03 import/REST, M05 sync/scheduling/Redis, M07 Telegram. migration thuộc `src/main/resources/db/migration/`; test nghiệp vụ và DB integration ở module này. kiểm thử xuyên hệ thống xem [tests](../tests/README.md).

backend phụ thuộc crawler library qua contract, không để crawler phụ thuộc ngược BE/DB. một JVM giai đoạn đầu, job HTTP nguồn không chạy trong request sinh viên.
