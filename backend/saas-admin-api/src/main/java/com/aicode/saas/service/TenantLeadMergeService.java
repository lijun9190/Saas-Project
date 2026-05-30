package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.LeadFollowRecordMapper;
import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.crm.model.Lead;
import com.aicode.saas.module.crm.model.LeadFollowRecord;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户线索合并服务，负责当前租户可见范围内重复线索合并、跟进记录迁移和合并审计。
 */
@Service
public class TenantLeadMergeService {
    private final ObjectProvider<LeadMapper> leadMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;
    private LeadFollowRecordMapper leadFollowRecordMapper;

    /**
     * 注入线索合并所需 Mapper，合并动作必须在服务端租户边界和数据权限范围内完成。
     */
    public TenantLeadMergeService(ObjectProvider<LeadMapper> leadMapperProvider,
                                  ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        this.leadMapperProvider = leadMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
    }

    /**
     * 注入线索跟进记录 Mapper，用于把被合并线索的沟通过程迁移到主线索。
     */
    @Autowired(required = false)
    public void setLeadFollowRecordMapper(LeadFollowRecordMapper leadFollowRecordMapper) {
        this.leadFollowRecordMapper = leadFollowRecordMapper;
    }

    /**
     * 合并当前租户可见范围内的重复线索，保留主线索并把被合并线索的跟进记录迁移到主线索。
     */
    @Transactional
    public Map<String, Object> mergeTenantLeads(Long tenantId, Long actorUserId, String roleCode,
                                                Map<String, Object> body) {
        if (body == null) {
            throw new IllegalArgumentException("合并参数不能为空");
        }
        Long masterLeadId = longValue(body.get("masterLeadId"), "主线索不能为空");
        List<Long> mergedLeadIds = mergeLeadIdsValue(body.get("mergedLeadIds"), masterLeadId);
        String duplicateType = normalizeLeadDuplicateType(body.get("duplicateType"));
        LeadMapper leadMapper = requireLeadMapper();
        Lead masterLead = loadTenantLeadForRead(leadMapper, tenantId, masterLeadId, actorUserId, roleCode);
        ensureMergeableLead(masterLead, "主线索已转化，不能合并");
        List<Lead> mergedLeads = new ArrayList<>();
        for (Long mergedLeadId : mergedLeadIds) {
            Lead mergedLead = loadTenantLeadForRead(leadMapper, tenantId, mergedLeadId, actorUserId, roleCode);
            ensureMergeableLead(mergedLead, "被合并线索已转化，不能合并");
            ensureDuplicateLeadValue(masterLead, mergedLead, duplicateType);
            mergedLeads.add(mergedLead);
        }
        fillMasterLeadFromMergedLeads(leadMapper, masterLead, mergedLeads);
        migrateMergedLeadFollowRecords(tenantId, masterLeadId, mergedLeadIds);
        leadMapper.delete(tenantScope(tenantId).leadQuery().in("id", mergedLeadIds));
        writeTenantAuditLog(tenantId, actorUserId, "lead.merged",
                "合并重复线索，主线索=" + masterLeadId + "，被合并线索=" + mergedLeadIds
                        + "，重复原因=" + duplicateType + "，操作人=" + actorUserId);
        return row(
                "tenantId", tenantId,
                "masterLeadId", masterLeadId,
                "mergedLeadIds", mergedLeadIds,
                "mergedCount", mergedLeadIds.size(),
                "duplicateReason", duplicateType
        );
    }

    /**
     * 按最小 CRM 数据权限读取线索，普通成员必须同时命中本人负责人条件。
     */
    private Lead loadTenantLeadForRead(LeadMapper leadMapper, Long tenantId, Long leadId,
                                       Long currentUserId, String roleCode) {
        Long ownerScope = effectiveCrmOwnerScope(currentUserId, roleCode, null);
        QueryWrapper<Lead> query = tenantScope(tenantId).leadQuery().eq("id", leadId);
        if (ownerScope != null) {
            query.eq("owner_user_id", ownerScope);
        }
        Lead lead = leadMapper.selectOne(query);
        if (lead == null) {
            throw new IllegalArgumentException("线索不存在或不属于当前企业");
        }
        ensureCrmOwnerReadable(lead.getOwnerUserId(), currentUserId, roleCode);
        return lead;
    }

    /**
     * 校验线索可参与合并，已转化线索已有客户追溯关系，本轮不通过删除方式处理。
     */
    private void ensureMergeableLead(Lead lead, String message) {
        if ("converted".equals(lead.getStatus()) || lead.getConvertedCustomerId() != null) {
            throw new IllegalArgumentException(message);
        }
    }

    /**
     * 按指定重复维度校验两条线索确实可合并，避免前端伪造类型导致误删非重复线索。
     */
    private void ensureDuplicateLeadValue(Lead masterLead, Lead mergedLead, String duplicateType) {
        String masterValue = duplicateLeadValue(masterLead, duplicateType);
        String mergedValue = duplicateLeadValue(mergedLead, duplicateType);
        if (masterValue == null || mergedValue == null || !masterValue.equals(mergedValue)) {
            throw new IllegalArgumentException("只能合并相同重复维度的线索");
        }
    }

    /**
     * 读取线索重复维度值，邮箱统一小写比较，组合规则必须所有参与字段都存在。
     */
    private String duplicateLeadValue(Lead lead, String duplicateType) {
        if ("phone".equals(duplicateType)) {
            return normalizeLeadPhoneForCompare(lead.getPhone());
        }
        if ("email".equals(duplicateType)) {
            return normalizeLeadEmailForCompare(lead.getEmail());
        }
        String name = optionalString(lead.getName());
        String phone = normalizeLeadPhoneForCompare(lead.getPhone());
        String email = normalizeLeadEmailForCompare(lead.getEmail());
        if ("name_phone".equals(duplicateType) && name != null && phone != null) {
            return name + " / " + phone;
        }
        if ("name_email".equals(duplicateType) && name != null && email != null) {
            return name + " / " + email;
        }
        if ("name_phone_email".equals(duplicateType) && name != null && phone != null && email != null) {
            return name + " / " + phone + " / " + email;
        }
        return optionalString(lead.getName());
    }

    /**
     * 主线索缺少来源、负责人或联系方式时，从被合并线索继承已有信息；状态字段当前不伪造迁移。
     */
    private void fillMasterLeadFromMergedLeads(LeadMapper leadMapper, Lead masterLead, List<Lead> mergedLeads) {
        boolean changed = false;
        String source = optionalString(masterLead.getSource());
        String phone = optionalString(masterLead.getPhone());
        String email = optionalString(masterLead.getEmail());
        Long ownerUserId = masterLead.getOwnerUserId();
        for (Lead mergedLead : mergedLeads) {
            if (source == null) {
                String mergedSource = optionalString(mergedLead.getSource());
                if (mergedSource != null) {
                    source = mergedSource;
                    changed = true;
                }
            }
            if (ownerUserId == null && mergedLead.getOwnerUserId() != null) {
                ownerUserId = mergedLead.getOwnerUserId();
                changed = true;
            }
            if (phone == null) {
                String mergedPhone = optionalString(mergedLead.getPhone());
                if (mergedPhone != null) {
                    phone = mergedPhone;
                    changed = true;
                }
            }
            if (email == null) {
                String mergedEmail = optionalString(mergedLead.getEmail());
                if (mergedEmail != null) {
                    email = mergedEmail;
                    changed = true;
                }
            }
        }
        if (changed) {
            masterLead.updateBasicInfo(masterLead.getName(), source);
            masterLead.updateContactInfo(phone, email);
            if (masterLead.getOwnerUserId() == null && ownerUserId != null) {
                masterLead.assignOwner(ownerUserId);
            }
            updateTenantLeadWithinTenant(leadMapper, masterLead.getTenantId(), masterLead);
        }
    }

    /**
     * 将被合并线索的跟进记录迁移到主线索，保留销售沟通过程并限定当前租户范围。
     */
    private void migrateMergedLeadFollowRecords(Long tenantId, Long masterLeadId, List<Long> mergedLeadIds) {
        requireLeadFollowRecordMapper().update(null, new UpdateWrapper<LeadFollowRecord>()
                .eq("tenant_id", tenantId)
                .in("lead_id", mergedLeadIds)
                .set("lead_id", masterLeadId));
    }

    /**
     * 按当前租户和线索编号执行线索更新，避免前置读取之后又退化为只按主键写入。
     */
    private void updateTenantLeadWithinTenant(LeadMapper leadMapper, Long tenantId, Lead lead) {
        leadMapper.update(lead, tenantScope(tenantId).leadQuery().eq("id", lead.getId()));
    }

    /**
     * 读取重复合并线索编号，保留重复编号错误而不是静默去重，防止前端误提交造成误判。
     */
    private List<Long> mergeLeadIdsValue(Object value, Long masterLeadId) {
        if (!(value instanceof List)) {
            throw new IllegalArgumentException("请选择要合并的线索");
        }
        List<?> rawIds = (List<?>) value;
        if (rawIds.isEmpty()) {
            throw new IllegalArgumentException("请选择要合并的线索");
        }
        List<Long> leadIds = new ArrayList<>();
        for (Object rawId : rawIds) {
            Long leadId = longValue(rawId, "线索编号格式无效");
            if (masterLeadId.equals(leadId)) {
                throw new IllegalArgumentException("主线索不能同时作为被合并线索");
            }
            if (leadIds.contains(leadId)) {
                throw new IllegalArgumentException("被合并线索编号不能重复");
            }
            leadIds.add(leadId);
        }
        if (leadIds.size() > 100) {
            throw new IllegalArgumentException("单次最多合并 100 条线索");
        }
        return leadIds;
    }

    /**
     * 规范化重复线索合并维度，缺省保持名称维度兼容旧前端。
     */
    private String normalizeLeadDuplicateType(Object value) {
        String duplicateType = optionalString(value);
        if (duplicateType == null) {
            return "name";
        }
        if ("name".equals(duplicateType) || "phone".equals(duplicateType) || "email".equals(duplicateType)
                || "name_phone".equals(duplicateType) || "name_email".equals(duplicateType)
                || "name_phone_email".equals(duplicateType)) {
            return duplicateType;
        }
        throw new IllegalArgumentException("重复线索合并维度不支持");
    }

    /**
     * 规范化线索手机号比较值，去掉空白、横杠和括号，便于按电话识别重复线索。
     */
    private String normalizeLeadPhoneForCompare(Object value) {
        String phone = optionalString(value);
        if (phone == null) {
            return null;
        }
        String normalized = phone.replaceAll("[\\s\\-()]", "");
        return normalized.isEmpty() ? null : normalized;
    }

    /**
     * 规范化线索邮箱比较值，统一小写避免大小写差异造成重复合并漏检。
     */
    private String normalizeLeadEmailForCompare(Object value) {
        String email = optionalString(value);
        return email == null ? null : email.toLowerCase();
    }

    /**
     * 读取必填数字参数，供主线索编号等需要服务端可信编号的业务动作使用。
     */
    private Long longValue(Object value, String message) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        try {
            return Long.valueOf(String.valueOf(value).trim());
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException(message);
        }
    }

    /**
     * 读取可选文本参数，空白值统一转换为 null，便于数据库表达未填写。
     */
    private String optionalString(Object value) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return null;
        }
        return String.valueOf(value).trim();
    }

    /**
     * 计算 CRM 读取负责人范围：owner/admin 可使用请求筛选，其他租户角色只能使用当前登录用户编号。
     */
    private Long effectiveCrmOwnerScope(Long currentUserId, String roleCode, Long requestedOwnerUserId) {
        if (canReadAllCrm(roleCode)) {
            return requestedOwnerUserId;
        }
        return currentUserId;
    }

    /**
     * 判断当前租户角色是否拥有 CRM 全量读取范围，现阶段仅开放给 owner 和 admin。
     */
    private boolean canReadAllCrm(String roleCode) {
        return roleCode == null || "owner".equals(roleCode) || "admin".equals(roleCode);
    }

    /**
     * 对已加载实体再做负责人校验，避免异常 Mapper 或测试桩返回了不符合查询条件的数据。
     */
    private void ensureCrmOwnerReadable(Long ownerUserId, Long currentUserId, String roleCode) {
        if (canReadAllCrm(roleCode)) {
            return;
        }
        if (currentUserId == null || ownerUserId == null || !currentUserId.equals(ownerUserId)) {
            throw new IllegalStateException("无权读取该 CRM 数据");
        }
    }

    /**
     * 获取线索 Mapper，线索合并必须真实读取、更新和删除线索表。
     */
    private LeadMapper requireLeadMapper() {
        LeadMapper leadMapper = leadMapperProvider.getIfAvailable();
        if (leadMapper == null) {
            throw new IllegalStateException("线索查询组件不可用");
        }
        return leadMapper;
    }

    /**
     * 获取线索跟进记录 Mapper，合并时必须真实迁移跟进记录到主线索。
     */
    private LeadFollowRecordMapper requireLeadFollowRecordMapper() {
        if (leadFollowRecordMapper == null) {
            throw new IllegalStateException("线索跟进记录组件不可用");
        }
        return leadFollowRecordMapper;
    }

    /**
     * 写入租户侧线索合并审计，Mapper 缺失时保持静默兼容无数据库测试场景。
     */
    private void writeTenantAuditLog(Long tenantId, Long actorUserId, String action, String detail) {
        AuditLogMapper auditLogMapper = auditLogMapperProvider.getIfAvailable();
        if (auditLogMapper == null) {
            return;
        }
        auditLogMapper.insert(new AuditLog(null, tenantId, actorUserId, action, detail));
    }

    /**
     * 创建当前租户的查询工厂，CRM 读写入口必须通过该工厂追加租户边界。
     */
    private TenantScopedQueryFactory tenantScope(Long tenantId) {
        return TenantScopedQueryFactory.forTenant(tenantId);
    }

    /**
     * 按顺序构造接口返回行，保持旧控制台接口字段顺序稳定。
     */
    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
