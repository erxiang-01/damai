package cn.damai.service.impl;

import static cn.damai.domain.Rules.*;

import cn.damai.dao.DocumentMapper;
import cn.damai.model.dto.Download;
import cn.damai.security.Actor;
import cn.damai.service.DocumentService;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.*;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.concurrent.*;

/** 仅调用固定的本机模块。文件内容不上命令行，不转发数据库口令，最多两份解析并行。 */
@Service
public class DocumentServiceImpl implements DocumentService {
    private final DocumentMapper documents;
    private final ObjectMapper mapper;
    private final Semaphore slots = new Semaphore(2);

    @Value("${app.python}")
    String python;

    @Value("${app.media}")
    String root;

    @Value("${app.parser-dir}")
    String dir;

    public DocumentServiceImpl(ObjectMapper mapper, DocumentMapper documents) {
        this.documents = documents;
        this.mapper = mapper;
    }

    /** 只按受控目录和摘要查找普通文件，不允许通过符号链接读取其他文件。 */
    private Path file(String folder, String token) {
        require(token.matches("[a-f0-9]{64}(\\.png)?"), "文件编号无效");
        var path = Path.of(root, folder, token);
        require(Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS), "未找到原件");
        return path;
    }

    private static final int MAX = 20 * 1024 * 1024;

    /** 仅使用文件名展示和区分类型，磁盘位置永远由服务端计算。 */
    private String name(String filename) {
        String safe = Objects.toString(filename, "").replace('\\', '/');
        safe = safe.substring(safe.lastIndexOf('/') + 1).strip();
        require(
                !safe.isEmpty()
                        && safe.length() <= 255
                        && safe.chars().noneMatch(Character::isISOControl),
                "文件名无效");
        return safe;
    }

    private void addFile(ObjectNode n, MultipartFile file) throws IOException {
        require(!file.isEmpty() && file.getSize() <= MAX, "单个文件须大于零且不超过 20 MB");
        n.put("filename", name(file.getOriginalFilename())).put("data", file.getBytes());
    }

    /** 浏览器传输原始二进制。文件字段由服务端填充，忽略表单中同名的自报内容。 */
    @Override
    public void bindFiles(
            ObjectNode payload, MultipartFile file, MultipartFile label, List<MultipartFile> files)
            throws IOException {
        payload.remove(List.of("data", "label", "files", "filename"));
        if (file != null) addFile(payload, file);
        if (label != null) addFile(payload.putObject("label"), label);
        if (files != null) {
            require(
                    files.size() <= 100
                            && files.stream().mapToLong(MultipartFile::getSize).sum() <= MAX,
                    "外箱标合计不能超过 20 MB");
            var items = payload.putArray("files");
            for (var f : files) addFile(items.addObject(), f);
        }
    }

    private byte[] bytes(ObjectNode payload, String key) {
        try {
            byte[] data = payload.path(key).binaryValue();
            require(data != null && data.length > 0 && data.length <= MAX, "单个文件上限为 20 MB");
            return data;
        } catch (IOException ex) {
            throw new IllegalArgumentException("文件格式无效");
        }
    }

    private String digest(byte[] data) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** 先写同目录临时文件再原子发布。内容寻址允许同一文件安全重试，数据库只写摘要。 */
    private void store(String folder, String key, byte[] data) {
        try {
            Path dir = Files.createDirectories(Path.of(root, folder));
            require(!Files.isSymbolicLink(dir), "存储目录无效");
            Path target = dir.resolve(key);
            if (Files.isRegularFile(target, LinkOption.NOFOLLOW_LINKS)) return;
            Path tmp = Files.createTempFile(dir, "upload-", ".part");
            try {
                Files.write(tmp, data);
                try {
                    Files.move(tmp, target, StandardCopyOption.ATOMIC_MOVE);
                } catch (FileAlreadyExistsException concurrent) {
                    require(Files.isRegularFile(target, LinkOption.NOFOLLOW_LINKS), "保存文件失败");
                }
            } finally {
                Files.deleteIfExists(tmp);
            }
        } catch (IOException e) {
            throw new IllegalStateException("保存原件失败", e);
        }
    }

    private String attachment(ObjectNode payload, String filename) {
        byte[] data = bytes(payload, "data");
        String header =
                switch (filename.substring(filename.lastIndexOf('.') + 1)
                        .toLowerCase(Locale.ROOT)) {
                    case "pdf" -> "255044462d";
                    case "png" -> "89504e470d0a1a0a";
                    case "jpg", "jpeg" -> "ffd8ff";
                    case "xlsx" -> "504b0304";
                    case "xls" -> "d0cf11e0";
                    default -> throw new IllegalArgumentException("仅接受 PDF、PNG、JPG 或 Excel 原件");
                };
        require(
                filename.contains(".")
                        && HexFormat.of()
                                .formatHex(data, 0, Math.min(8, data.length))
                                .startsWith(header),
                "文件内容与后缀不一致");
        String key = digest(data);
        store("attachments", key, data);
        return key;
    }

    @Override
    public ObjectNode storeInvoice(ObjectNode payload) {
        String name = name(text(payload, "filename"));
        return object().put("hash", attachment(payload, name)).put("filename", name);
    }

    @Override
    public ObjectNode storeProduct(ObjectNode payload) {
        // 解析器只检查图片和标签内容、校正方向并生成缩略图，不接触磁盘存储根目录。
        ObjectNode result = object();
        ObjectNode request = only(payload, "data label");
        if (payload.hasNonNull("data")) bytes(payload, "data");
        if (payload.hasNonNull("label")) require(payload.path("label").isObject(), "标签格式无效");
        ObjectNode parsed = parse("product", request, Map.of());
        if (payload.hasNonNull("data")) {
            byte[] data = bytes(payload, "data"), thumb = bytes(parsed, "thumbnail");
            String key = digest(data), mime = text(parsed, "mime");
            require(Set.of("image/png", "image/jpeg", "image/webp").contains(mime), "不支持的主图类型");
            store("pictures", key, data);
            store("pictures", key + ".png", thumb);
            result.put("photo", key).put("mime", mime);
        }
        if (payload.hasNonNull("label")) {
            var label = (ObjectNode) payload.get("label");
            String labelName = name(text(label, "filename"));
            result.put("labelToken", attachment(label, labelName)).put("labelName", labelName);
        }
        return result;
    }

    @Override
    public Download download(Actor actor, String shop, String type, String id) {
        actor.shop(shop);

        var info =
                switch (type) {
                    case "invoice" -> {
                        allow(actor.has("invoice"));
                        yield documents.findInvoice(shop, id);
                    }
                    case "label" -> {
                        allow(actor.has("product"));
                        yield documents.findLabel(shop, id);
                    }
                    case "photo", "thumb" -> {
                        allow(actor.has("product") || actor.has("cost"));
                        yield documents.findPicture(shop, id);
                    }
                    default -> throw new IllegalArgumentException("未知的文件类型");
                };
        require(info != null && info.digest() != null, "未找到原件");
        boolean attachment = type.equals("invoice") || type.equals("label");
        boolean small = type.equals("thumb");
        Path path =
                file(
                        attachment ? "attachments" : "pictures",
                        info.digest() + (small ? ".png" : ""));
        return new Download(path, info.filename(), small ? "image/png" : info.mime(), attachment);
    }

    /** 通过标准输入交付单次任务，并行读取响应防止管道阻塞。超时或失败时释放子进程与并发名额。 */
    @Override
    public ObjectNode parse(String op, ObjectNode payload, Map<String, ObjectNode> rows) {
        require(slots.tryAcquire(), "正在处理其他文件，请稍后重试");
        Process p = null;
        try {
            var pb =
                    new ProcessBuilder(python, "-B", "-X", "utf8", "-m", "reader")
                            .directory(Path.of(dir).toFile())
                            .redirectError(ProcessBuilder.Redirect.DISCARD);
            pb.environment()
                    .keySet()
                    .removeIf(
                            k ->
                                    !Set.of(
                                                    "PATH",
                                                    "SYSTEMROOT",
                                                    "WINDIR",
                                                    "TEMP",
                                                    "TMP",
                                                    "PYTHONPATH",
                                                    "LANG",
                                                    "HOME")
                                            .contains(k.toUpperCase(Locale.ROOT)));

            var child = pb.start();
            p = child;
            var response =
                    CompletableFuture.supplyAsync(
                            () -> {
                                try (var input = child.getInputStream()) {
                                    return mapper.readTree(input);
                                } catch (Exception e) {
                                    throw new CompletionException(e);
                                }
                            });
            try (var out = p.getOutputStream()) {
                mapper.writeValue(out, Map.of("operation", op, "payload", payload, "rows", rows));
            }
            var r = response.get(90, TimeUnit.SECONDS);
            require(r instanceof ObjectNode, "文件解析失败，请检查文件及解析环境");
            require(!r.has("error"), r.path("error").asText());
            return (ObjectNode) r;
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("解析进程不可用", e);
        } finally {
            if (p != null && p.isAlive()) p.destroyForcibly();
            slots.release();
        }
    }
}
