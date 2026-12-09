package com.collab.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RequestMapping;

/**
 * 前端 SPA（Vue history 模式）路由回退。
 * 当前后端 context-path 为 /api，接口均挂载在 /api 下；
 * 其余路径（/、/login、/tasks/** 等）交给前端，找不到资源时回退到 index.html。
 */
@Controller
public class SpaController {

    @RequestMapping(value = {
            "/",
            "/login",
            "/tasks",
            "/tasks/**"
    })
    public String forward() {
        return "forward:/index.html";
    }
}
