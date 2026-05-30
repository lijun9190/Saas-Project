package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.ContactMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.model.Contact;
import com.aicode.saas.module.crm.model.Customer;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户客户联系人查询服务，负责联系人列表、CSV 导出和 CSV 导入的租户边界与商业权益校验。
 */
@Service
public class TenantCustomerContactQueryService {
    private final ObjectProvider<CustomerMapper> customerMapperProvider;
    private final ObjectProvider<ContactMapper> contactMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;
    private final ObjectProvider<PlanEntitlementService> planEntitlementServiceProvider;

    /**
     * 注入联系人查询导入导出所需依赖，所有客户编号都必须先在当前租户边界内校验。
     */
    @Autowired
    public TenantCustomerContactQueryService(ObjectProvider<CustomerMapper> customerMapperProvider,
                                             ObjectProvider<ContactMapper> contactMapperProvider,
                                             ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                             ObjectProvider<PlanEntitlementService> planEntitlementServiceProvider) {
        this.customerMapperProvider = customerMapperProvider;
        this.contactMapperProvider = contactMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
        this.planEntitlementServiceProvider = planEntitlementServiceProvider;
    }

    /**
     * 查询当前租户客户联系人，普通成员必须先通过客户负责人范围校验。
     */
    public List<Map<String, Object>> tenantCustomerContacts(Long tenantId, Long customerId,
                                                            Long currentUserId, String roleCode) {
        CustomerMapper customerMapper = requireCustomerMapper();
        loadTenantCustomerForRead(customerMapper, tenantId, customerId, currentUserId, roleCode);
        List<Contact> contacts = requireContactMapper().selectList(tenantScope(tenantId)
                .contactQuery(customerId)
                .orderByDesc("is_primary")
                .orderByDesc("created_at"));
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Contact contact : contacts) {
            rows.add(contactRow(contact));
        }
        return rows;
    }

    /**
     * 导出客户联系人，导出前先校验客户读取权限，再消费套餐导出权益并写审计。
     */
    public Map<String, Object> exportTenantCustomerContacts(Long tenantId, Long actorUserId,
                                                            Long customerId, String roleCode) {
        CustomerMapper customerMapper = requireCustomerMapper();
        loadTenantCustomerForRead(customerMapper, tenantId, customerId, actorUserId, roleCode);
        ensureExportFeatureEnabled(tenantId);
        consumeMonthlyExportQuota(tenantId);
        List<Contact> contacts = requireContactMapper().selectList(tenantScope(tenantId)
                .contactQuery(customerId)
                .orderByDesc("is_primary")
                .orderByDesc("created_at"));
        writeTenantAuditLog(tenantId, actorUserId, "contact.exported",
                "客户 " + customerId + " 导出联系人 " + contacts.size() + " 条");
        return row(
                "filename", "customer-" + customerId + "-contacts.csv",
                "content", contactExportCsv(contacts),
                "count", contacts.size()
        );
    }

    /**
     * 导入当前租户指定客户联系人 CSV，租户和客户编号只取服务端上下文与路径参数。
     */
    @Transactional
    public Map<String, Object> importTenantCustomerContacts(Long tenantId, Long actorUserId,
                                                            Long customerId, Map<String, Object> body) {
        CustomerMapper customerMapper = requireCustomerMapper();
        loadTenantCustomerWithinTenant(customerMapper, tenantId, customerId);
        String content = stringValue(body.get("content"), "导入 CSV 内容不能为空");
        List<Contact> contacts = parseContactImportCsv(tenantId, customerId, content);
        if (contacts.isEmpty()) {
            throw new IllegalArgumentException("导入 CSV 至少需要一条联系人数据");
        }
        ContactMapper contactMapper = requireContactMapper();
        try {
            for (Contact contact : contacts) {
                // 主联系人导入必须维持同一客户只有一个主联系人，避免 CSV 批量导入破坏业务展示口径。
                clearOtherPrimaryContactsWhenNeeded(contactMapper, tenantId, customerId, contact.getPrimaryContact());
                insertContactWithPrimaryConflictHandling(contactMapper, contact);
            }
        } catch (DataIntegrityViolationException ex) {
            throw contactPrimaryConflictException();
        } catch (IllegalStateException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            throw new IllegalStateException("联系人导入失败，请稍后重试");
        }
        writeTenantAuditLog(tenantId, actorUserId, "contact.imported",
                "客户 " + customerId + " 导入联系人 " + contacts.size() + " 条");
        return row(
                "tenantId", tenantId,
                "customerId", customerId,
                "count", contacts.size()
        );
    }

    /**
     * 按当前租户和客户编号读取客户，确保导入不会落到其他企业客户下。
     */
    private Customer loadTenantCustomerWithinTenant(CustomerMapper customerMapper, Long tenantId, Long customerId) {
        Customer customer = customerMapper.selectOne(tenantScope(tenantId).customerQuery()
                .eq("id", customerId));
        if (customer == null) {
            throw new IllegalArgumentException("客户不存在或不属于当前企业");
        }
        return customer;
    }

    /**
     * 按最小 CRM 数据权限读取客户，普通成员必须同时命中本人负责人条件。
     */
    private Customer loadTenantCustomerForRead(CustomerMapper customerMapper, Long tenantId, Long customerId,
                                               Long currentUserId, String roleCode) {
        Long ownerScope = effectiveCrmOwnerScope(currentUserId, roleCode, null);
        QueryWrapper<Customer> query = tenantScope(tenantId).customerQuery().eq("id", customerId);
        if (ownerScope != null) {
            query.eq("owner_user_id", ownerScope);
        }
        Customer customer = customerMapper.selectOne(query);
        if (customer == null) {
            Customer tenantCustomer = customerMapper.selectOne(tenantScope(tenantId).customerQuery().eq("id", customerId));
            if (tenantCustomer == null) {
                throw new IllegalArgumentException("客户不存在或不属于当前企业");
            }
            throw new IllegalArgumentException("无权读取该 CRM 数据");
        }
        // 查询命中后仍做显式权限校验，防止测试桩或异常 Mapper 返回越权客户。
        ensureCrmOwnerReadable(customer.getOwnerUserId(), currentUserId, roleCode);
        return customer;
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
     * 校验客户负责人是否在当前用户可读范围内，避免角色编码遗漏时扩大读取范围。
     */
    private void ensureCrmOwnerReadable(Long ownerUserId, Long currentUserId, String roleCode) {
        if (canReadAllCrm(roleCode)) {
            return;
        }
        if (currentUserId == null || !currentUserId.equals(ownerUserId)) {
            throw new IllegalArgumentException("无权读取该 CRM 数据");
        }
    }

    /**
     * 判断租户角色是否具备 CRM 全量读取权限。
     */
    private boolean canReadAllCrm(String roleCode) {
        return "owner".equals(roleCode) || "admin".equals(roleCode) || "tenant_admin".equals(roleCode);
    }

    /**
     * 当导入行被设为主要联系人时，先取消同一客户下其他联系人主标记。
     */
    private void clearOtherPrimaryContactsWhenNeeded(ContactMapper mapper,
                                                     Long tenantId,
                                                     Long customerId,
                                                     Boolean primaryContact) {
        if (!Boolean.TRUE.equals(primaryContact)) {
            return;
        }
        mapper.update(null, new UpdateWrapper<Contact>()
                .set("is_primary", false)
                .eq("tenant_id", tenantId)
                .eq("customer_id", customerId)
                .eq("is_primary", true));
    }

    /**
     * 新增联系人时将数据库主联系人唯一约束冲突转换为稳定业务错误。
     */
    private void insertContactWithPrimaryConflictHandling(ContactMapper mapper, Contact contact) {
        try {
            mapper.insert(contact);
        } catch (DataIntegrityViolationException ex) {
            throw contactPrimaryConflictException();
        }
    }

    /**
     * 将联系人实体转换为租户 CRM 展示字段。
     */
    private Map<String, Object> contactRow(Contact contact) {
        return row(
                "id", contact.getId(),
                "tenantId", contact.getTenantId(),
                "customerId", contact.getCustomerId(),
                "name", contact.getName(),
                "title", contact.getTitle(),
                "phone", contact.getPhone(),
                "email", contact.getEmail(),
                "decisionRole", contact.getDecisionRole(),
                "decisionRelation", contact.getDecisionRelation(),
                "influenceLevel", contact.getInfluenceLevel(),
                "keyContact", contact.getKeyContact(),
                "department", contact.getDepartment(),
                "remark", contact.getRemark(),
                "primary", contact.getPrimaryContact()
        );
    }

    /**
     * 生成联系人导出 CSV，保持与前端导入模板相同的列顺序。
     */
    private String contactExportCsv(List<Contact> contacts) {
        StringBuilder content = new StringBuilder("联系人ID,客户ID,姓名,职务,电话,邮箱,决策角色,决策关系,影响力,关键联系人,部门,备注,主要联系人\n");
        for (Contact contact : contacts) {
            content.append(csvValue(contact.getId())).append(',')
                    .append(csvValue(contact.getCustomerId())).append(',')
                    .append(csvValue(contact.getName())).append(',')
                    .append(csvValue(contact.getTitle())).append(',')
                    .append(csvValue(contact.getPhone())).append(',')
                    .append(csvValue(contact.getEmail())).append(',')
                    .append(csvValue(contact.getDecisionRole())).append(',')
                    .append(csvValue(contact.getDecisionRelation())).append(',')
                    .append(csvValue(contact.getInfluenceLevel())).append(',')
                    .append(csvValue(Boolean.TRUE.equals(contact.getKeyContact()))).append(',')
                    .append(csvValue(contact.getDepartment())).append(',')
                    .append(csvValue(contact.getRemark())).append(',')
                    .append(csvValue(Boolean.TRUE.equals(contact.getPrimaryContact()))).append('\n');
        }
        return content.toString();
    }

    /**
     * 解析联系人导入 CSV，允许英文和中文表头，最终租户与客户编号统一来自服务端参数。
     */
    private List<Contact> parseContactImportCsv(Long tenantId, Long customerId, String content) {
        List<String> lines = csvLines(content);
        if (lines.isEmpty()) {
            return new ArrayList<>();
        }
        Map<String, Integer> headerIndexes = contactImportHeaderIndexes(csvColumns(lines.get(0), 1));
        List<Contact> contacts = new ArrayList<>();
        for (int i = 1; i < lines.size(); i++) {
            int lineNumber = i + 1;
            List<String> columns = csvColumns(lines.get(i), lineNumber);
            String name = requiredCsvColumn(columns, headerIndexes.get("name"), lineNumber, "联系人姓名不能为空");
            String title = optionalCsvColumn(columns, headerIndexes.get("title"));
            String phone = optionalCsvColumn(columns, headerIndexes.get("phone"));
            String email = optionalCsvColumn(columns, headerIndexes.get("email"));
            Boolean primaryContact = parseCsvBoolean(optionalCsvColumn(columns, headerIndexes.get("primary")));
            Contact contact = new Contact(null, tenantId, customerId, name, title, phone, email, primaryContact);
            contact.updateDecisionInfo(
                    optionalCsvColumn(columns, headerIndexes.get("decisionRole")),
                    optionalCsvColumn(columns, headerIndexes.get("decisionRelation")),
                    optionalCsvColumn(columns, headerIndexes.get("influenceLevel")),
                    parseCsvBoolean(optionalCsvColumn(columns, headerIndexes.get("keyContact"))),
                    optionalCsvColumn(columns, headerIndexes.get("department")),
                    optionalCsvColumn(columns, headerIndexes.get("remark"))
            );
            contacts.add(contact);
        }
        return contacts;
    }

    /**
     * 解析联系人导入表头，要求至少包含联系人姓名列。
     */
    private Map<String, Integer> contactImportHeaderIndexes(List<String> headers) {
        Map<String, Integer> indexes = new LinkedHashMap<>();
        for (int i = 0; i < headers.size(); i++) {
            String header = headers.get(i).trim();
            if ("name".equalsIgnoreCase(header) || "姓名".equals(header) || "联系人姓名".equals(header)) {
                indexes.put("name", i);
            } else if ("title".equalsIgnoreCase(header) || "职位".equals(header)) {
                indexes.put("title", i);
            } else if ("phone".equalsIgnoreCase(header) || "手机号".equals(header) || "电话".equals(header)) {
                indexes.put("phone", i);
            } else if ("email".equalsIgnoreCase(header) || "邮箱".equals(header)) {
                indexes.put("email", i);
            } else if ("primary".equalsIgnoreCase(header) || "主要联系人".equals(header)) {
                indexes.put("primary", i);
            } else if ("decisionRole".equalsIgnoreCase(header) || "决策角色".equals(header)) {
                indexes.put("decisionRole", i);
            } else if ("decisionRelation".equalsIgnoreCase(header) || "决策关系".equals(header)) {
                indexes.put("decisionRelation", i);
            } else if ("influenceLevel".equalsIgnoreCase(header) || "影响力".equals(header)) {
                indexes.put("influenceLevel", i);
            } else if ("keyContact".equalsIgnoreCase(header) || "关键联系人".equals(header)) {
                indexes.put("keyContact", i);
            } else if ("department".equalsIgnoreCase(header) || "部门".equals(header)) {
                indexes.put("department", i);
            } else if ("remark".equalsIgnoreCase(header) || "备注".equals(header)) {
                indexes.put("remark", i);
            }
        }
        if (!indexes.containsKey("name")) {
            throw new IllegalArgumentException("导入 CSV 缺少联系人姓名列");
        }
        return indexes;
    }

    /**
     * 将 CSV 文本拆成非空数据行。
     */
    private List<String> csvLines(String content) {
        List<String> lines = new ArrayList<>();
        for (String rawLine : content.split("\\r?\\n")) {
            if (!rawLine.trim().isEmpty()) {
                lines.add(rawLine);
            }
        }
        return lines;
    }

    /**
     * 按基础 CSV 规则解析一行，支持双引号转义。
     */
    private List<String> csvColumns(String line, int lineNumber) {
        List<String> columns = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < line.length(); i++) {
            char ch = line.charAt(i);
            if (ch == '"') {
                if (quoted && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    current.append('"');
                    i++;
                } else {
                    quoted = !quoted;
                }
            } else if (ch == ',' && !quoted) {
                columns.add(current.toString().trim());
                current.setLength(0);
            } else {
                current.append(ch);
            }
        }
        if (quoted) {
            throw new IllegalArgumentException("第 " + lineNumber + " 行引号未闭合");
        }
        columns.add(current.toString().trim());
        return columns;
    }

    /**
     * 读取必填 CSV 字段，空值直接返回业务可理解的行号错误。
     */
    private String requiredCsvColumn(List<String> columns, Integer index, int lineNumber, String message) {
        String value = optionalCsvColumn(columns, index);
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException("第 " + lineNumber + " 行" + message);
        }
        return value.trim();
    }

    /**
     * 读取可选 CSV 字段，缺列或空值都按 null 处理。
     */
    private String optionalCsvColumn(List<String> columns, Integer index) {
        if (index == null || index < 0 || index >= columns.size()) {
            return null;
        }
        String value = columns.get(index);
        return value == null || value.trim().isEmpty() ? null : value.trim();
    }

    /**
     * 将 CSV 布尔值解析为主要联系人标记，兼容中英文常见写法。
     */
    private Boolean parseCsvBoolean(String value) {
        if (value == null) {
            return false;
        }
        String normalized = value.trim().toLowerCase();
        return "true".equals(normalized) || "1".equals(normalized) || "yes".equals(normalized)
                || "y".equals(normalized) || "是".equals(value.trim());
    }

    /**
     * 将 CSV 字段按标准转义，避免逗号、引号或换行破坏导出结构。
     */
    private String csvValue(Object value) {
        if (value == null) {
            return "";
        }
        String text = String.valueOf(value);
        if (text.contains(",") || text.contains("\"") || text.contains("\n") || text.contains("\r")) {
            return "\"" + text.replace("\"", "\"\"") + "\"";
        }
        return text;
    }

    /**
     * 校验当前套餐是否允许导出，导出属于商业权益。
     */
    private void ensureExportFeatureEnabled(Long tenantId) {
        PlanEntitlementService entitlementService = planEntitlementServiceProvider.getIfAvailable();
        if (entitlementService != null) {
            entitlementService.ensureFeatureEnabled(tenantId, "export");
        }
    }

    /**
     * 消费月度导出额度，联系人导出与客户、线索导出共享套餐次数。
     */
    private void consumeMonthlyExportQuota(Long tenantId) {
        PlanEntitlementService entitlementService = planEntitlementServiceProvider.getIfAvailable();
        if (entitlementService != null) {
            entitlementService.consumeMonthlyExportQuota(tenantId);
        }
    }

    /**
     * 写入租户审计日志；测试或演示模式缺少 Mapper 时跳过持久化。
     */
    private void writeTenantAuditLog(Long tenantId, Long actorUserId, String action, String detail) {
        AuditLogMapper auditLogMapper = auditLogMapperProvider.getIfAvailable();
        if (auditLogMapper == null) {
            return;
        }
        auditLogMapper.insert(new AuditLog(null, tenantId, actorUserId, action, detail));
    }

    /**
     * 获取客户 Mapper，联系人查询导入导出必须依赖真实客户归属校验。
     */
    private CustomerMapper requireCustomerMapper() {
        CustomerMapper customerMapper = customerMapperProvider.getIfAvailable();
        if (customerMapper == null) {
            throw new IllegalStateException("客户数据源不可用");
        }
        return customerMapper;
    }

    /**
     * 获取联系人 Mapper，缺失时返回稳定业务错误而不是空指针。
     */
    private ContactMapper requireContactMapper() {
        ContactMapper contactMapper = contactMapperProvider.getIfAvailable();
        if (contactMapper == null) {
            throw new IllegalStateException("联系人数据源不可用");
        }
        return contactMapper;
    }

    /**
     * 创建当前租户查询工厂，统一追加 tenant_id 条件。
     */
    private TenantScopedQueryFactory tenantScope(Long tenantId) {
        return TenantScopedQueryFactory.forTenant(tenantId);
    }

    /**
     * 从请求体读取必填字符串字段。
     */
    private String stringValue(Object value, String message) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        return String.valueOf(value);
    }

    /**
     * 构造有序响应 Map，保持 API 返回字段稳定。
     */
    private Map<String, Object> row(Object... values) {
        Map<String, Object> row = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            row.put(String.valueOf(values[i]), values[i + 1]);
        }
        return row;
    }

    /**
     * 返回主联系人唯一约束的稳定业务错误。
     */
    private IllegalStateException contactPrimaryConflictException() {
        return new IllegalStateException("当前客户已存在主要联系人，请刷新后重试");
    }
}
