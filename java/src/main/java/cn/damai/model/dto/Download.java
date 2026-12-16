package cn.damai.model.dto;

import java.nio.file.Path;

/** 文件路径只供控制器构建响应，禁止直接序列化给浏览器。 */
public record Download(Path path, String filename, String contentType, boolean attachment) {}
