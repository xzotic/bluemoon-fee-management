# Module v2.0 – Phí gửi xe, điện, nước, internet (Người 5)

Package `com.bluemoon.extras` · URL `/api/v1/vehicles`, `/api/v1/vehicles/parking-fees`, `/api/v1/utilities` · Frontend `/extras` · Bảng mới: `vehicles`.

## 1. Quyết định thiết kế (cần nhớ để bảo vệ)

| Quyết định | Lý do |
|---|---|
| Chỉ thêm **một bảng** `vehicles`. Điện/nước/internet **không có bảng riêng**. | Số tiền điện/nước/internet chỉ là "hộ X phải nộp N đồng cho khoản thu Y". Đúng là cái `fee_collections` đã lưu. Thêm bảng nữa sẽ thành hai nơi lưu cùng một thứ. |
| Mỗi khoản v2.0 là một dòng `fee_items` (ví dụ "Phí gửi xe tháng 11/2026"), mỗi hộ một dòng `fee_collections`. | Luồng thu tiền của Người 3 (`/fee-collections/{id}/pay`), lịch sử nộp và thống kê của Người 4 chạy ngay mà **không phải sửa code của họ**. |
| `category` mới: `PARKING`, `ELECTRICITY`, `WATER`, `INTERNET`. `billing_type` mới: `PER_VEHICLE`, `MANUAL`. | Cột là `VARCHAR`, không có ràng buộc DB, nên không đổi schema. `MANDATORY_AREA` là "theo m²" nên không dùng lại được. |
| Module của tôi **tự tạo `FeeItem`** qua `FeeItemRepository` (không qua `FeeItemService`). | `FeeItemService.validate` chỉ cho phép 3 category cũ, nên không tạo được `PARKING` qua API của Người 3. Dùng repository thì không phải sửa module của họ. |
| Giá xe là hằng số trong `ExtraFeeRules` (70.000 và 1.200.000). | Đề bài cố định giá; một chỗ duy nhất để sửa. |
| Sinh phí gửi xe **chạy lại an toàn** (idempotent). | Hộ mới đăng ký xe giữa tháng thì chạy lại: hộ chưa nộp được cập nhật số tiền, hộ đã có thanh toán không bị đổi (không được đổi số tiền dưới chân khoản đã thu). |

## 2. Bảng `vehicles`

| Cột | Kiểu | Ghi chú |
|---|---|---|
| id | BIGINT PK | tự tăng |
| household_id | BIGINT NOT NULL | FK → `households.id` |
| vehicle_type | VARCHAR(20) | `MOTORBIKE` hoặc `CAR` |
| license_plate | VARCHAR(20) UNIQUE | lưu in hoa, bỏ khoảng trắng thừa; một biển số chỉ đăng ký một lần |
| created_at | TIMESTAMP | mặc định `CURRENT_TIMESTAMP` |

Đã thêm vào `database/schema.sql`, kèm `database/migrations/2026-12-06-vehicles.sql` cho ai không muốn reset DB.

## 3. API

Đọc (GET): mọi tài khoản đã đăng nhập. Ghi (POST/PUT/DELETE): chỉ `BQT_ADMIN` (quy tắc thêm trong `SecurityConfig`).

| Method | Path | Mô tả |
|---|---|---|
| GET | `/vehicles?householdId&vehicleType&keyword` | Danh sách xe, tìm theo biển số, chủ hộ, mã phòng |
| GET | `/vehicles/{id}` | Một xe |
| POST | `/vehicles` | Đăng ký xe (409 nếu trùng biển số) |
| PUT | `/vehicles/{id}` | Sửa xe |
| DELETE | `/vehicles/{id}` | Xóa xe |
| GET | `/vehicles/parking-fees/preview` | Mỗi hộ phải đóng bao nhiêu theo xe hiện có (không lưu gì) |
| POST | `/vehicles/parking-fees/generate` | Body `{billingCycle:"2026-11", dueDate?}`: tạo khoản thu tháng + dòng phải nộp cho từng hộ có xe |
| GET | `/utilities/bills?utilityType&billingCycle` | Bảng nhập: mọi hộ, kèm số tiền đã nhập nếu có |
| PUT | `/utilities/bills` | Body `{utilityType, billingCycle, dueDate?, entries:[{householdId, amount}]}`: lưu số tiền các hộ |
| DELETE | `/vehicles/parking-fees?billingCycle` | Xóa khoản phí gửi xe của tháng cùng dòng phải nộp của mọi hộ. 404 nếu chưa có, 409 nếu có hộ đã nộp tiền |
| DELETE | `/utilities/bills?utilityType&billingCycle` | Như trên, cho điện/nước/internet của một tháng (đồng thời xóa chỉ số công tơ của tháng đó) |
| GET | `/utilities/tariffs?utilityType` | Biểu giá bậc thang, VAT và phí môi trường của điện hoặc nước |
| GET | `/utilities/meter-readings?utilityType&billingCycle` | Bảng chỉ số của mọi hộ; chỉ số cũ tự lấy từ tháng trước |
| PUT | `/utilities/meter-readings` | Body `{utilityType, billingCycle, dueDate?, entries:[{householdId, previousIndex?, currentIndex}]}`: lưu chỉ số, tự tính tiền và tạo khoản thu |

**Quy tắc xóa khoản thu của tháng:** làm trọn gói hoặc không làm gì. Nếu có ít nhất một hộ đã nộp tiền (hoặc khoản thu đã có lịch sử thanh toán) thì trả 409 và **không xóa gì cả**, vì thanh toán là bằng chứng đối soát. Khi chưa ai nộp, hệ thống xóa các dòng `fee_collections` của khoản thu rồi xóa `fee_items`. Logic nằm ở `ExtraFeeItemProvider.removeIfUnpaid`, dùng chung cho gửi xe và điện/nước/internet.

### Điện và nước tính theo chỉ số công tơ

Điện và nước được tính như hóa đơn thật: BQT nhập **chỉ số mới** của từng hộ, hệ thống lấy **chỉ số cũ** từ tháng trước (hộ nhập lần đầu thì nhập chỉ số đầu kỳ), tính tiêu thụ rồi tính tiền theo **biểu giá bậc thang**. Mỗi bậc chỉ tính cho phần tiêu thụ nằm trong bậc đó, sau đó cộng VAT và phí bảo vệ môi trường (nếu có). Internet không có công tơ nên vẫn nhập số tiền, có nút điền một mức cước chung cho mọi hộ.

- Biểu giá nằm trong DB: `utility_settings` (đơn vị, VAT, phí môi trường), `utility_tariffs` (các bậc), chỉ số đã lưu nằm trong `meter_readings`. Phép tính ở `TieredPricing` (không phụ thuộc Spring, có test), giao diện tính thử cùng công thức để hiện số tiền ngay khi gõ, còn số lưu là số do server tính.
- Biểu giá điện: Quyết định 2892/QĐ-BCT, 5 bậc, hiệu lực từ 01/11/2026 (1.901 / 2.289 / 2.894 / 3.456 / 3.844 đồng/kWh, chưa VAT). Ví dụ 300 kWh = 708.400đ, cộng VAT 8% = 765.072đ.
- **Biểu giá nước trong dữ liệu mẫu chỉ là số minh họa.** Mỗi địa phương có biểu giá riêng, hãy sửa theo thông báo của đơn vị cấp nước.
- **VAT điện 8% chỉ áp dụng đến hết 31/12/2026.** Khi thuế đổi, sửa bằng SQL (chưa có màn hình sửa biểu giá):

```sql
UPDATE utility_settings SET vat_percent = 10 WHERE utility_type = 'ELECTRICITY';
UPDATE utility_tariffs SET unit_price = 3900 WHERE utility_type = 'ELECTRICITY' AND tier_no = 5;
```

- Hộ đã nộp tiền thì khóa chỉ số (báo cảnh báo, không đổi). Nếu sửa chỉ số làm tiêu thụ về 0 và hộ chưa nộp thì khoản thu của hộ đó bị xóa. Chỉ số mới nhỏ hơn chỉ số cũ bị từ chối.
- Database cũ chạy `database/migrations/2026-12-07-meter-readings.sql` (có thể chạy lại nhiều lần).

## 4. Luồng chính

```mermaid
sequenceDiagram
    actor BQT as BQT_ADMIN
    participant UI as ExtrasPage
    participant PC as ParkingFeeController
    participant PS as ParkingFeeService
    participant FP as ExtraFeeItemProvider
    participant DB as MySQL
    BQT->>UI: Chọn tháng 2026-11, bấm "Sinh phí gửi xe"
    UI->>PC: POST /vehicles/parking-fees/generate
    PC->>PS: generate(request, username)
    PS->>DB: đọc vehicles, gom theo hộ (xe máy ×70.000 + ô tô ×1.200.000)
    PS->>FP: findOrCreate(PARKING, "2026-11")
    FP->>DB: fee_items (tạo nếu chưa có)
    PS->>DB: fee_collections: tạo mới / cập nhật hộ chưa nộp / bỏ qua hộ đã nộp
    PS-->>UI: created, updated, unchanged, skippedHasPayments
    Note over BQT,DB: Thu tiền: màn Fees & Collection của Người 3 (pay) – không phải code của tôi
```

```mermaid
classDiagram
    class VehicleController
    class ParkingFeeController
    class UtilityController
    class VehicleService
    class ParkingFeeService
    class UtilityBillService
    class ExtraFeeItemProvider
    class ExtraFeeRules
    class Vehicle
    class FeeItem
    class FeeCollection
    class Household
    VehicleController --> VehicleService
    ParkingFeeController --> ParkingFeeService
    UtilityController --> UtilityBillService
    ParkingFeeService --> ExtraFeeItemProvider
    UtilityBillService --> ExtraFeeItemProvider
    VehicleService ..> ExtraFeeRules
    ParkingFeeService ..> ExtraFeeRules
    UtilityBillService ..> ExtraFeeRules
    Vehicle "*" --> "1" Household
    FeeCollection "*" --> "1" FeeItem
    FeeCollection "*" --> "1" Household
    ExtraFeeItemProvider ..> FeeItem : tạo / tìm
```

## 5. Giải thích code theo file

- `entity/Vehicle.java` – ánh xạ bảng `vehicles`. `household` là `@ManyToOne(LAZY)`; `createdAt` để `insertable=false` vì DB tự điền giá trị mặc định (giống `FeeItem`).
- `repository/VehicleRepository.java` – `search` dùng `JOIN FETCH` để lấy luôn hộ và căn hộ trong một câu truy vấn (tránh N+1); tham số `NULL` nghĩa là "không lọc", cùng mẫu với `FeeCollectionRepository`.
- `service/ExtraFeeRules.java` – hằng số (giá xe, tên category) và các hàm kiểm tra (`vehicleType`, `utilityType`, `billingCycle`, `licensePlate`). Dữ liệu sai thì ném `ResponseStatusException` 400, `GlobalExceptionHandler` biến thành JSON `{status, message}`.
- `service/ExtraFeeItemProvider.java` – "tìm hoặc tạo" khoản thu của tháng. Tìm theo (category, billing_cycle) nên mỗi loại phí mỗi tháng chỉ có một khoản.
- `service/VehicleService.java` – CRUD xe: chuẩn hóa biển số, chặn trùng (409), kiểm tra hộ tồn tại (404).
- `service/ParkingFeeService.java` – `tally()` gom xe theo hộ (giữ thứ tự tầng, phòng); `generate()` so với `fee_collections` hiện có để quyết định tạo mới / cập nhật / giữ nguyên / bỏ qua.
- `service/UtilityBillService.java` – `list()` trả mọi hộ (để làm bảng nhập); `save()` bỏ qua dòng để trống hoặc bằng 0, báo lỗi nếu một hộ xuất hiện hai lần, cảnh báo (không báo lỗi) khi hộ đã nộp tiền mà số tiền bị đổi.
- `controller/*` – chỉ nhận request, gọi service, trả `ResponseEntity`; `@Valid` kiểm tra DTO; `authentication.getName()` là người thao tác.
- `SecurityConfig` – thêm 4 dòng: POST/PUT/PATCH/DELETE trên `/api/v1/vehicles/**` và `/api/v1/utilities/**` yêu cầu `BQT_ADMIN`.
- Frontend: `api/extrasApi.js` dùng lại axios `api` của `authApi.js`; `pages/ExtrasPage.jsx` có 3 tab; nút ghi chỉ hiện khi `user.role === "BQT_ADMIN"`.

## 6. Việc cần thống nhất với bạn khác (trước khi mở PR)

- **Người 1:** duyệt thêm 4 dòng trong `SecurityConfig`, bảng `vehicles` trong `schema.sql`, và đổi route `/extras` trong `App.jsx`. Cả nhóm phải reset DB (hoặc chạy file migration).
- **Người 3:** trang Fees đang chỉ biết 3 category và 2 loại thanh toán nên khoản của tôi hiện nhãn thô (`PARKING`, `PER_VEHICLE`). Đề nghị thêm nhãn và **không cho sửa/xóa** các khoản `PARKING|ELECTRICITY|WATER|INTERNET` ngay trên trang đó (sửa sẽ bị `validate` từ chối). Nút "Sinh danh sách" chỉ hiện cho `MANDATORY_AREA` nên không ảnh hưởng.
- **Người 4:** `StatisticsService.CATEGORY_LABELS` chưa có 4 category mới nên hiện mã thô; thêm nhãn "Phí gửi xe", "Tiền điện", "Tiền nước", "Internet". Các khoản này được tính là khoản bắt buộc (`billing_type` khác `VOLUNTARY`).
- **Người 2:** xóa hộ còn xe sẽ bị FK chặn (409 chung). Nếu muốn thông báo rõ hơn, kiểm tra `vehicles` trước khi xóa.

## 7. Câu hỏi hay gặp khi bảo vệ

**Vì sao không tạo bảng cho điện, nước, internet?** Vì dữ liệu cần lưu (hộ nào, khoản nào, bao nhiêu, đã nộp chưa) đã nằm trong `fee_collections`; thêm bảng sẽ trùng dữ liệu và buộc phải sửa luồng thu tiền.

**Hộ có 2 xe máy và 1 ô tô đóng bao nhiêu?** 2 × 70.000 + 1 × 1.200.000 = 1.340.000 đ/tháng.

**Chạy "Sinh phí gửi xe" hai lần có bị trùng không?** Không. `UNIQUE(fee_item_id, household_id)` ở DB và logic tìm theo khoản + hộ ở service. Hộ chưa nộp được cập nhật theo số xe mới; hộ đã có thanh toán giữ nguyên.

**Sao không cập nhật số tiền của hộ đã nộp?** Số tiền đã thu và lịch sử `fee_payments` phải khớp với `amount_due`; đổi số tiền sau khi đã thu sẽ làm sai sổ sách.

**Xóa một xe thì phí tháng đã sinh có đổi không?** Không; chỉ lần sinh sau mới tính theo xe mới.

**Vì sao chỉ BQT_ADMIN được ghi?** Theo quy ước nhóm: ai đăng nhập cũng xem được, chỉ admin sửa dữ liệu; thu tiền thì mọi thành viên làm được (qua module Người 3).

**Vì sao `unit_price` của khoản gửi xe là 0?** Số tiền phụ thuộc loại xe và số xe của từng hộ, không có một đơn giá chung; số tiền thật nằm ở `fee_collections.amount_due`.

## 8. Kiểm thử thủ công (dùng dữ liệu mẫu)

1. Đăng nhập `admin`. Tab *Phương tiện*: thấy 4 xe của hộ P0501 và P0502.
2. Đăng ký thêm 1 xe máy cho P0502; thử đăng ký lại cùng biển số: phải báo trùng.
3. Tab *Phí gửi xe*: bảng cho P0501 = 1.340.000 đ, P0502 = 140.000 đ. Bấm sinh cho tháng 2026-12: "tạo 2 hộ". Bấm lần nữa: "giữ nguyên 2".
4. Vào *Fees & Collection*, thu tiền một hộ rồi quay lại sinh lại: hộ đã nộp được giữ nguyên.
5. Tab *Điện, nước, internet*: nhập số tiền cho P0501, lưu, rồi vào trang thu phí để nộp. Sửa lại số tiền sau khi đã nộp: có cảnh báo, số tiền không đổi.
6. Đăng nhập `thukyc1` (BQT_MEMBER): chỉ xem được, không có nút ghi; gọi API ghi trực tiếp phải trả 403.

Chạy test: `cd backend && ./mvnw test` (lớp mới: `VehicleServiceTest`, `ParkingFeeServiceTest`, `UtilityBillServiceTest`).
