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

/** 跨店批量更新产品档案。 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api")
public class ProductController {

    private final ProductService products;

    @PostMapping("/editProducts")
    public Result<?> editProducts(@RequestAttribute Actor actor, @RequestBody ObjectNode data) {
        actor.confirm(data);
        return Result.success(products.bulk(actor, data));
    }
}
