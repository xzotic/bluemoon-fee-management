package com.bluemoon.common;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;
import java.util.stream.Collectors;

/**
 * Đổi exception thành JSON {"status": ..., "message": ...} để frontend hiện đúng lý do lỗi.
 * (Nếu không có lớp này, Spring giấu message của ResponseStatusException.)
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, Object>> handleStatus(ResponseStatusException ex) {
        String message = ex.getReason() != null ? ex.getReason() : ex.getStatusCode().toString();
        return ResponseEntity.status(ex.getStatusCode())
                .body(Map.of("status", ex.getStatusCode().value(), "message", message));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, Object>> handleValidation(MethodArgumentNotValidException ex) {
        String message = ex.getBindingResult().getFieldErrors().stream()
                .map(f -> fieldLabel(f.getField()) + ": " + messageFor(f))
                .collect(Collectors.joining("; "));
        return ResponseEntity.badRequest()
                .body(Map.of("status", 400, "message", message.isBlank() ? "Dữ liệu gửi lên không hợp lệ" : message));
    }

    // Tên trường hiển thị cho người dùng; trường trong danh sách (entries[0].amount) lấy phần cuối.
    private static final Map<String, String> FIELD_LABELS = Map.ofEntries(
            Map.entry("username", "Tên đăng nhập"), Map.entry("password", "Mật khẩu"),
            Map.entry("currentPassword", "Mật khẩu hiện tại"), Map.entry("newPassword", "Mật khẩu mới"),
            Map.entry("fullName", "Họ tên"), Map.entry("email", "Email"), Map.entry("phone", "Số điện thoại"),
            Map.entry("roomCode", "Mã phòng"), Map.entry("floorNumber", "Tầng"), Map.entry("areaM2", "Diện tích"),
            Map.entry("apartmentType", "Loại căn hộ"), Map.entry("ownerName", "Chủ sở hữu"),
            Map.entry("apartmentId", "Căn hộ"), Map.entry("headOfHousehold", "Chủ hộ"),
            Map.entry("householdId", "Hộ"), Map.entry("idNumber", "Số CCCD/CMND"),
            Map.entry("dateOfBirth", "Ngày sinh"), Map.entry("residencyStatus", "Tình trạng cư trú"),
            Map.entry("changeType", "Loại biến động"), Map.entry("fromDate", "Từ ngày"), Map.entry("reason", "Lý do"),
            Map.entry("name", "Tên"), Map.entry("category", "Loại"), Map.entry("billingType", "Hình thức thu"),
            Map.entry("unitPrice", "Đơn giá"), Map.entry("billingCycle", "Kỳ thu"), Map.entry("description", "Mô tả"),
            Map.entry("feeItemId", "Khoản thu"), Map.entry("amount", "Số tiền"), Map.entry("amountDue", "Số tiền"),
            Map.entry("note", "Ghi chú"), Map.entry("vehicleType", "Loại xe"), Map.entry("licensePlate", "Biển số"),
            Map.entry("utilityType", "Loại dịch vụ"), Map.entry("currentIndex", "Chỉ số mới"),
            Map.entry("previousIndex", "Chỉ số cũ"), Map.entry("vatPercent", "VAT (%)"),
            Map.entry("envFeePercent", "Phí môi trường (%)"), Map.entry("fromQty", "Từ"), Map.entry("toQty", "Đến"),
            Map.entry("entries", "Danh sách"), Map.entry("tiers", "Bậc giá"));

    private static String fieldLabel(String path) {
        String last = path.substring(path.lastIndexOf('.') + 1).replaceAll("\\[\\d+]$", "");
        return FIELD_LABELS.getOrDefault(last, last);
    }

    // Thông báo mặc định của Bean Validation là tiếng Anh, nên dịch theo loại ràng buộc.
    // @Pattern và @Past trong dự án đều tự ghi message tiếng Việt nên giữ nguyên.
    private static String messageFor(FieldError f) {
        Object[] args = f.getArguments() == null ? new Object[0] : f.getArguments();
        Object last = args.length > 1 ? args[args.length - 1] : null;
        String code = f.getCode() == null ? "" : f.getCode();
        return switch (code) {
            case "NotBlank", "NotEmpty", "NotNull" -> "không được để trống";
            case "Email" -> "không đúng định dạng email";
            case "Size" -> args.length >= 3 && !"0".equals(String.valueOf(args[2]))
                    ? "độ dài phải từ " + args[2] + " đến " + args[1] + " ký tự"
                    : "tối đa " + (args.length >= 2 ? args[1] : "?") + " ký tự";
            case "Min", "DecimalMin" -> "phải từ " + last + " trở lên";
            case "Max", "DecimalMax" -> "không được lớn hơn " + last;
            default -> f.getDefaultMessage();
        };
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<Map<String, Object>> handleIntegrity(DataIntegrityViolationException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of(
                "status", 409,
                "message", "Thao tác xung đột với dữ liệu hiện có (bản ghi vẫn đang được dùng, giá trị bị trùng hoặc quá dài)."));
    }
}
