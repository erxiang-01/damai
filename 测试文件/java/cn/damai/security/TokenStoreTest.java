package cn.damai.security;

import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.ObjectMapper;

import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.*;
import org.springframework.data.redis.core.script.RedisScript;

import java.io.ByteArrayInputStream;
import java.time.Duration;
import java.util.*;

import javax.imageio.ImageIO;

/** 验证验证码响应只包含图片和编号，并检查 Redis 写入参数与过期时长。 */
class TokenStoreTest {
    // 不依赖 JVM 附加代理。此处只记录 Redis 写入参数，Lua 原子性另由真实 Redis 并发测试验证。
    @SuppressWarnings("unchecked")
    private static final class RecordingRedis extends StringRedisTemplate {
        Object[] write;

        @Override
        public <T> T execute(RedisScript<T> script, List<String> keys, Object... args) {
            return (T) Long.valueOf(1);
        }

        @Override
        public ValueOperations<String, String> opsForValue() {
            return (ValueOperations<String, String>)
                    java.lang.reflect.Proxy.newProxyInstance(
                            getClass().getClassLoader(),
                            new Class<?>[] {ValueOperations.class},
                            (proxy, method, args) -> {
                                assertEquals("set", method.getName());
                                write = args;
                                return null;
                            });
        }
    }

    @Test
    void responseContainsImageAndRandomIdOnly() throws Exception {
        var redis = new RecordingRedis();
        var tokens = new TokenStore(redis, new ObjectMapper());
        var res = tokens.challenge("127.0.0.1");
        assertEquals(Set.of("image", "challengeId"), res.keySet());
        assertTrue(res.get("challengeId").matches("[a-f0-9]{64}"));
        assertEquals("daimai:captcha:" + res.get("challengeId"), redis.write[0]);
        assertTrue(redis.write[1].toString().matches("[A-HJ-NP-Z]{4}"));
        assertEquals(Duration.ofMinutes(2), redis.write[2]);
        var raw = Base64.getDecoder().decode(res.get("image").split(",")[1]);
        assertEquals(150, ImageIO.read(new ByteArrayInputStream(raw)).getWidth());
    }

    @Test
    void invalidIdRejectedBeforeRedis() {
        var redis = new RecordingRedis();
        var tokens = new TokenStore(redis, new ObjectMapper());
        assertThrows(IllegalArgumentException.class, () -> tokens.validate("", "TEST"));
        assertNull(redis.write);
    }
}
