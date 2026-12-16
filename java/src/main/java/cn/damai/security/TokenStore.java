package cn.damai.security;

import static cn.damai.domain.Rules.*;

import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.servlet.http.*;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.Duration;
import java.util.*;

import javax.imageio.ImageIO;

/** 令牌只保存在 HttpOnly Cookie，Redis 用摘要索引会话。验证码与用户会话分开过期。 */
@Service
public class TokenStore {
    private final SecureRandom random = new SecureRandom();
    private final StringRedisTemplate redis;
    private final ObjectMapper mapper;
    private static final Duration TTL = Duration.ofHours(8);
    private static final String NAME = "DAIMAI_TOKEN", ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ";
    private static final DefaultRedisScript<String> CONSUME =
            new DefaultRedisScript<>(
                    "local v=redis.call('GET',KEYS[1]); if v then redis.call('DEL',KEYS[1]); end;"
                            + " return v",
                    String.class);
    private static final DefaultRedisScript<Long> LIMIT =
            new DefaultRedisScript<>(
                    "local v=redis.call('INCR',KEYS[1]); if v==1 then"
                            + " redis.call('EXPIRE',KEYS[1],60); end; return v",
                    Long.class);

    @Value("${server.servlet.session.cookie.secure}")
    boolean secure;

    public TokenStore(StringRedisTemplate redis, ObjectMapper mapper) {
        this.redis = redis;
        this.mapper = mapper;
    }

    private String token() {
        byte[] raw = new byte[32];
        random.nextBytes(raw);
        return HexFormat.of().formatHex(raw);
    }

    private String hash(String raw) {
        try {
            return HexFormat.of()
                    .formatHex(
                            MessageDigest.getInstance("SHA-256")
                                    .digest(raw.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private String sessionKey(String raw) {
        return "daimai:session:" + hash(raw);
    }

    private String currentKey(HttpServletRequest req) {
        if (req.getCookies() != null)
            for (var c : req.getCookies())
                if (NAME.equals(c.getName()) && c.getValue().matches("[a-f0-9]{64}"))
                    return sessionKey(c.getValue());
        return null;
    }

    private void cookie(HttpServletResponse res, String raw, Duration max) {
        res.addHeader(
                HttpHeaders.SET_COOKIE,
                ResponseCookie.from(NAME, raw)
                        .httpOnly(true)
                        .secure(secure)
                        .path("/")
                        .sameSite("Strict")
                        .maxAge(max)
                        .build()
                        .toString());
    }

    /** 计数与首次设置过期时间在 Redis 内原子完成，避免出现永不过期的限流计数。 */
    public void limit(String type, String id, int max) {
        Long hits =
                redis.execute(LIMIT, java.util.List.of("daimai:limit:" + type + ":" + hash(id)));
        if (hits == null || hits > max)
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "请求过于频繁，请稍后再试");
    }

    /** 按来源限制生成频次。仅向浏览器返回随机编号和图片，正确答案在 Redis 保存两分钟。 */
    public Map<String, String> challenge(String ip) throws IOException {
        limit("image", ip, 80);
        var code = new StringBuilder();
        var image = new BufferedImage(150, 52, BufferedImage.TYPE_INT_RGB);
        var g = image.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(new Color(232, 246, 244));
            g.fillRect(0, 0, 150, 52);
            for (int i = 0; i < 6; i++) {
                g.setColor(new Color(160 + random.nextInt(35), 207, 210));
                g.drawLine(0, random.nextInt(52), 150, random.nextInt(52));
            }
            for (int i = 0; i < 4; i++) {
                char ch = ALPHABET.charAt(random.nextInt(ALPHABET.length()));
                code.append(ch);
                var transform = g.getTransform();
                int x = 10 + i * 34, y = 37 + random.nextInt(6);
                g.rotate((random.nextDouble() - .5) * .38, x + 10, 26);
                g.setColor(new Color(10, 64 + random.nextInt(46), 94));
                g.setFont(new Font("SansSerif", Font.BOLD, 34));
                g.drawString("" + ch, x, y);
                g.setTransform(transform);
            }
        } finally {
            g.dispose();
        }
        var bytes = new ByteArrayOutputStream();
        ImageIO.write(image, "png", bytes);
        String id = token();
        redis.opsForValue().set("daimai:captcha:" + id, code.toString(), Duration.ofMinutes(2));
        return Map.of(
                "challengeId",
                id,
                "image",
                "data:image/png;base64," + Base64.getEncoder().encodeToString(bytes.toByteArray()));
    }

    /** 提交时先原子取出并删除验证码，再校验四位英文字母。失败和并发重试均需重新获取。 */
    public void validate(String id, String guess) {
        require(id.matches("[a-f0-9]{64}"), "请刷新验证码");
        // Redis 5 也可用。原子读取并删除，避免两个请求并发复用同一张图。
        String expected = redis.execute(CONSUME, java.util.List.of("daimai:captcha:" + id));
        require(
                expected != null
                        && guess.matches("[A-Za-z]{4}")
                        && expected.equalsIgnoreCase(guess),
                "验证码错误或已过期，请重新输入");
    }

    /** 登录或修改个人资料时轮换令牌，浏览器只持有随机凭证，用户权限快照保存在 Redis。 */
    public void issue(HttpServletRequest req, HttpServletResponse res, Actor user) {
        String old = currentKey(req);
        if (old != null) redis.delete(old);
        String raw = token();
        redis.opsForValue().set(sessionKey(raw), mapper.valueToTree(user).toString(), TTL);
        cookie(res, raw, TTL);
    }

    public void logout(HttpServletRequest req, HttpServletResponse res) {
        String key = currentKey(req);
        if (key != null) redis.delete(key);
        cookie(res, "", Duration.ZERO);
    }

    public Actor read(HttpServletRequest req) {
        String key = currentKey(req), json = key == null ? null : redis.opsForValue().get(key);
        if (json == null) throw expired();
        try {
            return mapper.readValue(json, Actor.class);
        } catch (IOException e) {
            redis.delete(key);
            throw expired();
        }
    }

    public ResponseStatusException expired() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "请重新登录");
    }
}
