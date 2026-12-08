# Module Thống kê & Báo cáo – BlueMoon (Người 4)

Tài liệu mô tả kiến trúc, API, quy tắc nghiệp vụ và hướng dẫn sử dụng module **Thống kê & Báo cáo** trên nhánh `dev_mem4`.

---

## 1. Tổng quan & Tích hợp

Module Thống kê & Báo cáo (`com.bluemoon.statistics`) đọc dữ liệu từ các bảng hiện có của hệ thống (`fee_items`, `fee_collections`, `fee_payments`, `households`, `apartments`) mà không chỉnh sửa schema database hay phá vỡ code của các thành viên khác.

- **Backend package:** `com.bluemoon.statistics` (`controller`, `service`, `repository`, `dto`)
- **Base URL:** `/api/v1/statistics` (yêu cầu JWT; mọi tài khoản BQT đã đăng nhập đều có quyền xem thống kê và xuất báo cáo theo quy ước trong `SecurityConfig`)
- **Frontend route:** `/statistics` (`frontend/src/pages/StatisticsPage.jsx`, API client `frontend/src/api/statisticsApi.js`)

---

## 2. Cấu trúc file đã tạo / cập nhật

### Backend
- `backend/pom.xml`: Bổ sung `org.apache.poi:poi-ooxml` (`5.4.0`) để xuất file Excel `.xlsx`.
- `backend/src/main/java/com/bluemoon/statistics/dto/StatisticsDtos.java`: Các DTO request/response cho bộ lọc, tổng quan, theo tháng, theo loại phí, đợt đóng góp tự nguyện, bảng chi tiết phân trang.
- `backend/src/main/java/com/bluemoon/statistics/repository/StatisticsRepository.java`: Truy vấn JPQL read-only tách biệt trên `FeeItem`, `FeeCollection`, `FeePayment` (dùng `JOIN FETCH` tránh N+1 và không nhân bản số tiền khi join).
- `backend/src/main/java/com/bluemoon/statistics/service/StatisticsService.java`: Xử lý toàn bộ logic tổng hợp, bộ lọc thời gian kép, tách biệt phí bắt buộc vs tự nguyện, tìm kiếm/sắp xếp/phân trang.
- `backend/src/main/java/com/bluemoon/statistics/service/ReportExportService.java`: Xuất báo cáo Excel (`.xlsx` 2 sheet) và CSV (`.csv` UTF-8 BOM).
- `backend/src/main/java/com/bluemoon/statistics/controller/StatisticsController.java`: REST API endpoints.
- `backend/src/test/java/com/bluemoon/statistics/...`: Unit test cho `StatisticsService`, `ReportExportService` và `StatisticsController`.

### Frontend
- `frontend/package.json`: Bổ sung `recharts` (`^2.15.0`) cho biểu đồ tương tác.
- `frontend/src/api/statisticsApi.js`: Dùng lại instance `api` từ `authApi.js`, gọi các API thống kê và tải file Blob `.xlsx` / `.csv`.
- `frontend/src/pages/StatisticsPage.jsx`: Dashboard thống kê tổng quan, 4 biểu đồ Recharts, bảng theo loại phí, thống kê & chi tiết các đợt đóng góp tự nguyện, bảng báo cáo chi tiết (tìm kiếm, lọc, sắp xếp, phân trang), xuất Excel/CSV và in báo cáo.
- `frontend/src/App.jsx` & `frontend/src/components/Layout.jsx`: Gắn route `/statistics` vào `StatisticsPage`.

---

## 3. Danh sách API Backend

Tất cả endpoint đều hỗ trợ các tham số lọc chung:
`year`, `month`, `fromDate` (`YYYY-MM-DD`), `toDate` (`YYYY-MM-DD`), `category`, `feeItemId`, `keyword`, `dateMode` (`BILLING_PERIOD` | `PAYMENT_DATE`).

| Method | Endpoint | Mô tả |
|---|---|---|
| `GET` | `/api/v1/statistics/filters` | Lấy danh sách năm, loại phí động từ DB và danh sách khoản thu cho dropdown |
| `GET` | `/api/v1/statistics/overview` | Thống kê tổng quan (tổng phải thu, đã thu, còn thiếu, tỷ lệ thu, số hộ hoàn thành/1 phần/chưa đóng, tổng đóng góp tự nguyện) |
| `GET` | `/api/v1/statistics/monthly` | Tổng hợp theo từng tháng (`YYYY-MM`) để vẽ biểu đồ xu hướng và so sánh nhiều tháng |
| `GET` | `/api/v1/statistics/by-category` | Tổng hợp động theo từng loại phí (`SERVICE`, `MANAGEMENT`, `CONTRIBUTION`, và tự động nhận diện loại phí v2.0 như `PARKING`, `ELECTRICITY`, `WATER`, `INTERNET`) |
| `GET` | `/api/v1/statistics/voluntary-campaigns` | Danh sách các đợt đóng góp tự nguyện kèm số hộ tham gia, số lượt và tổng tiền nhận |
| `GET` | `/api/v1/statistics/voluntary-campaigns/{feeItemId}` | Chi tiết một đợt đóng góp và danh sách các hộ đã đóng góp |
| `GET` | `/api/v1/statistics/details` | Bảng báo cáo chi tiết có thêm `status`, `page`, `size`, `sortBy`, `sortDir` và `summary` tổng hợp toàn bộ kết quả khớp bộ lọc |
| `GET` | `/api/v1/statistics/export/excel` | Tải file báo cáo `.xlsx` đúng bộ lọc hiện tại (2 sheet: `Bao cao thu phi` và `Theo loai phi`) |
| `GET` | `/api/v1/statistics/export/csv` | Tải file báo cáo `.csv` (UTF-8 BOM) đúng bộ lọc hiện tại |

---

## 4. Quy tắc nghiệp vụ & Độ chính xác số liệu

1. **Tách biệt 2 chế độ thời gian (`dateMode`):**
   - `BILLING_PERIOD` *(Theo kỳ khoản thu)*: gom nhóm và lọc theo `billing_cycle` của `fee_items` (fallback sang `due_date` / `created_at` nếu `billing_cycle` không có dạng `YYYY-MM`).
   - `PAYMENT_DATE` *(Theo ngày thực tế nhận tiền)*: gom nhóm và lọc trực tiếp trên `fee_payments.paid_at`. Ví dụ khoản phí tháng 12 nhưng hộ nộp vào tháng 1 thì `BILLING_PERIOD` ghi nhận cho tháng 12, còn `PAYMENT_DATE` ghi nhận dòng tiền thực thu vào tháng 1.
2. **Không tính trùng khoản thu khi JOIN:** `fee_collections` và `fee_payments` được truy vấn riêng biệt theo root entity, không JOIN thẳng nhiều `fee_payments` vào phép cộng `amount_due`.
3. **Cộng dồn nhiều giao dịch & thanh toán một phần:** Nếu một hộ nộp nhiều lần cho cùng một khoản thu, các lần nộp trong `fee_payments` được cộng dồn chính xác và ghi nhận đúng phần đã nộp.
4. **Phân biệt phí bắt buộc và đóng góp tự nguyện:**
   - Phí bắt buộc (`billing_type != VOLUNTARY`) tính `totalDue`, `totalCollected`, `totalRemaining = max(0, totalDue - totalCollected)`, `collectionRate` và trạng thái hoàn thành nghĩa vụ của từng hộ (`completed`, `partial`, `unpaid`).
   - Khoản tự nguyện (`VOLUNTARY` / `CONTRIBUTION`) chỉ thống kê tổng tiền thực nhận, số lượt và số hộ tham gia; **không** tự đặt chỉ tiêu phải thu hay xem hộ chưa đóng tự nguyện là hộ nợ phí.
5. **An toàn chia cho 0 & dữ liệu rỗng:** Mọi phép tính tỷ lệ đều kiểm tra mẫu số `> 0`, trả về `0.0` khi không có dữ liệu.
6. **Sẵn sàng cho v2.0:** Thống kê theo loại phí đọc động `category` và `billing_type` từ database nên khi Người 5 tích hợp phí gửi xe, điện, nước, internet vào `fee_items` / `fee_collections`, module tự động thống kê được ngay.

---

## 5. Hướng dẫn chạy & kiểm thử

### Chạy unit test Backend
```powershell
cd backend
.\mvnw.cmd test
```

### Chạy Frontend
```powershell
cd frontend
npm install
npm run dev
```
Đăng nhập tại `http://localhost:5173` (ví dụ `admin` / `Admin@123`) và chọn mục **Thống kê & Báo cáo** trên thanh điều hướng bên trái (`/statistics`).
