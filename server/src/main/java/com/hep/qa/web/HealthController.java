package com.hep.qa.web;

import com.hep.qa.common.ApiResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Collections;
import java.util.Map;

/**
 * 健康检查接口，供部署探针与前端联调使用。
 */
@RestController
@RequestMapping("/api")
public class HealthController {

    @GetMapping("/health")
    public ApiResponse<Map<String, String>> health() {
        // Java 8 没有 Map.of，使用 Collections.singletonMap
        return ApiResponse.ok(Collections.singletonMap("status", "UP"));
    }
}
