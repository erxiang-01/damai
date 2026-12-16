package cn.damai.model.dto;

/** 只从数据库读取文件索引，不接受用户传入保存路径。 */
public record FileInfo(String digest, String filename, String mime) {}
