package cn.damai.service.impl;

import static cn.damai.domain.Rules.*;

import cn.damai.dao.AccountMapper;
import cn.damai.model.Account;
import cn.damai.security.*;
import cn.damai.service.*;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import jakarta.servlet.http.*;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.*;
import java.util.*;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/** 负责用户身份、个人资料和授权。登录时生成快照，修改权限后通过版本号撤销旧会话。 */
@Service
public class AccountServiceImpl extends ServiceImpl<AccountMapper, Account>
        implements AccountService {
    private final TokenStore tokens;
    private final LedgerDataService ledger;

    private record Credential(String id, String salt, String hash) {}

    public AccountServiceImpl(TokenStore tokens, LedgerDataService ledger) {
        this.tokens = tokens;
        this.ledger = ledger;
    }

    /** 与旧版的 UTF-8 PBKDF2 参数一致，迁移不需要明文密码。 */
    public static String digest(String password, String salt) {
        try {
            var spec =
                    new PBEKeySpec(
                            password.toCharArray(), HexFormat.of().parseHex(salt), 650000, 256);
            return HexFormat.of()
                    .formatHex(
                            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                                    .generateSecret(spec)
                                    .getEncoded());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private Credential credential(String name) {
        Account a =
                lambdaQuery()
                        .select(Account::getId, Account::getSalt, Account::getVerifier)
                        .eq(Account::getLoginName, name)
                        .one();
        return a == null ? null : new Credential(a.getId(), a.getSalt(), a.getVerifier());
    }

    /** 返回授权快照，密码衍生值和盐不进入 Redis 和接口。 */
    @Override
    @Transactional(readOnly = true)
    public Actor get(String uid) {
        Account a = getById(uid);
        require(a != null, "账号不存在");
        return new Actor(
                uid,
                a.getLoginName(),
                a.getFullName(),
                a.getPhone(),
                a.getPositionName(),
                a.getIsAdmin(),
                a.getActive(),
                baseMapper.listShops(uid),
                baseMapper.listModules(uid),
                a.getAuthVersion());
    }

    @Override
    @Transactional(readOnly = true)
    public List<Actor> listActors() {
        return lambdaQuery()
                .select(Account::getId)
                .orderByDesc(Account::getIsAdmin)
                .orderByAsc(Account::getLoginName)
                .list()
                .stream()
                .map(a -> get(a.getId()))
                .toList();
    }

    @Override
    public Actor current(HttpServletRequest req) {
        Actor cached = tokens.read(req);
        Long version = baseMapper.activeVersion(cached.id());
        if (version == null || version != cached.version()) throw tokens.expired();
        return cached;
    }

    /** 在一个读快照内加载资料、授权和版本，避免同时撤权时将旧权限绑定到新版本上。 */
    @Override
    @Transactional
    public void login(HttpServletRequest req, HttpServletResponse res, ObjectNode body) {
        tokens.validate(text(body, "challengeId"), text(body, "captcha"));
        String name = text(body, "name"), pass = body.path("password").asText("");
        require(name.length() <= 100 && pass.length() <= 200, "账号或密码无效");
        tokens.limit("login", name.toLowerCase(Locale.ROOT), 10);
        Credential c = credential(name);
        String test = digest(pass, c == null ? "00".repeat(16) : c.salt());
        if (c == null || !matches(c.hash(), test))
            throw new IllegalArgumentException("账号或密码错误，或账号已停用");
        Actor a = get(c.id());
        require(a.active(), "账号或密码错误，或账号已停用");
        ledger.audit(a.id(), null, "LOGIN", "account", null, null);
        tokens.issue(req, res, a);
    }

    private boolean matches(String a, String b) {
        return MessageDigest.isEqual(HexFormat.of().parseHex(a), HexFormat.of().parseHex(b));
    }

    private String field(ObjectNode p, String k, int length) {
        String v = text(p, k);
        require(
                v.length() <= length && v.codePoints().noneMatch(Character::isISOControl),
                "字段过长或格式错误");
        return v;
    }

    private void profile(String uid, ObjectNode p) {
        String phone = field(p, "phone", 25);
        require(
                phone.isEmpty()
                        || phone.matches("[+]?[0-9 ()-]+")
                                && phone.replaceAll("[^0-9]", "").matches("[0-9]{7,15}"),
                "手机号格式错误");

        Account patch = new Account();
        patch.setId(uid);
        patch.setFullName(field(p, "fullName", 50));
        patch.setPhone(phone);
        patch.setPositionName(field(p, "position", 50));
        require(updateById(patch), "未找到账号");
    }

    private void password(String uid, String pass) {
        require(pass.length() >= 8 && pass.length() <= 200 && !pass.isBlank(), "密码须为 8 到 200 位");
        String salt = cn.damai.domain.Rules.id();

        baseMapper.changePassword(uid, salt, digest(pass, salt));
    }

    /** 个人资料、本人改密及管理员维护账号共用入口。账号、权限和审计事件在同一事务提交。 */
    @Override
    @Transactional
    public void modify(Actor a, String action, ObjectNode p) {
        String uid = a.id(), pass = p.path("password").asText("");
        switch (action) {
            case "profile" -> {
                profile(uid, p);
                baseMapper.revokeSessions(uid);
            }
            case "password" -> {
                var c = credential(a.name());
                String old = p.path("old").asText("");
                require(
                        matches(c.hash(), digest(old, c.salt())) && !pass.equals(old),
                        "原密码无效或新密码相同");
                password(uid, pass);
            }
            case "account" -> {
                allow(a.admin());
                String name = field(p, "name", 40);
                require(!name.isEmpty(), "请填写登录名");
                boolean create = text(p, "id").isBlank();
                uid = create ? cn.damai.domain.Rules.id() : text(p, "id");
                if (!create) allow(!get(uid).admin());

                require(baseMapper.countOtherLogin(uid, name) == 0, "登录名已存在");
                if (create) {
                    Account account = new Account();
                    account.setId(uid);
                    account.setLoginName(name);
                    account.setSalt("");
                    account.setVerifier("");
                    account.setIsAdmin(false);
                    account.setActive(false);
                    baseMapper.insert(account);
                }
                if (create || !pass.isEmpty()) password(uid, pass);
                baseMapper.updateLogin(uid, name, yes(p, "active"));
                profile(uid, p);
                require(
                        p.path("shops").isArray()
                                && p.path("pages").isArray()
                                && !p.path("pages").isEmpty()
                                && !p.path("shops").isEmpty(),
                        "请分配店铺和页面");
                baseMapper.deleteShops(uid);
                baseMapper.deleteModules(uid);
                for (JsonNode s : p.path("shops")) baseMapper.grantShop(uid, s.asText());
                for (JsonNode m : p.path("pages")) {
                    require(
                            Set.of("home", "product", "cost", "cash", "invoice", "shop")
                                    .contains(m.asText()),
                            "无效模块");
                    baseMapper.grantModule(uid, m.asText());
                }
            }
            default -> throw new IllegalArgumentException("未知账号操作");
        }
        ledger.audit(a.id(), null, action, uid, null, null);
    }
}
