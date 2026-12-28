# crawler — Java library

`src/main/java` cho SPI/model/transport/adapter; `src/test/java` và resources cho parser, phân trang, an toàn mạng. M01 dựng module build được, M02 đóng contract, M04 hiện thực và đối chứng.

đã có `pom.xml` và package boundary, build thành library JAR trong reactor; chưa có SPI/adapter/parser Java và chưa có crawler test nghiệp vụ. không thêm test rỗng để tạo số lượng. [build local](../ops/local/README.md), [trạng thái](../progress/STATUS.md).

Python ở [tools/facebook_collector](../tools/facebook_collector/README.md) là baseline, không bị di chuyển/sửa trong M01. fallback nếu cần phải đáp ứng contract và không cắt mất bài dư; không coi CLI cũ giới hạn 5 bài là đã khớp mục tiêu mới.
