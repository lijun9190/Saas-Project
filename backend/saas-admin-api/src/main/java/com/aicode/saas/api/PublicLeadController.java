package com.aicode.saas.api;

import com.aicode.saas.common.ApiResponse;
import com.aicode.saas.service.PublicLeadCaptureService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletRequest;
import java.util.Map;

/**
 * 公开线索控制器，提供无需登录但必须携带公开表单 key 的线索提交入口。
 */
@RestController
@RequestMapping("/api/public/leads")
public class PublicLeadController {
    private final PublicLeadCaptureService publicLeadCaptureService;

    /**
     * 注入公开线索提交服务，控制器只负责提取路径 key 和来源地址。
     */
    @Autowired
    public PublicLeadController(PublicLeadCaptureService publicLeadCaptureService) {
        this.publicLeadCaptureService = publicLeadCaptureService;
    }

    /**
     * 提交公开线索，租户由 formKey 反查得到，不接受前端提交租户编号。
     */
    @PostMapping("/{formKey}")
    public ApiResponse<Map<String, Object>> submitLead(@PathVariable String formKey,
                                                       @RequestBody Map<String, Object> body,
                                                       HttpServletRequest request) {
        return ApiResponse.success(publicLeadCaptureService.submitPublicLead(formKey, clientIp(request), body));
    }

    /**
     * 获取客户端地址，优先使用代理转发头，失败时回退 Servlet 远端地址。
     */
    private String clientIp(HttpServletRequest request) {
        String forwardedFor = request.getHeader("X-Forwarded-For");
        if (forwardedFor != null && !forwardedFor.trim().isEmpty()) {
            return forwardedFor.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
