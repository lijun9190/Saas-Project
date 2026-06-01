package com.aicode.saas;

import com.aicode.saas.module.crm.mapper.AttachmentMapper;
import com.aicode.saas.module.crm.mapper.ContractMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.model.Attachment;
import com.aicode.saas.module.crm.model.Contract;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.service.LocalFileStorageService;
import com.aicode.saas.service.StorageProperties;
import com.aicode.saas.service.TenantAttachmentService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.ObjectProvider;

import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 租户合同附件服务测试，验证合同附件沿用合同所属客户的数据范围。
 */
class TenantContractAttachmentServiceTest {
    @TempDir
    Path tempDir;

    /**
     * 验证合同附件上传时会读取合同所属客户，并写入 contract 对象附件。
     */
    @Test
    void shouldUploadContractAttachmentWithinContractCustomerScope() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        ContractMapper contractMapper = mock(ContractMapper.class);
        AttachmentMapper attachmentMapper = mock(AttachmentMapper.class);
        when(contractMapper.selectOne(any(QueryWrapper.class))).thenReturn(new Contract(901L, 88L, 501L,
                301L, null, "HT-1", "合同", 100L, LocalDate.now(), null, null, "active", 10L));
        when(customerMapper.selectOne(any(QueryWrapper.class))).thenReturn(new Customer(501L, 88L, "未来客户", 10L, null, "陈总"));
        when(attachmentMapper.insert(any(Attachment.class))).thenAnswer(invocation -> {
            Attachment attachment = invocation.getArgument(0);
            attachment.assignIdForTest(8001L);
            return 1;
        });
        TenantAttachmentService service = newService(attachmentMapper, customerMapper, contractMapper, null, null);

        Map<String, Object> row = service.upload(88L, 10L, "member", "contract", 901L,
                map("fileName", "签署凭证.pdf", "contentType", "application/pdf", "content", "ok"));

        assertEquals("contract", row.get("objectType"));
        assertEquals(901L, row.get("objectId"));
        assertEquals(501L, row.get("customerId"));
    }

    private TenantAttachmentService newService(AttachmentMapper a, CustomerMapper c, ContractMapper contract, Object t, Object v) {
        StorageProperties properties = new StorageProperties();
        properties.setRootPath(tempDir.toString());
        return new TenantAttachmentService(provider(a), provider(c), provider(contract), missingProvider(), missingProvider(),
                new LocalFileStorageService(properties));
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
}
