package cn.damai.model.common;

import com.fasterxml.jackson.annotation.JsonInclude;

/** 统一 JSON 响应。业务错误同时返回匹配的 HTTP 状态，下载仍直接返回文件流。 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record Result<T>(int code, String msg, T data, Long total) {
    public static <T> Result<T> success(T data) {
        return new Result<>(200, "请求成功", data, null);
    }

    public static <T> Result<T> successPage(T items, long total) {
        return new Result<>(200, "请求成功", items, total);
    }

    public static Result<Void> error(int code, String message) {
        return new Result<>(code, message, null, null);
    }
}
