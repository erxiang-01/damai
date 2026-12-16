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

import java.util.*;

/** 产品、物流、费用和发票明细写入。仅接收明确列出的操作。 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api")
public class RecordController {

    private final LedgerService ledger;

    @PostMapping(
            value = "/{action:save|archive|restore}",
            consumes = MediaType.APPLICATION_JSON_VALUE)
    public Result<?> save(
            @RequestAttribute Actor actor,
            @PathVariable String action,
            @RequestBody ObjectNode data) {
        actor.confirm(data);
        return Result.success(ledger.apply(actor, action, data));
    }
}
