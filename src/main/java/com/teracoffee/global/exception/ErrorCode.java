package com.teracoffee.global.exception;

import org.springframework.http.HttpStatus;

public enum ErrorCode {

    INVALID_INPUT(HttpStatus.BAD_REQUEST, "INVALID_INPUT", "요청 값이 올바르지 않습니다."),
    MENU_NOT_FOUND(HttpStatus.NOT_FOUND, "MENU_NOT_FOUND", "주문 가능한 메뉴를 찾을 수 없습니다."),
    POINT_WALLET_NOT_FOUND(HttpStatus.NOT_FOUND, "POINT_WALLET_NOT_FOUND", "포인트 지갑을 찾을 수 없습니다."),
    INSUFFICIENT_POINT(HttpStatus.BAD_REQUEST, "INSUFFICIENT_POINT", "포인트 잔액이 부족합니다."),
    ORDER_EVENT_NOT_FOUND(HttpStatus.NOT_FOUND, "ORDER_EVENT_NOT_FOUND", "주문 이벤트를 찾을 수 없습니다."),
    EVENT_PAYLOAD_CONVERT_FAILED(HttpStatus.INTERNAL_SERVER_ERROR, "EVENT_PAYLOAD_CONVERT_FAILED", "주문 이벤트 payload 변환에 실패했습니다."),
    ORDER_EVENT_SEND_FAILED(HttpStatus.INTERNAL_SERVER_ERROR, "ORDER_EVENT_SEND_FAILED", "주문 이벤트 전송에 실패했습니다."),
    INTERNAL_SERVER_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_SERVER_ERROR", "서버 내부 오류가 발생했습니다.");

    private final HttpStatus status;
    private final String code;
    private final String message;

    ErrorCode(HttpStatus status, String code, String message) {
        this.status = status;
        this.code = code;
        this.message = message;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getCode() {
        return code;
    }

    public String getMessage() {
        return message;
    }
}
