# GCMB Frontend

React frontend cho hệ thống GenZ Cinema & Music Box. Landing page được chuyển từ website tĩnh sang React component, giữ nguyên thiết kế, dữ liệu phòng, bảng giá, chi nhánh và các tương tác chính.

## Chạy dự án

```powershell
npm.cmd ci
npm.cmd start
```

`npm start` chạy backend Spring Boot và frontend React theo cấu hình trong `backend/.env`, xem mẫu `backend/.env.example`. Hãy bật PostgreSQL trước hoặc cấu hình launcher tự bật [cụm PostgreSQL local đã khôi phục](../docs/Local%20Database%20Reset%202026-11-13.md#khởi-động-cụm-dữ-liệu-đã-khôi-phục-trên-windows). Nhấn Ctrl+C để dừng Spring Boot và React. Cụm PostgreSQL được quản lý riêng và tiếp tục chạy.

Mở `http://localhost:3000/dang-nhap`. Frontend gọi `/api/v1` qua proxy tới backend cổng 8080. Lệnh báo lỗi nếu cổng 3000/8080 đang bị dùng, không tự chuyển sang 3001.

Khi chạy `npm start`, launcher truyền `-Dmaven.test.skip=true` cho Maven để bỏ qua cả biên dịch và chạy test backend. Các file test vẫn được giữ; chạy riêng `.\mvnw.cmd test` trong `backend/` khi cần kiểm thử. Cờ `-DskipTests` chỉ bỏ chạy test, vẫn biên dịch test nên không tránh được lỗi biên dịch trong các file này.

Nếu muốn chạy backend riêng trong IntelliJ, dùng `npm.cmd run start:frontend` cho phần React.

Khi chạy riêng bằng `start:frontend`, tạo `.env.local` nếu cần đổi backend. Lệnh chạy chung `npm start` luôn dùng proxy `/api/v1`:

```dotenv
REACT_APP_API_BASE_URL=http://localhost:8080/api/v1
```

## Kiểm tra

```powershell
npm.cmd test -- --watchAll=false
npm.cmd run build
```

## Cấu trúc

```text
src/
├── api/                  # Axios client và API services
├── assets/
│   ├── images/           # Ảnh giao diện
│   └── styles/           # CSS dùng chung
├── features/landing/
│   ├── components/       # Các section và dialog
│   ├── data/             # Phòng, chi nhánh, bảng giá
│   ├── hooks/            # Hiệu ứng trang
│   └── pages/            # Trang chủ
├── layouts/              # Bố cục public
├── routes/               # React Router
├── shared/               # Component và tiện ích dùng lại
├── App.js
└── index.js
```

Không đặt secret trong biến `REACT_APP_*` vì các biến này được đưa vào bundle trình duyệt.
