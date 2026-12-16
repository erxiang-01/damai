package cn.damai;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** 大麦后端启动入口。数据库、会话存储和文件目录均从运行环境读取。 */
@SpringBootApplication
public class Daimai {
    public static void main(String[] args) {
        SpringApplication.run(Daimai.class, args);
    }
}
