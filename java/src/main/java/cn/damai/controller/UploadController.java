package cn.damai.controller;

import static cn.damai.domain.Rules.*;

import cn.damai.model.common.Result;
import cn.damai.security.*;
import cn.damai.service.*;

import com.fasterxml.jackson.databind.node.ObjectNode;

import jakarta.servlet.http.*;

import lombok.RequiredArgsConstructor;

import org.springframework.core.io.*;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** 文件上传、识别、模板以及按店铺授权的原件下载。 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api")
public class UploadController {

    private final DocumentService documents;
    private final LedgerService ledger;

    /** 新版页面以表单传原件，元数据仍然使用 JSON，由服务层按业务类型决定是否保存。 */
    @PostMapping(
            value = "/attach/{action:save|labels|invoiceAmount|preview|import}",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Result<?> upload(
            @RequestAttribute Actor actor,
            @PathVariable String action,
            @RequestPart("payload") ObjectNode data,
            @RequestParam(value = "file", required = false) MultipartFile file,
            @RequestParam(value = "label", required = false) MultipartFile label,
            @RequestParam(value = "files", required = false) List<MultipartFile> files)
            throws IOException {
        actor.confirm(data);
        actor.shop(text(data, "shop"));
        documents.bindFiles(data, file, label, files);
        if (action.equals("save")) return Result.success(ledger.apply(actor, action, data));
        return inspect(actor, action, data);
    }

    /** 保留原有单据导入调用，所有请求复用同一权限校验和解析逻辑。 */
    @PostMapping(
            value = "/{action:labels|invoiceAmount|preview|import}",
            consumes = MediaType.APPLICATION_JSON_VALUE)
    public Result<?> inspect(
            @RequestAttribute Actor actor,
            @PathVariable String action,
            @RequestBody ObjectNode data) {
        actor.confirm(data);
        actor.shop(text(data, "shop"));
        if (action.equals("labels") || action.equals("invoiceAmount")) {
            allow(actor.has(action.equals("labels") ? "cost" : "invoice"));
            return Result.success(documents.parse(action, data, Map.of()));
        }
        return Result.success(ledger.apply(actor, action, data));
    }

    @GetMapping("/samples/{file}")
    public ResponseEntity<Resource> sample(
            @PathVariable String file, @RequestAttribute Actor actor) {
        allow(
                Set.of("固定单价.csv", "亚马逊货件.csv", "物流单号.csv").contains(file)
                        && actor.has(file.equals("固定单价.csv") ? "product" : "cost"));
        return download(new ClassPathResource("samples/" + file), file);
    }

    @GetMapping("/files/{type}/{id}")
    public ResponseEntity<Resource> file(
            @PathVariable String type,
            @PathVariable String id,
            @RequestParam String shop,
            @RequestAttribute Actor actor) {
        var f = documents.download(actor, shop, type, id);
        var file = new FileSystemResource(f.path());
        if (f.attachment()) return download(file, f.filename());
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(f.contentType()))
                .body(file);
    }

    private ResponseEntity<Resource> download(Resource file, String name) {
        return ResponseEntity.ok()
                .header(
                        "Content-Disposition",
                        ContentDisposition.attachment()
                                .filename(name, StandardCharsets.UTF_8)
                                .build()
                                .toString())
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(file);
    }
}
