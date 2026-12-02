package edu.scu.lab.common;

import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.util.stream.Collectors;

/**
 * 统一异常出口。
 *
 * 关键设计：数据库触发器只能 SIGNAL SQLSTATE '45000' + 文本消息（见 SPEC-02 6.5.4），
 * 无法返回结构化错误码。因此这里解析消息前缀 BR-xx 并映射为业务错误码，
 * 使"数据库兜底"与"应用层提示"对外表现一致。
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(BizException.class)
    public ResponseEntity<ApiResponse<Object>> handleBiz(BizException e) {
        ErrorCode ec = e.getErrorCode();
        log.warn("[{}] 业务异常 {}: {}", TraceId.current(), ec.getCode(), e.getMessage());
        return ResponseEntity.status(ec.getStatus())
                .body(ApiResponse.error(ec.getCode(), e.getMessage(), e.getData()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResponse<Object>> handleValidation(MethodArgumentNotValidException e) {
        String detail = e.getBindingResult().getFieldErrors().stream()
                .map(f -> f.getField() + " " + f.getDefaultMessage())
                .collect(Collectors.joining("; "));
        return ResponseEntity.status(ErrorCode.PARAM_INVALID.getStatus())
                .body(ApiResponse.error(ErrorCode.PARAM_INVALID.getCode(),
                        "参数校验失败：" + detail, null));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiResponse<Object>> handleUnreadable(HttpMessageNotReadableException e) {
        return ResponseEntity.status(ErrorCode.PARAM_INVALID.getStatus())
                .body(ApiResponse.error(ErrorCode.PARAM_INVALID.getCode(),
                        "请求体格式错误", null));
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiResponse<Object>> handleAccessDenied(AccessDeniedException e) {
        return ResponseEntity.status(ErrorCode.FORBIDDEN.getStatus())
                .body(ApiResponse.error(ErrorCode.FORBIDDEN.getCode(),
                        ErrorCode.FORBIDDEN.getDefaultMessage(), null));
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ApiResponse<Object>> handleAuth(AuthenticationException e) {
        return ResponseEntity.status(ErrorCode.UNAUTHORIZED.getStatus())
                .body(ApiResponse.error(ErrorCode.UNAUTHORIZED.getCode(),
                        ErrorCode.UNAUTHORIZED.getDefaultMessage(), null));
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiResponse<Object>> handleIntegrity(DataIntegrityViolationException e) {
        String raw = deepestMessage(e);
        Translated t = translate(raw);
        log.warn("[{}] 数据完整性拦截: {}", TraceId.current(), raw);
        return ResponseEntity.status(t.code().getStatus())
                .body(ApiResponse.error(t.code().getCode(), t.message(), null));
    }

    /**
     * 路径/查询参数类型不匹配（例如 /api/users/abc/status）。
     * 不处理会落到兜底分支返回 500，把调用方的错误报成服务端故障。
     */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiResponse<Object>> handleTypeMismatch(MethodArgumentTypeMismatchException e) {
        return ResponseEntity.status(ErrorCode.PARAM_INVALID.getStatus())
                .body(ApiResponse.error(ErrorCode.PARAM_INVALID.getCode(),
                        "参数 " + e.getName() + " 类型不正确：" + e.getValue(), null));
    }

    /** 缺少必填查询参数，同样是调用方问题，归入 400。 */
    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ApiResponse<Object>> handleMissingParam(MissingServletRequestParameterException e) {
        return ResponseEntity.status(ErrorCode.PARAM_INVALID.getStatus())
                .body(ApiResponse.error(ErrorCode.PARAM_INVALID.getCode(),
                        "缺少必填参数：" + e.getParameterName(), null));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Object>> handleOther(Exception e) {
        log.error("[{}] 未捕获异常", TraceId.current(), e);
        return ResponseEntity.status(ErrorCode.SERVER_ERROR.getStatus())
                .body(ApiResponse.error(ErrorCode.SERVER_ERROR.getCode(),
                        ErrorCode.SERVER_ERROR.getDefaultMessage(), null));
    }

    private record Translated(ErrorCode code, String message) {
    }

    /**
     * 把数据库抛出的原始错误翻译成用户可读的业务错误。
     */
    private Translated translate(String raw) {
        if (raw == null) {
            return new Translated(ErrorCode.SERVER_ERROR, "数据操作失败");
        }
        int idx = raw.indexOf("BR-");
        if (idx >= 0) {
            String msg = raw.substring(idx).trim();
            if (msg.startsWith("BR-05")) {
                return new Translated(ErrorCode.SLOT_CONFLICT,
                        ErrorCode.SLOT_CONFLICT.getDefaultMessage());
            }
            if (msg.startsWith("BR-06")) {
                return new Translated(ErrorCode.STATE_CONFLICT, "该预约已终结，状态不可变更");
            }
            return new Translated(ErrorCode.BIZ_RULE, msg);
        }
        if (raw.contains("Duplicate entry")) {
            return new Translated(ErrorCode.DUPLICATE, "数据已存在（违反唯一约束）");
        }
        if (raw.contains("Check constraint")) {
            return new Translated(ErrorCode.BIZ_RULE, "数据不满足完整性约束（CHECK）");
        }
        if (raw.contains("foreign key constraint")) {
            return new Translated(ErrorCode.BIZ_RULE, "存在关联数据，操作被拒绝（外键约束）");
        }
        if (raw.contains("Data truncation") || raw.contains("Out of range")) {
            return new Translated(ErrorCode.PARAM_INVALID, "字段取值超出允许范围");
        }
        return new Translated(ErrorCode.SERVER_ERROR, "数据操作失败");
    }

    private String deepestMessage(Throwable e) {
        Throwable cur = e;
        String msg = e.getMessage();
        while (cur.getCause() != null) {
            cur = cur.getCause();
            if (cur.getMessage() != null) {
                msg = cur.getMessage();
            }
        }
        return msg;
    }
}
