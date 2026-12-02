package edu.scu.lab.common;

import lombok.Getter;
import org.springframework.http.HttpStatus;

/**
 * 业务错误码，与 SPEC-02 第 7.1.2 节的错误码表一一对应。
 */
@Getter
public enum ErrorCode {

    OK(0, HttpStatus.OK, "ok"),
    PARAM_INVALID(40001, HttpStatus.BAD_REQUEST, "参数校验失败"),
    UNAUTHORIZED(40101, HttpStatus.UNAUTHORIZED, "未认证或令牌已失效"),
    FORBIDDEN(40301, HttpStatus.FORBIDDEN, "无权访问该功能"),
    DATA_FORBIDDEN(40302, HttpStatus.FORBIDDEN, "无权操作该数据"),
    NOT_FOUND(40401, HttpStatus.NOT_FOUND, "资源不存在"),
    SLOT_CONFLICT(40901, HttpStatus.CONFLICT, "该时段已被占用，请选择其他时段"),
    DUPLICATE(40902, HttpStatus.CONFLICT, "数据已存在"),
    STATE_CONFLICT(40903, HttpStatus.CONFLICT, "当前状态不允许该操作"),
    BIZ_RULE(42201, HttpStatus.UNPROCESSABLE_ENTITY, "业务规则不满足"),
    SERVER_ERROR(50001, HttpStatus.INTERNAL_SERVER_ERROR, "服务端异常");

    private final int code;
    private final HttpStatus status;
    private final String defaultMessage;

    ErrorCode(int code, HttpStatus status, String defaultMessage) {
        this.code = code;
        this.status = status;
        this.defaultMessage = defaultMessage;
    }
}
