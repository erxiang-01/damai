package cn.damai.service;

import cn.damai.model.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import jakarta.servlet.http.*;

import java.util.*;

/** 店铺账本的读取与变更编排，跨表写入必须由上层开启事务。 */
public interface LedgerDataService {

    /** 锁定店铺并校验页面版本，过期请求返回冲突。 */
    void checkVersion(String shop, JsonNode version);

    /** 按原顺序加载本店明细及装箱关系。 */
    Map<String, ObjectNode> load(String shop);

    /** 先归档后写入，差量更新与审计同事务。 */
    void save(
            String actor,
            String shop,
            String action,
            long revision,
            Map<String, ObjectNode> old,
            Map<String, ObjectNode> rows);

    /** 批次改名时暂时移除分仓关联，由保存方法按新批次重建。 */
    void rename(String shop, String oldName, String newName);

    void audit(
            String actor,
            String shop,
            String action,
            String resource,
            Long revision,
            JsonNode content);
}
