package cn.damai.controller;

import static cn.damai.domain.Rules.*;

import cn.damai.model.common.Result;
import cn.damai.security.*;
import cn.damai.service.*;

import jakarta.servlet.http.*;

import lombok.RequiredArgsConstructor;

import org.springframework.core.io.*;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

import java.util.*;

/** 工作台视图只包含当前登录用户有权查看的字段。 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api")
public class WorkspaceController {

    private final WorkspaceService workspace;

    @GetMapping("/state")
    public Result<?> state(@RequestAttribute Actor actor) {
        return Result.success(workspace.read(actor));
    }
}
