# Blue Moon – Phần mềm quản lý thu phí và cư dân chung cư

Ứng dụng web giúp Ban quản trị chung cư Blue Moon quản lý căn hộ, hộ gia đình, nhân khẩu, các khoản thu và việc nộp tiền của từng hộ, thay cho sổ giấy và bảng Excel đang dùng.

Bài tập lớn học phần *Nhập môn Công nghệ phần mềm*.

## Chức năng

### Phiên bản 1.0
- **Tài khoản:** đăng ký, đăng nhập (có nút hiện mật khẩu), sửa thông tin cá nhân, đổi mật khẩu. Tài khoản mới ở trạng thái *chờ duyệt* cho đến khi một tài khoản đã duyệt chấp nhận; tài khoản đã duyệt dùng được mọi chức năng. Không ai tự duyệt được tài khoản của mình.
- **Căn hộ và nhân khẩu:** quản lý căn hộ, hộ gia đình, nhân khẩu; ghi nhận biến động như tạm trú, tạm vắng. Tìm nhanh cư dân theo tên hoặc số phòng.
- **Khoản thu:**
  - Phí dịch vụ (2.500 – 16.500 đ/m²/tháng) và phí quản lý (từ 7.000 đ/m²/tháng) là bắt buộc, tính theo diện tích căn hộ.
  - Mỗi tháng chỉ có một khoản phí dịch vụ và một khoản phí quản lý, nên không hộ nào bị thu hai lần.
  - Khoản đóng góp (quỹ vì người nghèo, quỹ biển đảo…) là tự nguyện, có thể gắn với tháng, quý (`2026-Q4`), năm hoặc không gắn kỳ nào.
  - Khi đã có hộ được lập khoản phải nộp, loại phí và đơn giá không sửa được nữa.
- **Thu phí:** lập khoản phải nộp cho mọi hộ trong một bước (diện tích × đơn giá), ghi nhận nộp đủ hoặc nộp một phần, xem lịch sử nộp tiền, in giấy báo phí của từng hộ.
- **Tra cứu và thống kê:**
  - Tra cứu hộ, nhân khẩu và các lần nộp tiền.
  - Thống kê số đã thu và còn nợ theo tháng, theo loại phí và theo từng đợt đóng góp.
  - Hai cách xem: theo *kỳ khoản thu* hoặc theo *ngày thực thu*.
  - Xuất báo cáo ra Excel hoặc CSV.

### Phiên bản 2.0
- Phí gửi xe theo phương tiện đã đăng ký: xe máy 70.000 đ/tháng, ô tô 1.200.000 đ/tháng.
- Điện, nước tính theo chỉ số công tơ với giá bậc thang, cùng tiền internet, do Ban quản trị thu hộ nhà cung cấp. Bảng giá nước trong dữ liệu mẫu chỉ là ví dụ và sửa được trên giao diện.
- Tìm nhanh phương tiện và chỉ số công tơ theo tên chủ hộ hoặc số phòng.

## Công nghệ

| Thành phần | Công nghệ |
|---|---|
| Backend | Java 21, Spring Boot 4, Spring Security, Spring Data JPA |
| Xác thực | JWT |
| Frontend | React 18, React Router, Axios, Recharts, Vite |
| Cơ sở dữ liệu | MySQL 8 trở lên |
| Kiểm thử | JUnit 5, Mockito (126 ca kiểm thử) |

## Cài đặt và chạy

### Yêu cầu
- [Git](https://git-scm.com/)
- [JDK 21](https://adoptium.net/)
- [Node.js 18 trở lên](https://nodejs.org/) (khuyên dùng bản 20 LTS)
- [MySQL 8 trở lên](https://dev.mysql.com/downloads/mysql/)

Không cần cài Maven: Maven Wrapper có sẵn trong dự án sẽ tự tải ở lần chạy đầu.

### Bước 1. Tải mã nguồn
```bash
git clone https://github.com/xzotic/bluemoon-fee-management.git
cd bluemoon-fee-management
```

### Bước 2. Tạo cơ sở dữ liệu
Bật MySQL rồi chạy file tạo bảng và file dữ liệu mẫu:
```bash
mysql -u root -p < database/schema.sql
mysql -u root -p < database/seed.sql
```

Dữ liệu mẫu gồm:
- 39 căn hộ, 36 hộ, 110 nhân khẩu;
- các khoản thu và lần nộp tiền từ tháng 9 đến tháng 12/2026;
- 71 phương tiện và chỉ số điện nước.

Trên Windows PowerShell không dùng được toán tử `<`. Chạy từ thư mục gốc của dự án như sau:
```powershell
cmd /c "mysql -u root -p < database\schema.sql"
cmd /c "mysql -u root -p < database\seed.sql"
```
Hoặc dùng MySQL Workbench: *File > Open SQL Script*, chạy `schema.sql` trước rồi đến `seed.sql`.

### Bước 3. Cấu hình và chạy backend
Sao chép file cấu hình mẫu:
```bash
# macOS / Linux / Git Bash
cp backend/src/main/resources/application.properties.example backend/src/main/resources/application-local.properties
```
```powershell
# Windows PowerShell
copy backend\src\main\resources\application.properties.example backend\src\main\resources\application-local.properties
```

Mở `application-local.properties` và điền hai giá trị:
- mật khẩu MySQL của bạn;
- một chuỗi bí mật JWT bất kỳ, dài ít nhất 32 ký tự.

File này đã được Git bỏ qua, nên không bị đưa lên kho mã nguồn.

Chạy backend:
```bash
cd backend
./mvnw spring-boot:run -Dspring-boot.run.profiles=local
```
```powershell
# Windows PowerShell (cần giữ dấu ngoặc kép)
cd backend
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local"
```
Backend chạy tại `http://localhost:8080` khi console hiện dòng `Started BluemoonApplication`.

### Bước 4. Chạy frontend
Mở một cửa sổ terminal khác:
```bash
cd frontend
npm install
npm run dev
```
Mở trình duyệt tại `http://localhost:5173`.

### Bước 5. Đăng nhập
Mọi tài khoản mẫu đều dùng mật khẩu `Admin@123`:

| Tên đăng nhập | Trạng thái |
|---|---|
| `admin`, `thukyc1`, `ketoan` | Đã duyệt: dùng được toàn bộ chức năng |
| `nguoimoi`, `phamthuha` | Chờ duyệt: chỉ thấy màn hình chờ duyệt |
| `khongro` | Bị từ chối |

Tài khoản đăng ký mới cũng ở trạng thái chờ duyệt. Đăng nhập bằng `admin` rồi vào *Hệ thống → Duyệt tài khoản* để chấp nhận.

Dữ liệu mẫu có đủ tháng 9 đến tháng 11/2026. Phí gửi xe và chỉ số điện nước tháng 12 để trống để thử nhập.

### Chạy kiểm thử
```bash
cd backend
./mvnw test          # Windows: .\mvnw.cmd test
```
Kết quả mong đợi: `Tests run: 126, Failures: 0, Errors: 0`.

## Cấu trúc thư mục

```
.
├── backend/              API REST Spring Boot
│   └── src/main/java/com/bluemoon/
│       ├── auth              đăng nhập, tài khoản, duyệt tài khoản
│       ├── common            xử lý lỗi, cấu hình chung
│       ├── resident          căn hộ, hộ gia đình, nhân khẩu
│       ├── fee               khoản thu, thu phí
│       ├── statistics        thống kê, xuất báo cáo
│       └── extras            gửi xe, điện, nước, internet (v2.0)
├── frontend/             Ứng dụng React (src/pages, src/components, src/api)
├── database/
│   ├── schema.sql            tạo 12 bảng
│   ├── seed.sql              dữ liệu mẫu
│   └── migrations/           cập nhật CSDL cũ mà không mất dữ liệu
└── docs/                 ARCHITECTURE.md: kiến trúc và quy tắc nghiệp vụ
```

## Tóm tắt API

- Địa chỉ gốc: `http://localhost:8080/api/v1`.
- Trừ đăng ký và đăng nhập, mọi API cần header `Authorization: Bearer <token>` của tài khoản đã duyệt.
- Không có token thì trả về 401. Tài khoản chờ duyệt chỉ gọi được `/auth/*`; gọi API khác trả về 403.

| Nhóm | Đường dẫn chính |
|---|---|
| Xác thực | `POST /auth/register`, `POST /auth/login`, `GET /auth/me`, `PUT /auth/profile`, `PUT /auth/change-password` |
| Tài khoản | `GET /accounts`, `GET /accounts/pending-count`, `POST /accounts/{id}/approve`, `POST /accounts/{id}/reject` |
| Căn hộ, hộ, nhân khẩu | `/apartments`, `/households`, `/residents` (thêm, sửa, xóa, xem), `GET/POST /residents/{id}/changes` |
| Khoản thu | `/fee-items`, `POST /fee-items/{id}/generate-collections` |
| Thu phí | `GET /fee-collections`, `POST /fee-collections/{id}/pay`, `GET /fee-collections/{id}/payments`, `GET /fee-collections/history`, `GET /fee-collections/notice` |
| Thống kê | `GET /statistics/overview`, `/monthly`, `/by-category`, `/voluntary-campaigns`, `/details`, `/filters`, `/export/excel`, `/export/csv` |
| Gửi xe | `/vehicles`, `GET /vehicles/parking-fees/preview`, `POST /vehicles/parking-fees/generate` |
| Điện, nước, internet | `/utilities/bills`, `/utilities/meter-readings`, `/utilities/tariffs` |

Kiến trúc, sơ đồ dữ liệu và quy tắc nghiệp vụ xem `docs/ARCHITECTURE.md`.

## Xử lý sự cố

| Lỗi | Cách xử lý |
|---|---|
| `Access denied for user` | Kiểm tra tên đăng nhập và mật khẩu MySQL trong `application-local.properties`. |
| `Could not resolve placeholder 'app.jwt.secret'` | Chạy backend thiếu `-Dspring-boot.run.profiles=local`, hoặc chưa tạo file `application-local.properties`. |
| Lỗi kiểm tra schema khi khởi động | CSDL đã cũ. Chạy `DROP DATABASE IF EXISTS bluemoon_db;` rồi làm lại bước 2. |
| Cổng 8080 đã bị dùng | Tắt chương trình đang chiếm cổng, hoặc đổi `server.port` trong file local và tạo `frontend/.env.local` với `VITE_API_BASE_URL=http://localhost:<cổng>/api/v1`. |
| Sai phiên bản Java | `java -version` phải là 21. |
| Lỗi CORS trên trình duyệt | Mở ứng dụng đúng địa chỉ `http://localhost:5173`. |
| `./mvnw: Permission denied` | Chạy `chmod +x backend/mvnw`. |
| PowerShell báo `Unknown lifecycle phase ".run.profiles=local"` | Đặt tham số trong ngoặc kép: `"-Dspring-boot.run.profiles=local"`. |

## Quy trình làm việc nhóm

- Mỗi thành viên làm trên nhánh riêng (`dev_mem2` … `dev_mem5`) và mở Pull Request vào `main`.
- Một thành viên khác xem lại rồi mới gộp.
- Nhánh `main` luôn là bản ổn định; không ai đẩy thẳng lên `main`.
- Thay đổi cấu trúc bảng được ghi vào `database/schema.sql` và kèm một file trong `database/migrations/`.
