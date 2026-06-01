package com.aicode.saas.api;

import com.aicode.saas.common.ApiResponse;
import com.aicode.saas.service.OpenCrmApiService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 开放 CRM API 控制器，使用 API Key 鉴权后提供轻量对象查询和写入入口。
 */
@RestController
@RequestMapping("/open-api/crm")
public class OpenCrmApiController {
    private final OpenCrmApiService openCrmApiService;

    /**
     * 注入开放 API 服务，控制器只解析密钥和对象类型，租户边界由服务层决定。
     */
    @Autowired
    public OpenCrmApiController(OpenCrmApiService openCrmApiService) {
        this.openCrmApiService = openCrmApiService;
    }

    /**
     * 查询开放 CRM 对象列表，支持对象范围由 API Key scope 控制。
     */
    @GetMapping("/{objectType}")
    public ApiResponse<List<Map<String, Object>>> query(@RequestHeader("X-API-Key") String apiKey,
                                                        @PathVariable String objectType,
                                                        @RequestParam Map<String, Object> params) {
        return ApiResponse.success(openCrmApiService.query(apiKey, objectType, params));
    }

    /**
     * 创建开放 CRM 对象，写入租户从 API Key 推导，不能由请求体覆盖。
     */
    @PostMapping("/{objectType}")
    public ApiResponse<Map<String, Object>> create(@RequestHeader("X-API-Key") String apiKey,
                                                   @PathVariable String objectType,
                                                   @RequestBody Map<String, Object> body) {
        return ApiResponse.success(openCrmApiService.create(apiKey, objectType, body));
    }
}
