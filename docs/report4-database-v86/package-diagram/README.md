# Package Diagram của GCMB

Sơ đồ trình bày GCMB theo nhóm kỹ thuật từ React đến Spring Boot, PostgreSQL và các dịch vụ ngoài. Các khung lớn gom những package cùng vai trò. Tên Java đầy đủ có tiền tố `com.gcmb.backend`.

![GCMB Layered Application](GCMB-Package-Diagram.svg)

[Ảnh PNG để chèn báo cáo](GCMB-Package-Diagram.png) · [Bản draw.io chỉnh sửa được](GCMB-Package-Diagram.drawio)

| Nhóm | Package và vai trò |
| --- | --- |
| Presentation Layer | `routes` chọn trang theo URL. `layouts` và `shared` cung cấp bố cục và giao diện dùng chung. Trang và component trong `features` dùng các API client của tính năng. Client Axios ở `api/client.js` kết nối backend. |
| Services / API Layer | Các package `*.controller` nhận REST request tại `/api/v1`. Các package `*.dto` chứa kiểu dữ liệu trao đổi ở những tính năng sử dụng DTO. `CheckoutController` tiếp nhận webhook từ SePay. |
| Business Layer | Các package `auth`, `accounts`, `audit`, `branch`, `pricing`, `booking`, `inventory`, `workforce`, `finance` và `dashboard` là mười package ngang hàng của Spring Boot. Sơ đồ đặt các service nghiệp vụ của chúng ở cùng một lớp. |
| Data & Integration Layer | `*.repository` thực thi truy vấn PostgreSQL bằng `JdbcTemplate`. Flyway dùng tài nguyên `db/migration*` để cập nhật schema. Các lớp kết nối MISA, SMTP, lưu trữ và Gemini nằm trong các package service của tính năng tương ứng. |
| Cross-cutting | `auth.security` xử lý session và kiểm tra quyền ở lớp HTTP. `audit.service` ghi audit cho các thay đổi được theo dõi. `dashboard.cache` lưu kết quả truy vấn báo cáo và xử lý hết hiệu lực cache. |

Mũi tên nét đứt chỉ từ thành phần sử dụng tới thành phần được gọi hoặc được tham chiếu. Các đường từ người dùng, webhook và bộ lọc thể hiện hướng đi của yêu cầu. Những phụ thuộc được vẽ là các ví dụ tiêu biểu ở mức package.

- `CheckoutService` thuộc `booking.service` gọi `FoodOrderService` thuộc `inventory.service` để xử lý đơn F&B khi checkout. [CheckoutService](../../../backend/src/main/java/com/gcmb/backend/booking/service/CheckoutService.java)
- `DashboardController` và `FinancialController` có các đường đọc trực tiếp qua repository. Repository báo cáo dùng `dashboard.cache.ReportCache`. [DashboardController](../../../backend/src/main/java/com/gcmb/backend/dashboard/controller/DashboardController.java), [FinancialController](../../../backend/src/main/java/com/gcmb/backend/dashboard/controller/FinancialController.java), [DashboardRepository](../../../backend/src/main/java/com/gcmb/backend/dashboard/repository/DashboardRepository.java)
- PostgreSQL lưu 39 bảng nghiệp vụ vật lý trong `gcmb_store` ở migration V86. Backend truy cập qua các view `gcmb`. [Database 39 Tables Active](../../Database%2039%20Tables%20Active.md)

**Caption cho Report 4.** Layered package diagram of GCMB, showing React presentation, Spring Boot API and feature services, PostgreSQL access, and dependencies on cross-cutting packages and external providers.
