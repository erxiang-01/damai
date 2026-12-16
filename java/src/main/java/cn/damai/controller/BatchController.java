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

/** 整批补货、混装分仓、批次改名和整批归档恢复。 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api")
public class BatchController {

    private final LedgerService ledger;

    @PostMapping("/{action:bundle|batchStatus|batch}")
    public Result<?> updateBatch(
            @RequestAttribute Actor actor,
            @PathVariable String action,
            @RequestBody ObjectNode data) {
        actor.confirm(data);
        return Result.success(ledger.apply(actor, action, data));
    }
}
