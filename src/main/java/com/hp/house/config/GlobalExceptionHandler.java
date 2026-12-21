package com.hp.house.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;

import java.util.HashMap;
import java.util.Map;

/**
 * 全局异常处理：把各种异常统一包装成 { success, message } JSON 返回，
 * 前端可以直接从 err.response.data.message 拿到可读的错误描述。
 */
@ControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /**
     * 前端传来的 JSON 反序列化失败（字段类型不对、空字符串给 LocalDate 等）→ 400。
     * 以前 Spring Boot 默认返回的 JSON 里 message 字段格式前端拿不到，
     * 现在手动包装成统一格式，前端能直接展示「手机号格式不正确（期望数字但收到了 ""）」。
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, Object>> handleJsonParse(HttpMessageNotReadableException e) {
        log.warn("JSON 反序列化失败: {}", e.getMessage());
        Map<String, Object> body = new HashMap<>();
        // 只取异常最外层的简洁描述，不带冗长的 Jackson trace
        String msg = e.getMessage();
        if (msg != null && msg.length() > 200) msg = msg.substring(0, 200) + "...";
        body.put("success", false);
        body.put("message", "请求体解析失败：" + msg);
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(body);
    }

    /**
     * 参数校验 / 业务校验抛 IllegalArgumentException → 400。
     */
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, Object>> handleIllegalArgument(IllegalArgumentException e) {
        Map<String, Object> body = new HashMap<>();
        body.put("success", false);
        body.put("message", e.getMessage());
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(body);
    }

    /**
     * 兜底：其他所有未捕获异常 → 500，但 message 不带堆栈，避免泄露。
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> handleOther(Exception e) {
        log.error("未捕获异常", e);
        Map<String, Object> body = new HashMap<>();
        body.put("success", false);
        body.put("message", "服务器内部错误，请稍后重试");
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(body);
    }
}