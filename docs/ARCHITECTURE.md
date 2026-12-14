# Kiến trúc hệ thống Blue Moon

Tài liệu mô tả cách hệ thống được tổ chức: các tầng, các module, cơ sở dữ liệu, phân quyền và các quy tắc nghiệp vụ chính. Hướng dẫn cài đặt nằm trong `README.md`.

## 1. Tổng quan

```
Trình duyệt (React + Vite, cổng 5173)
        │  JSON qua HTTP, header Authorization: Bearer <JWT>
        ▼
API REST Spring Boot (cổng 8080), đường dẫn /api/v1/**
  controller → service → repository (Spring Data JPA)
        │
        ▼
MySQL (cơ sở dữ liệu bluemoon_db)
```

Backend chia ba tầng:

| Tầng | Vai trò |
|---|---|
| Controller | Nhận request, kiểm tra dữ liệu vào bằng `@Valid`, gọi service, trả JSON. |
| Service | Chứa toàn bộ quy tắc nghiệp vụ và giao dịch (`@Transactional`). |
| Repository | Truy vấn cơ sở dữ liệu qua Spring Data JPA và JPQL. |

Mỗi module là một package `com.bluemoon.<module>` có các thư mục con `controller`, `service`, `repository`, `entity`, `dto`. Điểm khởi chạy là `com.bluemoon.BluemoonApplication`.

Hibernate chạy với `ddl-auto=validate`: khi khởi động, backend kiểm tra các entity có khớp đúng với `database/schema.sql` không, và dừng lại nếu không khớp.

## 2. Các module

| Module | Package | Đường dẫn API | Trang frontend | Bảng dữ liệu |
|---|---|---|---|---|
| Tài khoản | `auth` | `/auth`, `/accounts` | `/login`, `/register`, `/profile`, `/accounts` | `users` |
| Căn hộ và nhân khẩu | `resident` | `/apartments`, `/households`, `/residents` | `/residents` | `apartments`, `households`, `residents`, `residency_changes` |
| Khoản thu và thu phí | `fee` | `/fee-items`, `/fee-collections` | `/fees` | `fee_items`, `fee_collections`, `fee_payments` |
| Thống kê và báo cáo | `statistics` | `/statistics` | `/statistics` | chỉ đọc các bảng phí |
| Dịch vụ v2.0 | `extras` | `/vehicles`, `/vehicles/parking-fees`, `/utilities` | `/extras/vehicles`, `/extras/parking`, `/extras/utilities` | `vehicles`, `utility_settings`, `utility_tariffs`, `meter_readings` |
| Dùng chung | `common` | – | – | – |

`common.GlobalExceptionHandler` chuyển mọi lỗi thành JSON dạng `{ "status": ..., "message": ... }`. Frontend hiển thị trực tiếp nội dung `message` cho người dùng.

## 3. Frontend

| Thành phần | Vai trò |
|---|---|
| `auth/AuthContext` | Giữ thông tin người đang đăng nhập; lưu token trong `localStorage` (khóa `bluemoon_token`). |
| `auth/ProtectedRoute` | Chuyển về trang đăng nhập khi chưa đăng nhập. Hiện màn hình chờ duyệt khi tài khoản chưa được duyệt. |
| `components/Layout` | Thanh menu bên trái chia bốn nhóm (Quản lý, Tài chính, Dịch vụ, Hệ thống). Thanh trên cùng có menu người dùng (thông tin cá nhân, đăng xuất). Trên màn hình hẹp, menu thu vào một nút. |
| `api/*.js` | Mỗi module một file. Tất cả dùng chung một instance axios, tự gắn token vào mỗi request. |
| `pages/*` | Mỗi trang ứng với một mục trong menu. |

Biểu đồ thống kê vẽ bằng Recharts.

## 4. Sơ đồ quan hệ dữ liệu

Cơ sở dữ liệu có 12 bảng.

```mermaid
erDiagram
    users ||--o{ users : "reviewed_by"
    users ||--o{ fee_items : "created_by"
    users ||--o{ fee_collections : "collected_by"
    users ||--o{ fee_payments : "collected_by"
    apartments ||--o{ households : "có"
    households ||--o{ residents : "gồm"
    residents ||--o{ residency_changes : "lịch sử"
    households ||--o{ fee_collections : "phải nộp"
    fee_items ||--o{ fee_collections : "sinh ra"
    fee_collections ||--o{ fee_payments : "được nộp qua"
    households ||--o{ vehicles : "đăng ký"
    households ||--o{ meter_readings : "chỉ số"

    users {
        bigint id PK
        varchar username UK
        varchar password_hash
        varchar full_name
        varchar email UK
        varchar phone
        varchar status
        bigint reviewed_by FK
        timestamp reviewed_at
        boolean is_active
        timestamp created_at
        timestamp updated_at
    }
    apartments {
        bigint id PK
        varchar room_code UK
        int floor_number
        decimal area_m2
        varchar apartment_type
        varchar owner_name
    }
    households {
        bigint id PK
        bigint apartment_id FK
        varchar head_of_household
        varchar phone
        date move_in_date
    }
    residents {
        bigint id PK
        bigint household_id FK
        varchar full_name
        varchar id_number
        date date_of_birth
        varchar residency_status
        varchar note
    }
    residency_changes {
        bigint id PK
        bigint resident_id FK
        varchar change_type
        date from_date
        date to_date
        varchar reason
        varchar recorded_by
        timestamp created_at
    }
    fee_items {
        bigint id PK
        varchar name
        varchar category
        varchar billing_type
        decimal unit_price
        varchar billing_cycle
        varchar description
        date due_date
        bigint created_by FK
        timestamp created_at
    }
    fee_collections {
        bigint id PK
        bigint fee_item_id FK
        bigint household_id FK
        decimal amount_due
        decimal amount_paid
        varchar status
        timestamp paid_at
        bigint collected_by FK
    }
    fee_payments {
        bigint id PK
        bigint collection_id FK
        decimal amount
        timestamp paid_at
        bigint collected_by FK
        varchar note
    }
    vehicles {
        bigint id PK
        bigint household_id FK
        varchar vehicle_type
        varchar license_plate UK
        timestamp created_at
    }
    utility_settings {
        varchar utility_type PK
        varchar unit
        decimal vat_percent
        decimal env_fee_percent
        varchar note
    }
    utility_tariffs {
        bigint id PK
        varchar utility_type
        int tier_no
        decimal from_qty
        decimal to_qty
        decimal unit_price
    }
    meter_readings {
        bigint id PK
        bigint household_id FK
        varchar utility_type
        varchar billing_cycle
        decimal previous_index
        decimal current_index
        decimal consumption
        decimal amount
        timestamp created_at
    }
```

**Ràng buộc duy nhất:**
- `fee_collections(fee_item_id, household_id)`: mỗi hộ chỉ có một dòng phải nộp cho mỗi khoản thu.
- `meter_readings(household_id, utility_type, billing_cycle)`: mỗi hộ có một chỉ số cho mỗi loại dịch vụ mỗi tháng.
- `utility_tariffs(utility_type, tier_no)`: mỗi bậc giá chỉ xuất hiện một lần.

## 5. Xác thực và phân quyền

### Xác thực
`POST /api/v1/auth/login` trả về một JWT.

`SecurityConfig` có một bộ lọc chạy trên mọi request:
1. đọc header `Authorization`;
2. kiểm tra token bằng `JwtService`;
3. đọc trạng thái tài khoản từ cơ sở dữ liệu.

Vì trạng thái được đọc lại ở mỗi request, việc duyệt hay từ chối có hiệu lực ngay, kể cả với token đã cấp trước đó.

Mật khẩu được lưu dưới dạng chuỗi băm BCrypt.

### Phân quyền
Hệ thống không chia vai trò: mọi tài khoản đã duyệt dùng được mọi chức năng.

| Trạng thái | Quyền |
|---|---|
| `PENDING` (mới đăng ký) | Đăng nhập, xem và sửa hồ sơ của mình (`/api/v1/auth/**`). Mọi API khác trả về 403; giao diện hiện màn hình chờ duyệt. |
| `APPROVED` | Toàn bộ chức năng, kể cả duyệt tài khoản khác. |
| `REJECTED` | Như `PENDING`, nhưng màn hình báo tài khoản đã bị từ chối. Tài khoản đã duyệt có thể duyệt lại sau. |

Request không có token hoặc token không hợp lệ nhận 401.

Hai quy tắc về duyệt tài khoản:
- không ai tự duyệt hoặc tự từ chối tài khoản của mình;
- không thể từ chối tài khoản đã duyệt cuối cùng, để Ban quản trị không bao giờ tự khóa mình khỏi hệ thống.

## 6. Quy tắc nghiệp vụ

### Khoản thu
| Loại (`category`) | Cách tính (`billing_type`) | Quy tắc |
|---|---|---|
| `SERVICE` – phí dịch vụ | `MANDATORY_AREA` | 2.500 – 16.500 đ/m²/tháng; mỗi tháng chỉ một khoản. |
| `MANAGEMENT` – phí quản lý | `MANDATORY_AREA` | Từ 7.000 đ/m²/tháng; mỗi tháng chỉ một khoản. |
| `CONTRIBUTION` – đóng góp | `VOLUNTARY` | Hộ tự quyết số tiền. Kỳ có thể là tháng, quý (`2026-Q4`), năm hoặc để trống. |
| `PARKING` – gửi xe | `PER_VEHICLE` | Xe máy 70.000 đ, ô tô 1.200.000 đ mỗi xe mỗi tháng. |
| `ELECTRICITY`, `WATER` | `MANUAL` | Tính từ chỉ số công tơ theo giá bậc thang (mục 7). |
| `INTERNET` | `MANUAL` | Nhập số tiền cho từng hộ. |

- **Khoản bắt buộc theo diện tích:** `amount_due = unit_price × area_m2`. Bấm *Sinh danh sách* (`POST /fee-items/{id}/generate-collections`) để tạo dòng phải nộp cho mọi hộ.
- **Khóa khoản thu:** khi đã có hộ được lập khoản phải nộp, loại phí và đơn giá không sửa được và khoản thu không xóa được (409). Khoản phải nộp đã có lần nộp tiền cũng không xóa được.

### Thu phí
- Trạng thái của một khoản phải nộp: `UNPAID`, `PARTIAL`, `PAID`.
- Mỗi lần nộp là một dòng trong `fee_payments`; `fee_collections.amount_paid` bằng tổng các lần nộp.
- Nộp quá số còn thiếu bị từ chối (400).

### Nhân khẩu
- **Loại căn hộ:** `RESIDENTIAL`, `KIOT`, `PENTHOUSE`. Số tầng từ 1 đến 30.
- **Trạng thái cư trú:** `THUONG_TRU`, `TAM_TRU`, `TAM_VANG`.
- **Biến động:** `POST /residents/{id}/changes` ghi một biến động (`TAM_TRU`, `TAM_VANG`, `TRO_VE`, `CHUYEN_DEN`, `CHUYEN_DI`, `KHAC`) và cập nhật trạng thái hiện tại của nhân khẩu. `TRO_VE` và `CHUYEN_DEN` đưa nhân khẩu về `THUONG_TRU`.

## 7. Dịch vụ v2.0

Phí gửi xe, điện, nước và internet không có bảng thu tiền riêng. Mỗi loại phí của mỗi tháng là một dòng trong `fee_items`; số tiền từng hộ phải nộp nằm trong `fee_collections`.

Nhờ vậy, việc thu tiền, lịch sử nộp và thống kê dùng lại nguyên các chức năng của module `fee` và `statistics`. `ExtraFeeItemProvider` tìm hoặc tạo khoản thu theo cặp (loại phí, tháng), nên mỗi loại phí mỗi tháng chỉ có một khoản.

### Gửi xe
- Biển số được chuẩn hóa (in hoa, bỏ khoảng trắng thừa). Mỗi biển số chỉ đăng ký một lần (409 nếu trùng).
- `GET /vehicles/parking-fees/preview` cho xem trước số tiền của từng hộ mà không lưu gì.
- `POST /vehicles/parking-fees/generate` có thể chạy lại an toàn:
  - hộ chưa nộp được cập nhật theo số xe hiện tại;
  - hộ đã có lần nộp tiền được giữ nguyên.
- Ví dụ: hộ có 2 xe máy và 1 ô tô nộp 2 × 70.000 + 1.200.000 = 1.340.000 đ/tháng.

### Điện và nước
- **Chỉ số:** Ban quản trị nhập chỉ số mới; chỉ số cũ lấy tự động từ tháng trước. Chỉ số mới nhỏ hơn chỉ số cũ bị từ chối.
- **Cách tính (`TieredPricing`):**
  - mỗi bậc chỉ tính cho phần tiêu thụ nằm trong bậc đó;
  - sau đó cộng VAT và phí bảo vệ môi trường;
  - giao diện tính thử theo cùng công thức để hiện số tiền ngay khi gõ, nhưng số được lưu là số do server tính.
- **Biểu giá điện mẫu:** 5 bậc (1.901 / 2.289 / 2.894 / 3.456 / 3.844 đ/kWh, chưa VAT), VAT 8%. Ví dụ 300 kWh là 708.400 đ, cộng VAT thành 765.072 đ.
- **Biểu giá nước mẫu:** chỉ là số minh họa.
- **Sửa biểu giá:** cả điện và nước sửa được trên giao diện (nút *Sửa biểu giá*, `PUT /utilities/tariffs`).
- **Khóa chỉ số:**
  - chỉ số của hộ đã nộp tiền bị khóa;
  - một tháng bị khóa khi tháng sau đã có chỉ số, vì chỉ số cũ của tháng sau lấy từ tháng này.

### Xóa khoản thu của một tháng
`DELETE /vehicles/parking-fees` và `DELETE /utilities/bills` xóa trọn gói hoặc không xóa gì:
- nếu có ít nhất một hộ đã nộp tiền, trả về 409, vì lần nộp tiền là chứng từ cần đối soát;
- nếu chưa hộ nào nộp, xóa các dòng phải nộp rồi xóa khoản thu.

## 8. Thống kê

Module `statistics` chỉ đọc dữ liệu, không ghi vào bảng nào.

### Hai cách xem theo thời gian (`dateMode`)
| Chế độ | Gom số liệu theo | Hiển thị |
|---|---|---|
| `BILLING_PERIOD` – theo kỳ khoản thu | Kỳ của khoản thu (`billing_cycle`) | Phải thu, đã thu, còn thiếu, tỷ lệ thu, số hộ đã nộp đủ / nộp một phần / chưa nộp |
| `PAYMENT_DATE` – theo ngày thực thu | Ngày tiền thực sự được nộp (`fee_payments.paid_at`) | Chỉ số liệu tiền đã thu |

Ví dụ: phí tháng 12 được nộp vào tháng 1 thì được tính vào tháng 12 ở chế độ thứ nhất và vào tháng 1 ở chế độ thứ hai.

Một khoản đóng góp ghi theo quý được tính vào tháng cuối của quý khi xem theo kỳ khoản thu.

### Quy tắc tính
- **Phí bắt buộc và đóng góp được tính riêng:**
  - phí bắt buộc có số phải thu, số còn thiếu và tỷ lệ thu;
  - khoản đóng góp chỉ thống kê tổng tiền nhận, số lượt và số hộ tham gia; hộ không đóng góp không bị tính là nợ.
- **Không tính trùng:** `fee_collections` và `fee_payments` được truy vấn riêng, nên một khoản phải nộp có nhiều lần nộp không bị cộng `amount_due` nhiều lần.
- **Không lỗi khi thiếu dữ liệu:** mọi phép chia kiểm tra mẫu số trước; khi không có dữ liệu, tỷ lệ là 0.
- **Tự nhận loại phí mới:** loại phí được đọc trực tiếp từ dữ liệu, nên phí gửi xe, điện, nước, internet được thống kê mà không phải sửa module.

### Xuất báo cáo
- Excel (`.xlsx`, hai sheet, viết bằng Apache POI).
- CSV (UTF-8 có BOM để Excel đọc đúng tiếng Việt).

Cả hai dùng đúng bộ lọc đang chọn trên màn hình.

## 9. Luồng nghiệp vụ chính

```mermaid
sequenceDiagram
    actor BQT as Ban quản trị
    participant UI as Frontend
    participant API as Backend
    participant DB as MySQL
    BQT->>UI: Đăng ký tài khoản
    UI->>API: POST /auth/register
    API->>DB: users (PENDING)
    Note over BQT,DB: Một tài khoản đã duyệt chấp nhận: POST /accounts/{id}/approve
    BQT->>UI: Tạo khoản thu
    UI->>API: POST /fee-items
    BQT->>UI: Bấm "Sinh danh sách"
    UI->>API: POST /fee-items/{id}/generate-collections
    API->>DB: fee_collections cho mọi hộ (diện tích × đơn giá)
    BQT->>UI: Ghi nhận hộ nộp tiền
    UI->>API: POST /fee-collections/{id}/pay
    API->>DB: fee_payments, cập nhật amount_paid và status
    BQT->>UI: Xem thống kê, xuất Excel
    UI->>API: GET /statistics/..., /statistics/export/excel
    API->>DB: đọc fee_items, fee_collections, fee_payments
```

## 10. Kiểm thử

Backend có 126 ca kiểm thử đơn vị trong 18 lớp, viết bằng JUnit 5 và Mockito. Chạy bằng lệnh `./mvnw test` trong thư mục `backend` (Windows: `.\mvnw.cmd test`).

| Nhóm | Lớp kiểm thử |
|---|---|
| Tài khoản | `JwtServiceTest`, `AuthServiceTest`, `AccountServiceTest` |
| Nhân khẩu | `ApartmentServiceTest`, `HouseholdServiceTest`, `ResidentServiceTest` |
| Thu phí | `FeeItemServiceTest`, `FeeCollectionServiceTest` |
| Thống kê | `StatisticsServiceTest`, `StatisticsControllerTest`, `ReportExportServiceTest` |
| v2.0 | `VehicleServiceTest`, `ParkingFeeServiceTest`, `UtilityBillServiceTest`, `MeterReadingServiceTest`, `TieredPricingTest`, `ExtraFeeRemovalTest` |
| Dùng chung | `GlobalExceptionHandlerTest` |
