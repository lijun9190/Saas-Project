package com.aicode.saas.service;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

/**
 * 续约风险服务，作为风险预警入口复用客户健康度统一读模型，避免续约口径分叉。
 */
@Service
public class TenantRenewalRiskService {
    private final ObjectProvider<TenantCustomerHealthService> customerHealthServiceProvider;

    /**
     * 注入客户健康度服务，续约风险第一版只做站内识别，不接入外部消息或真实支付。
     */
    @Autowired
    public TenantRenewalRiskService(ObjectProvider<TenantCustomerHealthService> customerHealthServiceProvider) {
        this.customerHealthServiceProvider = customerHealthServiceProvider;
    }

    /**
     * 查询续约风险列表，所有租户和负责人范围由健康度读模型继续收敛。
     */
    public List<Map<String, Object>> renewalRisks(Long tenantId, Long currentUserId,
                                                  String roleCode, Map<String, Object> filters) {
        return requireCustomerHealthService().renewalRisks(tenantId, currentUserId, roleCode, filters);
    }

    /**
     * 获取客户健康度服务，缺失时直接暴露组件装配问题，避免风险预警静默返回空数据。
     */
    private TenantCustomerHealthService requireCustomerHealthService() {
        TenantCustomerHealthService service = customerHealthServiceProvider == null
                ? null : customerHealthServiceProvider.getIfAvailable();
        if (service == null) {
            throw new IllegalStateException("客户健康度组件不可用");
        }
        return service;
    }
}
