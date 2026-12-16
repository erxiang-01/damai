package cn.damai.config;

import cn.damai.model.common.Result;

import org.springframework.dao.*;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.Objects;

/** 统一映射异常，接口不输出 SQL、服务器路径或登录凭据。 */
@RestControllerAdvice
public class ApiExceptionHandler {
    @ExceptionHandler(org.springframework.web.multipart.MaxUploadSizeExceededException.class)
    public ResponseEntity<?> tooLarge() {
        return ResponseEntity.status(413).body(Result.error(413, "单文件最大 20 MB"));
    }

    @ExceptionHandler({
        org.springframework.http.converter.HttpMessageNotReadableException.class,
        org.springframework.web.multipart.support.MissingServletRequestPartException.class
    })
    public ResponseEntity<?> badRequest() {
        return ResponseEntity.badRequest().body(Result.error(400, "请求内容格式有误"));
    }

    @ExceptionHandler({
        IllegalStateException.class,
        org.springframework.dao.DataAccessResourceFailureException.class
    })
    public ResponseEntity<?> failure() {
        return ResponseEntity.status(503).body(Result.error(503, "数据或文件服务暂不可用"));
    }

    // 缓存故障时不降级至本地会话，也不向前端返回 Redis 地址或内部错误。
    @ExceptionHandler({
        org.springframework.data.redis.RedisConnectionFailureException.class,
        org.springframework.dao.QueryTimeoutException.class
    })
    public ResponseEntity<?> unavailable() {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(Result.error(503, "登录或数据服务暂不可用，请稍后重试"));
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<?> status(ResponseStatusException e) {
        return ResponseEntity.status(e.getStatusCode())
                .body(Result.error(e.getStatusCode().value(), e.getReason()));
    }

    @ExceptionHandler({
        IllegalArgumentException.class,
        ArithmeticException.class,
        java.time.DateTimeException.class,
        DataIntegrityViolationException.class,
        EmptyResultDataAccessException.class
    })
    public ResponseEntity<?> invalid(Exception e) {
        return ResponseEntity.badRequest()
                .body(
                        Result.error(
                                400,
                                e instanceof IllegalArgumentException
                                        ? Objects.toString(e.getMessage(), "输入无效")
                                        : "请核对金额、日期、关联记录或重复编号"));
    }
}
