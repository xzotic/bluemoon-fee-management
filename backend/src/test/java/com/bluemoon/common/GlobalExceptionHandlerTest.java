package com.bluemoon.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bluemoon.auth.dto.AuthDtos.RegisterRequest;
import com.bluemoon.fee.dto.FeeDtos.FeeItemRequest;
import java.math.BigDecimal;
import java.util.Map;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;
import org.springframework.web.bind.MethodArgumentNotValidException;

/** Thông báo lỗi validation phải hiện tiếng Việt, kèm tên trường dễ hiểu. */
class GlobalExceptionHandlerTest {

    private static LocalValidatorFactoryBean validator;

    @BeforeAll
    static void setUp() {
        validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
    }

    @AfterAll
    static void tearDown() {
        validator.close();
    }

    @SuppressWarnings("unused")
    private void endpoint(Object body) {
    }

    private String messageFor(Object body) throws Exception {
        BeanPropertyBindingResult result = new BeanPropertyBindingResult(body, "body");
        validator.validate(body, result);
        MethodParameter param = new MethodParameter(
                GlobalExceptionHandlerTest.class.getDeclaredMethod("endpoint", Object.class), 0);
        Map<String, Object> response = new GlobalExceptionHandler()
                .handleValidation(new MethodArgumentNotValidException(param, result)).getBody();
        return (String) response.get("message");
    }

    @Test
    void registerErrorsAreInVietnamese() throws Exception {
        String message = messageFor(new RegisterRequest("ab", "123", "", "khong-phai-email", null));

        assertTrue(message.contains("Tên đăng nhập: độ dài phải từ 3 đến 50 ký tự"), message);
        assertTrue(message.contains("Mật khẩu: độ dài phải từ 6 đến 100 ký tự"), message);
        assertTrue(message.contains("Họ tên: không được để trống"), message);
        assertTrue(message.contains("Email: không đúng định dạng email"), message);
    }

    @Test
    void numberLimitsShowTheLimit() throws Exception {
        String tooLong = "x".repeat(121);
        String message = messageFor(new FeeItemRequest(tooLong, "SERVICE", "MANDATORY_AREA",
                new BigDecimal("-1"), null, null, null));

        assertTrue(message.contains("Tên: tối đa 120 ký tự"), message);
        assertTrue(message.contains("Đơn giá: phải từ 0 trở lên"), message);

        message = messageFor(new FeeItemRequest("Phí", "SERVICE", "MANDATORY_AREA",
                new BigDecimal("200000000"), null, null, null));
        assertEquals("Đơn giá: không được lớn hơn 100000000", message);
    }
}
