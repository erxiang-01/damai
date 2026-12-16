package cn.damai.service;

import cn.damai.model.*;
import cn.damai.model.dto.Download;
import cn.damai.security.Actor;

import com.fasterxml.jackson.databind.node.ObjectNode;

import jakarta.servlet.http.*;

import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.*;

/** 接收、校验和保存原件，按记录权限下载。需要解析内容时才调用本地解析器。 */
public interface DocumentService {

    ObjectNode storeProduct(ObjectNode payload);

    ObjectNode storeInvoice(ObjectNode payload);

    ObjectNode parse(String operation, ObjectNode payload, Map<String, ObjectNode> rows);

    Download download(Actor actor, String shop, String type, String id);

    void bindFiles(
            ObjectNode payload, MultipartFile file, MultipartFile label, List<MultipartFile> files)
            throws IOException;
}
