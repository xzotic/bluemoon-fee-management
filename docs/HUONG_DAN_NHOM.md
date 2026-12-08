# HƯỚNG DẪN CHO THÀNH VIÊN NHÓM – BTL BlueMoon

> File này dành cho thành viên nhóm **và AI trợ lý của họ**. Hãy đọc phần A (chung) và đúng phần của mình (B1–B5) trước khi code.
> Đặt file này trong repo tại `docs/HUONG_DAN_NHOM.md`.

---

## A. Bối cảnh chung

### A1. Bài toán
Chung cư BlueMoon (30 tầng: tầng 1 là kiot, 4 tầng đế, 24 tầng nhà ở, 1 penthouse) do Ban quản trị (BQT) quản lý. Hiện BQT thu phí thủ công bằng sổ giấy và Excel nên kém hiệu quả. Cần xây phần mềm web cho BQT quản lý thu phí và cư dân.

**Các loại phí:**
- **Phí dịch vụ** – bắt buộc, theo tháng, tính theo diện tích căn hộ (đ/m²/tháng; khoảng 2.500 – 16.500 đ/m²).
- **Phí quản lý** – bắt buộc, theo tháng, tính theo diện tích (từ 7.000 đ/m²).
- **Khoản đóng góp** (quỹ vì người nghèo, quỹ biển đảo, từ thiện…) – thu theo đợt, **tự nguyện**, số tiền do hộ tự quyết.
- **v2.0:** phí gửi xe (xe máy 70.000đ/xe/tháng, ô tô 1.200.000đ/xe/tháng, theo phương tiện đã đăng ký) và điện, nước, internet (BQT thu hộ theo thông báo của công ty cung cấp).

**Phạm vi v1.0:** quản lý khoản thu, quản lý thu phí theo hộ, tra cứu/tìm kiếm, thống kê cơ bản, quản lý căn hộ và nhân khẩu (biến động nhân khẩu, tạm vắng, tạm trú), đăng nhập, thông tin cá nhân, đổi mật khẩu. **Mọi chức năng chỉ dùng được sau khi BQT đăng nhập.**

**Luồng nghiệp vụ chính:** Đăng ký tài khoản → Tạo khoản thu → Thu phí → Thống kê các khoản đóng góp.

### A2. Công nghệ
Spring Boot 4 (Java 21) + Spring Security + JPA, JWT, ReactJS 18 + Vite + Axios, MySQL 8.

### A3. Hiện đã có gì (Người 1 đã làm)
- Khung dự án backend và frontend chạy được; README hướng dẫn cài đặt.
- Đăng ký, đăng nhập (JWT), xem/sửa hồ sơ, đổi mật khẩu.
- `database/schema.sql` đã có sẵn các bảng: `users`, `apartments`, `households`, `residents`, `fee_items`, `fee_collections`, và `seed.sql` có dữ liệu mẫu (tài khoản `admin` / `Admin@123`).

Các giá trị đang dùng trong dữ liệu mẫu (hãy dùng nhất quán, đừng tự đặt tên khác):
- `users.role`: `BQT_ADMIN`, `BQT_MEMBER`
- `apartments.apartment_type`: `RESIDENTIAL`, `KIOT`
- `residents.residency_status`: `THUONG_TRU`, `TAM_TRU` (thêm `TAM_VANG` nếu cần)
- `fee_items.category`: `SERVICE`, `MANAGEMENT`, `CONTRIBUTION`
- `fee_items.billing_type`: `MANDATORY_AREA` (bắt buộc, tính theo m²), `VOLUNTARY` (tự nguyện)
- `fee_collections.status`: `UNPAID`, `PAID` (thêm `PARTIAL` nếu cho nộp từng phần)

### A4. Bắt đầu làm việc (làm theo thứ tự)
1. Đọc `README.md` ở thư mục gốc, cài môi trường và chạy được cả backend lẫn frontend, đăng nhập được bằng `admin`.
2. `git checkout develop && git pull`, rồi tạo nhánh `feature/<module>-<tên>`.
3. Làm module của mình (mục B), đẩy nhánh lên và mở **Pull Request vào `develop`**. Cần ít nhất 1 người review.
4. Không push thẳng vào `main` hoặc `develop`. Commit bằng **tài khoản GitHub của chính mình** (điểm cá nhân dựa vào lịch sử commit).

### A5. Quy ước code (bắt buộc để ghép được với nhau)
- **Backend:** mỗi module một package `com.bluemoon.<module>` với các lớp con `controller / service / repository / entity / dto`, theo đúng mẫu của `com.bluemoon.auth`. URL dạng `/api/v1/<module>` (ví dụ `/api/v1/households`). Kiểm tra dữ liệu vào bằng `@Valid` như trong `AuthDtos.java`.
- **Lưu ý package:** Spring chỉ quét package chứa class main. Class main là `com.bluemoon.BluemoonApplication` (nằm ở package gốc nên quét được mọi module). Đừng di chuyển nó.
- **Quyền truy cập:** mọi endpoint (trừ login/register) cần JWT. Riêng **tạo/sửa/xóa khoản thu chỉ `BQT_ADMIN` được làm** (đề bài không nêu phân quyền nên đây là quy ước của nhóm). Quy tắc này đã cấu hình sẵn trong `SecurityConfig` cho URL `/api/v1/fee-items/**`, vì vậy Người 3 phải đặt đúng URL này; frontend ẩn nút thêm/sửa/xóa khi `user.role !== "BQT_ADMIN"`. Xem khoản thu và ghi nhận nộp tiền thì mọi tài khoản đã đăng nhập đều làm được. Lấy username đang đăng nhập bằng `authentication.getName()`.
- **Database:** sửa/thêm bảng trong `database/schema.sql` (và dữ liệu mẫu trong `seed.sql`). Entity phải khớp **chính xác** tên cột và kiểu dữ liệu vì backend đang để `ddl-auto=validate`. Khi đổi schema phải báo cả nhóm trong Pull Request để mọi người reset DB (lệnh trong README, mục Contributing).
- **Frontend:** thêm file API trong `src/api/` và **dùng lại** đối tượng axios `api` export từ `authApi.js` (đã tự gắn token). Trang đặt trong `src/pages/`, thêm route trong `App.jsx` và bọc bằng `<ProtectedRoute>`.
- **Không bao giờ commit:** `application-local.properties`, file `.env`, mật khẩu, `node_modules/`, `target/`.
- Mỗi người phải **hiểu và giải thích được code của mình** khi bảo vệ ngày 21/12, vì mỗi thành viên được chấm riêng.

### A6. Mốc thời gian
| Ngày | Việc |
|---|---|
| 29/11 – 1/12 | Chốt thiết kế bảng và API của module mình, setup môi trường |
| 2/12 – 9/12 | Code module |
| 10/12 – 12/12 | Ghép, test tích hợp, sửa lỗi |
| 13/12 | Hoàn thiện báo cáo, quay video |
| **14/12** | **Nộp báo cáo (Teams), link git (form), video giới thiệu** |
| 18/12 | Hạn nhận xét bài nhóm khác |
| **21/12** | **Nộp báo cáo in, bảo vệ (đánh giá từng thành viên)** |

### A7. Phần báo cáo mỗi người phải viết cho module của mình
Mô tả chức năng, use case, sơ đồ lớp, sơ đồ tuần tự cho luồng chính, thiết kế bảng. Gửi cho Người 1 để ghép vào báo cáo chung.

---

## B. Nhiệm vụ từng người

### B1. Người 1 – Team Lead, Tài khoản và Hệ thống
**Đã làm:** khung dự án, đăng ký/đăng nhập, hồ sơ, đổi mật khẩu.
**Còn lại:** review Pull Request; tạo issues cho cả nhóm; tài liệu kiến trúc và ERD tổng; tạo menu/layout chung cho frontend; ghép báo cáo và tổng hợp bảng phân công, điểm tự đánh giá từng người; nộp bài.

### B2. Người 2 – Cư dân và Căn hộ
**Mục tiêu:** quản lý thông tin căn hộ, hộ gia đình, nhân khẩu và biến động nhân khẩu; tra cứu/lọc để BQT cung cấp thông tin cho cơ quan chức năng.
**Bảng đã có:** `apartments`, `households`, `residents`. Cần thêm bảng ghi lại biến động (ví dụ `residency_changes`: người nào, loại tạm trú/tạm vắng/chuyển đi/chuyển đến, từ ngày, đến ngày, lý do).
**Cần làm:**
- CRUD căn hộ (mã phòng, tầng, diện tích m², loại, chủ sở hữu).
- CRUD hộ gia đình (gắn với căn hộ, chủ hộ, SĐT, ngày chuyển đến).
- CRUD nhân khẩu trong hộ; thêm, tách, chuyển nhân khẩu; ghi nhận tạm trú, tạm vắng.
- Tìm kiếm và lọc (theo tên, mã phòng, tầng, tình trạng cư trú).
**Giao diện:** danh sách và form căn hộ, hộ, nhân khẩu; trang chi tiết hộ kèm danh sách nhân khẩu và lịch sử biến động.
**Phụ thuộc:** Người 3 cần dữ liệu `households` và `apartments.area_m2` của bạn để tính phí theo m², nên hãy làm API đọc danh sách hộ **sớm**.

### B3. Người 3 – Khoản thu và Thu phí (v1.0)
**Mục tiêu:** BQT tạo khoản thu, hệ thống sinh danh sách phải nộp cho từng hộ, ghi nhận việc nộp tiền.
**Bảng đã có:** `fee_items` (có `due_date`), `fee_collections` (unique theo khoản+hộ), `fee_payments`.
**Cần làm:**
- Tạo/sửa/xóa khoản thu (**chỉ BQT_ADMIN**, URL `/api/v1/fee-items`): phí dịch vụ và phí quản lý (bắt buộc, **số tiền = đơn giá × diện tích căn hộ**, theo tháng) và quỹ đóng góp (tự nguyện, theo đợt, hộ tự nhập số tiền).
- Sau khi tạo khoản thu bắt buộc, bấm “Sinh danh sách” (`POST /fee-items/{id}/generate-collections`) để sinh `fee_collections` cho từng hộ với `amount_due` đã tính; hộ đã có thì bỏ qua. Mỗi lần nộp tiền được lưu ở bảng `fee_payments` (đã làm xong, xem `com.bluemoon.fee`).
- Thu phí theo hộ: ghi nhận số tiền đã nộp, ngày nộp, người thu (`collected_by` là user đang đăng nhập), cập nhật trạng thái.
- Xem lịch sử nộp tiền của một hộ; tra cứu khoản thu theo tên/kỳ/loại.
**Giao diện:** danh sách và form khoản thu; màn thu phí (chọn hộ, thấy các khoản còn nợ, nhập số tiền); lịch sử nộp.
**Phụ thuộc:** cần `households` và `apartments` của Người 2. Người 4 thống kê dựa trên `fee_collections` của bạn, nên đừng đổi tên cột mà không báo.

### B4. Người 4 – Thống kê và Báo cáo
**Mục tiêu:** giúp BQT nắm hiện trạng thu phí.
**Cần làm (API chỉ đọc, dùng truy vấn tổng hợp trên `fee_collections`, `fee_items`, `households`):**
- Tổng thu theo khoản thu, theo tháng/đợt, theo loại phí.
- Danh sách hộ đã nộp và chưa nộp (kèm số tiền còn nợ) cho một khoản thu.
- Tổng số tiền phải thu và đã thu, tỷ lệ hoàn thành.
- Xuất hoặc xem báo cáo (bảng, có thể thêm CSV).
**Giao diện:** trang thống kê với bảng tổng hợp và biểu đồ (ví dụ thư viện `recharts`, thêm bằng `npm install recharts`).
**Phụ thuộc:** dữ liệu từ Người 3. Trong lúc chờ, dùng dữ liệu mẫu trong `seed.sql` để dựng giao diện và truy vấn.

### B5. Người 5 – Mở rộng v2.0, QA và Tài liệu
**Mục tiêu:** làm phần v2.0 (nếu giảng viên yêu cầu) và đảm bảo chất lượng chung.
**Cần làm:**
- **Phí gửi xe:** thêm bảng phương tiện (`vehicles`: hộ, loại xe `MOTORBIKE`/`CAR`, biển số). Phí tháng: xe máy 70.000đ, ô tô 1.200.000đ mỗi xe; tổng của hộ = cộng theo các xe đã đăng ký. Sinh khoản phải thu cho từng hộ theo tháng, tích hợp với luồng thu phí của Người 3.
- **Điện, nước, internet (thu hộ):** BQT nhập số tiền theo từng hộ mỗi tháng từ thông báo của nhà cung cấp, sau đó thu như các khoản khác.
- **QA:** kiểm thử toàn hệ thống (luồng Đăng ký → Tạo khoản thu → Thu phí → Thống kê), ghi lỗi dưới dạng GitHub Issues, bổ sung dữ liệu mẫu đủ để demo.
- **Tài liệu và demo:** quay video giới thiệu, hỗ trợ ghép báo cáo.
**Phụ thuộc:** phần v2.0 dựa vào `households` (Người 2) và `fee_items` / `fee_collections` (Người 3). Phối hợp với hai bạn đó về cách thêm loại phí mới trước khi code.

---

## C. Gợi ý prompt cho AI trợ lý
Khi dùng AI, hãy đính kèm file này, `README.md`, `database/schema.sql` và code mẫu `com.bluemoon.auth`, rồi ghi rõ:

> Tôi là Người X, phụ trách module Y trong dự án BlueMoon. Hãy đọc `docs/HUONG_DAN_NHOM.md` (phần A và B-X), `README.md`, `database/schema.sql` và package `com.bluemoon.auth` để nắm quy ước. Hãy làm module của tôi theo đúng cấu trúc và quy ước đó (package `com.bluemoon.<module>`, URL `/api/v1/<module>`, entity khớp schema, frontend dùng lại axios `api`), không sửa module của người khác, và giải thích code để tôi hiểu và trả lời được khi bảo vệ.
