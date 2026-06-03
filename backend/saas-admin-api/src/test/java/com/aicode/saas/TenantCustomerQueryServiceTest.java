package com.aicode.saas;

import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.ContactMapper;
import com.aicode.saas.module.crm.mapper.CustomerNoteMapper;
import com.aicode.saas.module.crm.mapper.CustomerLifecycleHistoryMapper;
import com.aicode.saas.module.crm.mapper.CustomerOwnerHistoryMapper;
import com.aicode.saas.module.crm.mapper.FollowTaskMapper;
import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.model.Contact;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.CustomerNote;
import com.aicode.saas.module.crm.model.CustomerLifecycleHistory;
import com.aicode.saas.module.crm.model.CustomerOwnerHistory;
import com.aicode.saas.module.crm.model.FollowTask;
import com.aicode.saas.module.crm.model.Lead;
import com.aicode.saas.module.crm.model.Opportunity;
import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.system.mapper.UserAccountMapper;
import com.aicode.saas.module.system.model.UserAccount;
import com.aicode.saas.module.tenant.mapper.TenantDepartmentMapper;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.aicode.saas.module.tenant.model.TenantDepartment;
import com.aicode.saas.module.tenant.model.TenantMember;
import com.aicode.saas.service.PlanEntitlementService;
import com.aicode.saas.service.RbacPermissionService;
import com.aicode.saas.service.TenantCustomerQueryService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户客户查询服务测试，验证客户列表、分页和详情从旧控制台门面拆入独立客户查询领域服务。
 */
class TenantCustomerQueryServiceTest {

    /**
     * 验证普通成员客户列表固定当前负责人范围，并在当前租户边界内按关键字查询。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldLoadCustomersWithinMemberScope() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        Customer customer = new Customer(501L, 88L, "未来客户", 10L, null, "陈总");
        customer.updatePriority("high");
        customer.updateProfile("软件服务", "华东", "100-499人", "enterprise",
                "active", "referral", LocalDateTime.of(2026, 5, 1, 10, 30), "healthy");
        when(customerMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(customer));
        when(userAccountMapper.selectById(10L))
                .thenReturn(new UserAccount(10L, "销售一号", "sales@example.com", "[REDACTED]"));
        TenantCustomerQueryService service = new TenantCustomerQueryService(provider(customerMapper),
                provider(userAccountMapper));

        List<Map<String, Object>> rows = service.tenantCustomers(88L, "未来", 10L, "member");

        assertEquals(1, rows.size());
        assertEquals(501L, rows.get(0).get("id"));
        assertEquals("销售一号", rows.get(0).get("owner"));
        assertEquals("high", rows.get(0).get("priority"));
        assertEquals("软件服务", rows.get(0).get("industry"));
        assertEquals("华东", rows.get(0).get("region"));
        assertEquals("100-499人", rows.get(0).get("companySize"));
        assertEquals("enterprise", rows.get(0).get("customerType"));
        assertEquals("active", rows.get(0).get("lifecycleStage"));
        assertEquals("referral", rows.get(0).get("source"));
        assertEquals(LocalDateTime.of(2026, 5, 1, 10, 30), rows.get(0).get("lastDealAt"));
        assertEquals("healthy", rows.get(0).get("healthStatus"));
        ArgumentCaptor<QueryWrapper> queryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(customerMapper).selectList(queryCaptor.capture());
        String sql = queryCaptor.getValue().getSqlSegment();
        assertTrue(sql.contains("tenant_id"));
        assertTrue(sql.contains("owner_user_id"));
        assertTrue(sql.contains("name"));
        assertTrue(queryCaptor.getValue().getParamNameValuePairs().containsValue(88L));
        assertTrue(queryCaptor.getValue().getParamNameValuePairs().containsValue(10L));
    }

    /**
     * 验证部门主管读取客户时会收敛到本部门及下级部门成员，不能依赖前端传参扩大范围。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldLoadCustomersWithinDepartmentManagerDataScope() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        TenantDepartmentMapper tenantDepartmentMapper = mock(TenantDepartmentMapper.class);
        when(tenantMemberMapper.selectOne(any(QueryWrapper.class))).thenReturn(member(1L, 88L, 10L, "department_manager", 100L));
        when(tenantDepartmentMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new TenantDepartment(100L, 88L, null, "销售部"),
                new TenantDepartment(101L, 88L, 100L, "华东组")
        ));
        when(tenantMemberMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                member(1L, 88L, 10L, "department_manager", 100L),
                member(2L, 88L, 11L, "member", 101L)
        ));
        when(customerMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new Customer(501L, 88L, "主管客户", 10L, null, "陈总"),
                new Customer(502L, 88L, "下级客户", 11L, null, "李总")
        ));
        TenantCustomerQueryService service = new TenantCustomerQueryService(provider(customerMapper), missingProvider());
        service.setDataScopeDependencies(provider(new RbacPermissionService(emptyProvider(), emptyProvider(),
                        emptyProvider(), emptyProvider())),
                provider(tenantMemberMapper), provider(tenantDepartmentMapper));

        List<Map<String, Object>> rows = service.tenantCustomers(88L, null, 10L, "department_manager");

        assertEquals(2, rows.size());
        ArgumentCaptor<QueryWrapper> queryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(customerMapper).selectList(queryCaptor.capture());
        String sql = queryCaptor.getValue().getSqlSegment();
        assertTrue(sql.contains("tenant_id"));
        assertTrue(sql.contains("owner_user_id"));
        assertTrue(sql.contains("IN"));
        assertTrue(queryCaptor.getValue().getParamNameValuePairs().containsValue(10L));
        assertTrue(queryCaptor.getValue().getParamNameValuePairs().containsValue(11L));
    }

    /**
     * 验证客户分页会规范化分页参数并保留租户、负责人和优先级筛选边界。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldPageCustomersWithinTenantAndPriorityScope() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        Page<Customer> pageResult = new Page<>(1, 10);
        pageResult.setRecords(Collections.singletonList(new Customer(502L, 88L, "VIP客户", 20L, null, "王总")));
        pageResult.setTotal(1);
        when(customerMapper.selectPage(any(Page.class), any(QueryWrapper.class))).thenReturn(pageResult);
        TenantCustomerQueryService service = new TenantCustomerQueryService(provider(customerMapper), missingProvider());

        Map<String, Object> page = service.tenantCustomersPage(88L, null, "vip", 0, 200, 10L, "tenant_admin");

        assertEquals(1L, page.get("page"));
        assertEquals(10L, page.get("pageSize"));
        assertEquals(1L, page.get("total"));
        ArgumentCaptor<Page> pageCaptor = ArgumentCaptor.forClass(Page.class);
        ArgumentCaptor<QueryWrapper> queryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(customerMapper).selectPage(pageCaptor.capture(), queryCaptor.capture());
        assertEquals(1L, pageCaptor.getValue().getCurrent());
        assertEquals(100L, pageCaptor.getValue().getSize());
        String sql = queryCaptor.getValue().getSqlSegment();
        assertTrue(sql.contains("tenant_id"));
        assertTrue(sql.contains("priority"));
        assertTrue(queryCaptor.getValue().getParamNameValuePairs().containsValue(88L));
        assertTrue(queryCaptor.getValue().getParamNameValuePairs().containsValue("vip"));
    }

    /**
     * 验证客户详情读取不到当前租户和负责人范围内记录时返回清晰业务错误。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectCustomerDetailOutsideReadableScope() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        when(customerMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        TenantCustomerQueryService service = new TenantCustomerQueryService(provider(customerMapper), missingProvider());

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> service.tenantCustomerDetail(88L, 501L, 10L, "member"));

        assertEquals("客户不存在或不属于当前企业", exception.getMessage());
        ArgumentCaptor<QueryWrapper> queryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(customerMapper).selectOne(queryCaptor.capture());
        String sql = queryCaptor.getValue().getSqlSegment();
        assertTrue(sql.contains("tenant_id"));
        assertTrue(sql.contains("id"));
        assertTrue(sql.contains("owner_user_id"));
    }

    /**
     * 验证客户时间线复用客户读取守卫，并只聚合当前租户当前客户的联系人和商机事件。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldBuildCustomerTimelineWithinTenantAndCustomerScope() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        ContactMapper contactMapper = mock(ContactMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        CustomerLifecycleHistoryMapper lifecycleHistoryMapper = mock(CustomerLifecycleHistoryMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        Customer customer = new Customer(501L, 88L, "未来客户", 10L, null, "陈总");
        ReflectionTestUtils.setField(customer, "createdAt", LocalDateTime.of(2026, 5, 20, 9, 0));
        Contact contact = new Contact(301L, 88L, 501L, "陈总", "CEO", "13800000000", "chen@example.com", true);
        ReflectionTestUtils.setField(contact, "createdAt", LocalDateTime.of(2026, 5, 20, 11, 0));
        Contact foreignContact = new Contact(302L, 99L, 501L, "外部联系人", "CTO", null, null, false);
        ReflectionTestUtils.setField(foreignContact, "createdAt", LocalDateTime.of(2026, 5, 20, 12, 0));
        Opportunity opportunity = new Opportunity(901L, 88L, 501L, "年度采购", 10L,
                100000, "proposal", null, null);
        ReflectionTestUtils.setField(opportunity, "createdAt", LocalDateTime.of(2026, 5, 20, 10, 0));
        when(customerMapper.selectOne(any(QueryWrapper.class))).thenReturn(customer);
        when(contactMapper.selectList(any(QueryWrapper.class))).thenReturn(java.util.Arrays.asList(contact, foreignContact));
        when(opportunityMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(opportunity));
        CustomerLifecycleHistory lifecycleHistory = new CustomerLifecycleHistory(801L, 88L, 501L,
                "active", "won", 10L, "客户已成交");
        ReflectionTestUtils.setField(lifecycleHistory, "changedAt", LocalDateTime.of(2026, 5, 20, 12, 0));
        when(lifecycleHistoryMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(lifecycleHistory));
        AuditLog mergeLog = new AuditLog(901L, 88L, 10L, "customer.merged",
                "合并重复客户，主客户=501，被合并客户=[502]，重复原因=name");
        ReflectionTestUtils.setField(mergeLog, "createdAt", LocalDateTime.of(2026, 5, 20, 13, 0));
        when(auditLogMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(mergeLog));
        TenantCustomerQueryService service = new TenantCustomerQueryService(provider(customerMapper), missingProvider(),
                provider(contactMapper), provider(opportunityMapper), missingProvider(), missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), provider(auditLogMapper),
                missingProvider());
        service.setCustomerLifecycleHistoryMapperProvider(provider(lifecycleHistoryMapper));

        List<Map<String, Object>> timeline = service.tenantCustomerTimeline(88L, 501L, 10L, "member");

        assertEquals(5, timeline.size());
        assertEquals("customer_merged", timeline.get(0).get("type"));
        assertEquals("customer_lifecycle_changed", timeline.get(1).get("type"));
        assertEquals("contact", timeline.get(2).get("type"));
        assertEquals("opportunity", timeline.get(3).get("type"));
        assertEquals("customer_created", timeline.get(4).get("type"));
        assertTrue(String.valueOf(timeline.get(2).get("detail")).contains("陈总"));
        assertTrue(String.valueOf(timeline).contains("年度采购"));
        assertTrue(String.valueOf(timeline).contains("客户已成交"));
        assertTrue(String.valueOf(timeline).contains("被合并客户=[502]"));
        assertTrue(!String.valueOf(timeline).contains("外部联系人"));
        verify(customerMapper).selectOne(any(QueryWrapper.class));
        verify(contactMapper).selectList(any(QueryWrapper.class));
        verify(opportunityMapper).selectList(any(QueryWrapper.class));
        verify(auditLogMapper).selectList(any(QueryWrapper.class));
    }

    /**
     * 验证客户详情聚合客户 360 基础视图，并过滤异常 Mapper 返回的跨租户或跨客户数据。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldBuildCustomer360DetailWithinReadableScope() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        ContactMapper contactMapper = mock(ContactMapper.class);
        CustomerNoteMapper customerNoteMapper = mock(CustomerNoteMapper.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        CustomerOwnerHistoryMapper ownerHistoryMapper = mock(CustomerOwnerHistoryMapper.class);
        Customer customer = new Customer(501L, 88L, "未来客户", 10L, 301L, "陈总");
        when(customerMapper.selectOne(any(QueryWrapper.class))).thenReturn(customer);
        Contact contact = new Contact(401L, 88L, 501L, "陈总", "CEO", "13800000000", "chen@example.com", true);
        Contact foreignContact = new Contact(402L, 99L, 501L, "跨租户联系人", "CTO", null, null, false);
        when(contactMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(contact, foreignContact));
        CustomerNote note = new CustomerNote(601L, 88L, 501L, 10L, "预算已确认");
        CustomerNote otherCustomerNote = new CustomerNote(602L, 88L, 999L, 10L, "其他客户备注");
        CustomerNote deletedNote = new CustomerNote(603L, 88L, 501L, 10L, "已删除备注");
        deletedNote.markDeleted(10L, LocalDateTime.now());
        when(customerNoteMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(note, otherCustomerNote,
                deletedNote));
        FollowTask task = new FollowTask(701L, 88L, 10L, "customer", 501L,
                "电话回访", "确认合同周期", LocalDateTime.now().plusDays(1));
        FollowTask otherSourceTask = new FollowTask(702L, 88L, 10L, "customer", 999L,
                "其他客户任务", "", LocalDateTime.now().plusDays(1));
        when(followTaskMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(task, otherSourceTask));
        Opportunity opportunity = new Opportunity(801L, 88L, 501L, "年度采购", 10L,
                1000000, "proposal", LocalDate.now().plusDays(7), null);
        Opportunity foreignOpportunity = new Opportunity(802L, 99L, 501L, "跨租户商机", 10L,
                900000, "proposal", LocalDate.now().plusDays(7), null);
        when(opportunityMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(opportunity, foreignOpportunity));
        Lead sourceLead = new Lead(301L, 88L, "官网线索", "官网", 10L);
        when(leadMapper.selectOne(any(QueryWrapper.class))).thenReturn(sourceLead);
        CustomerOwnerHistory ownerHistory = new CustomerOwnerHistory(901L, 88L, 501L, 9L, 10L, 20L);
        CustomerOwnerHistory foreignOwnerHistory = new CustomerOwnerHistory(902L, 99L, 501L, 8L, 10L, 20L);
        when(ownerHistoryMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(ownerHistory, foreignOwnerHistory));
        TenantCustomerQueryService service = new TenantCustomerQueryService(provider(customerMapper), missingProvider(),
                provider(contactMapper), provider(opportunityMapper), provider(leadMapper), provider(followTaskMapper),
                provider(ownerHistoryMapper), provider(customerNoteMapper), missingProvider(), missingProvider(),
                missingProvider(), missingProvider());

        Map<String, Object> detail = service.tenantCustomerDetail(88L, 501L, 10L, "member");

        assertEquals(501L, detail.get("id"));
        assertEquals("未来客户", detail.get("name"));
        List<Map<String, Object>> contacts = (List<Map<String, Object>>) detail.get("contacts");
        assertEquals(1, contacts.size());
        assertEquals("陈总", contacts.get(0).get("name"));
        List<Map<String, Object>> notes = (List<Map<String, Object>>) detail.get("notes");
        assertEquals(1, notes.size());
        assertEquals("预算已确认", notes.get(0).get("content"));
        assertTrue(!String.valueOf(detail).contains("已删除备注"));
        List<Map<String, Object>> followTasks = (List<Map<String, Object>>) detail.get("followTasks");
        assertEquals(1, followTasks.size());
        assertEquals("电话回访", followTasks.get(0).get("title"));
        List<Map<String, Object>> opportunities = (List<Map<String, Object>>) detail.get("opportunities");
        assertEquals(1, opportunities.size());
        assertEquals("年度采购", opportunities.get(0).get("name"));
        Map<String, Object> sourceLeadRow = (Map<String, Object>) detail.get("sourceLead");
        assertEquals("官网线索", sourceLeadRow.get("name"));
        assertEquals("官网", sourceLeadRow.get("source"));
        List<Map<String, Object>> ownerHistories = (List<Map<String, Object>>) detail.get("ownerHistories");
        assertEquals(1, ownerHistories.size());
        assertEquals(9L, ownerHistories.get(0).get("fromOwnerUserId"));
        Map<String, Object> customer360Summary = (Map<String, Object>) detail.get("customer360Summary");
        assertEquals(1, customer360Summary.get("contactCount"));
        assertEquals(1, customer360Summary.get("openOpportunityCount"));
        assertEquals(1000000L, customer360Summary.get("openOpportunityAmountCent"));
        assertTrue(!String.valueOf(detail).contains("跨租户联系人"));
        assertTrue(!String.valueOf(detail).contains("其他客户备注"));
        assertTrue(!String.valueOf(detail).contains("跨租户商机"));
    }

    /**
     * 验证重点客户视图只返回当前成员可见的 high/vip 客户，并补充推进中商机摘要。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldLoadPriorityCustomersWithinReadableScope() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        Customer vipCustomer = new Customer(901L, 88L, "重点客户", 10L, null, "陈总");
        vipCustomer.updatePriority("vip");
        Customer highCustomer = new Customer(902L, 88L, "高优客户", 10L, null, "李总");
        highCustomer.updatePriority("high");
        Customer normalCustomer = new Customer(903L, 88L, "普通客户", 10L, null, "王总");
        Customer otherOwner = new Customer(904L, 88L, "他人重点", 11L, null, "赵总");
        otherOwner.updatePriority("vip");
        when(customerMapper.selectList(any(QueryWrapper.class)))
                .thenReturn(java.util.Arrays.asList(vipCustomer, highCustomer, normalCustomer, otherOwner));
        Opportunity openOpportunity = new Opportunity(801L, 88L, 901L, "重点续费", 10L,
                500000, "proposal", LocalDate.now().plusDays(3), null);
        Opportunity wonOpportunity = new Opportunity(802L, 88L, 901L, "历史赢单", 10L,
                200000, "won", LocalDate.now(), null);
        wonOpportunity.changeStage("won", "won");
        Opportunity highOpportunity = new Opportunity(803L, 88L, 902L, "高优报价", 10L,
                300000, "qualified", LocalDate.now().plusDays(6), null);
        Opportunity otherOwnerOpportunity = new Opportunity(804L, 88L, 904L, "他人商机", 11L,
                900000, "proposal", LocalDate.now().plusDays(2), null);
        when(opportunityMapper.selectList(any(QueryWrapper.class)))
                .thenReturn(java.util.Arrays.asList(openOpportunity, wonOpportunity, highOpportunity, otherOwnerOpportunity));
        TenantCustomerQueryService service = new TenantCustomerQueryService(provider(customerMapper), missingProvider(),
                missingProvider(), provider(opportunityMapper), missingProvider(), missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                missingProvider());

        List<Map<String, Object>> rows = service.tenantPriorityCustomers(88L, 10L, "member");

        assertEquals(2, rows.size());
        assertEquals(901L, rows.get(0).get("id"));
        assertEquals("重点客户", rows.get(0).get("priorityName"));
        assertEquals(100, rows.get(0).get("customerScore"));
        assertEquals("高价值", rows.get(0).get("customerScoreLevel"));
        assertEquals(1, rows.get(0).get("openOpportunityCount"));
        assertEquals(500000L, rows.get(0).get("openOpportunityAmountCent"));
        assertEquals(LocalDate.now().plusDays(3), rows.get(0).get("nearestExpectedCloseDate"));
        assertEquals(902L, rows.get(1).get("id"));
        assertEquals("重点关注", rows.get(1).get("customerScoreLevel"));
        assertEquals(1, rows.get(1).get("openOpportunityCount"));
        assertTrue(!String.valueOf(rows).contains("普通客户"));
        assertTrue(!String.valueOf(rows).contains("他人重点"));
    }

    /**
     * 验证客户导出先校验套餐导出权益，再按当前角色范围导出 CSV 并写入审计。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldExportTenantCustomersWithinReadableScopeAndWriteAuditLog() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        PlanEntitlementService entitlementService = mock(PlanEntitlementService.class);
        Customer customer = new Customer(501L, 88L, "未来客户", 10L, null, "陈总");
        customer.updatePriority("vip");
        customer.updateProfile("软件服务", "华东", "100-499人", "enterprise",
                "active", "referral", LocalDateTime.of(2026, 5, 1, 10, 30), "healthy");
        when(customerMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(customer));
        TenantCustomerQueryService service = new TenantCustomerQueryService(provider(customerMapper), missingProvider(),
                provider(auditLogMapper), provider(entitlementService));

        Map<String, Object> exported = service.exportTenantCustomers(88L, 10L, "member");

        assertEquals("customers-88.csv", exported.get("filename"));
        assertEquals(1, exported.get("count"));
        assertTrue(String.valueOf(exported.get("content")).contains("客户ID,客户名称,联系人"));
        assertTrue(String.valueOf(exported.get("content")).contains("未来客户"));
        assertTrue(String.valueOf(exported.get("content")).contains("行业,地区,规模,客户类型,生命周期,客户来源,最近成交时间,健康状态"));
        assertTrue(String.valueOf(exported.get("content")).contains("软件服务,华东,100-499人,enterprise,active,referral,2026-05-01T10:30,healthy"));
        verify(entitlementService).ensureFeatureEnabled(88L, "export");
        verify(entitlementService).consumeMonthlyExportQuota(88L);
        ArgumentCaptor<QueryWrapper> queryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(customerMapper).selectList(queryCaptor.capture());
        String sql = queryCaptor.getValue().getSqlSegment();
        assertTrue(sql.contains("tenant_id"));
        assertTrue(sql.contains("owner_user_id"));
        ArgumentCaptor<AuditLog> auditCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditCaptor.capture());
        assertEquals(88L, auditCaptor.getValue().getTenantId());
        assertEquals(10L, auditCaptor.getValue().getActorUserId());
        assertEquals("customer.exported", auditCaptor.getValue().getAction());
    }

    /**
     * 验证客户导入忽略前端伪造租户和负责人，按服务端上下文写入并在成功后记录审计。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldImportTenantCustomersWithinCurrentTenantAndWriteAuditLog() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        TenantCustomerQueryService service = new TenantCustomerQueryService(provider(customerMapper), missingProvider(),
                provider(auditLogMapper), missingProvider());

        Map<String, Object> result = service.importTenantCustomers(88L, 10L, map(
                "tenantId", 999L,
                "ownerUserId", 777L,
                "content", "name,contactName\n未来客户,陈总\n北辰客户,李总\n"
        ));

        assertEquals(88L, result.get("tenantId"));
        assertEquals(2, result.get("count"));
        ArgumentCaptor<Customer> customerCaptor = ArgumentCaptor.forClass(Customer.class);
        verify(customerMapper, org.mockito.Mockito.times(2)).insert(customerCaptor.capture());
        assertEquals(88L, customerCaptor.getAllValues().get(0).getTenantId());
        assertEquals(10L, customerCaptor.getAllValues().get(0).getOwnerUserId());
        assertEquals("未来客户", customerCaptor.getAllValues().get(0).getName());
        assertEquals("陈总", customerCaptor.getAllValues().get(0).getContactName());
        verify(auditLogMapper).insert(any(AuditLog.class));
    }

    /**
     * 验证客户导入行数据缺失时返回行号错误，并且不会写入部分脏数据或成功审计。
     */
    @Test
    void shouldRejectCustomerImportWhenRequiredColumnMissing() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        TenantCustomerQueryService service = new TenantCustomerQueryService(provider(customerMapper), missingProvider(),
                provider(auditLogMapper), missingProvider());

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> service.importTenantCustomers(88L, 10L, map("content", "name,contactName\n未来客户,\n")));

        assertEquals("第 2 行联系人姓名不能为空", exception.getMessage());
        verify(customerMapper, never()).insert(any(Customer.class));
        verify(auditLogMapper, never()).insert(any(AuditLog.class));
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> missingProvider() {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(null);
        return provider;
    }

    private Map<String, Object> map(Object... values) {
        java.util.Map<String, Object> data = new java.util.LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> emptyProvider() {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(null);
        return provider;
    }

    private TenantMember member(Long id, Long tenantId, Long userId, String roleCode, Long departmentId) {
        TenantMember member = new TenantMember(id, tenantId, userId, roleCode);
        member.assignDepartment(departmentId);
        return member;
    }
}
