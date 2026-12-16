package cn.damai.service.impl;

import static cn.damai.domain.Rules.*;

import cn.damai.dao.ShopMapper;
import cn.damai.model.Shop;
import cn.damai.security.Actor;
import cn.damai.service.*;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.fasterxml.jackson.databind.node.ObjectNode;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

/** 新店铺只允许管理员创建，已有店铺编辑必须验证店铺和版本。 */
@Service
@RequiredArgsConstructor
public class ShopServiceImpl extends ServiceImpl<ShopMapper, Shop> implements ShopService {
    private final LedgerDataService store;

    @Override
    public List<Map<String, Object>> shops() {
        List<Map<String, Object>> result = new ArrayList<>();
        for (Shop s : lambdaQuery().orderByAsc(Shop::getPositionNo, Shop::getId).list()) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", s.getId());
            row.put("name", s.getName());
            row.put("site", s.getSite());
            row.put("note", s.getNote());
            row.put("rev", s.getRevision());
            result.add(row);
        }
        return result;
    }

    @Override
    @Transactional
    public Object shop(Actor user, ObjectNode d) {
        allow(user.has("shop"));
        String sid = text(d, "id"), name = text(d, "name");
        require(
                !name.isBlank()
                        && name.length() <= 50
                        && text(d, "site").length() <= 80
                        && text(d, "note").length() <= 500,
                "请检查店铺名称、站点和备注");
        Shop shop = new Shop();
        shop.setName(name);
        shop.setSite(text(d, "site"));
        shop.setNote(text(d, "note"));
        if (sid.isBlank()) {
            allow(user.admin());
            sid = "s" + id().substring(0, 16);
            shop.setId(sid);
            shop.setPositionNo(Math.toIntExact(count()));
            save(shop);
        } else {
            user.shop(sid);
            store.checkVersion(sid, d.path("rev"));
            shop.setId(sid);
            shop.setRevision(d.path("rev").asLong() + 1);
            require(updateById(shop), "店铺不存在");
        }
        store.audit(user.id(), sid, "SHOP", sid, null, null);
        return Map.of("shop", sid);
    }
}
