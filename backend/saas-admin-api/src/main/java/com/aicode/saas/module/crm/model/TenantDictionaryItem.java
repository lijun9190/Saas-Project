package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 租户业务字典项模型，保存受控字典的编码、名称、排序和启停状态。
 */
@TableName("crm_tenant_dictionary_item")
public class TenantDictionaryItem {
    @TableId
    private Long id;
    private Long tenantId;
    private String dictionaryType;
    private String itemCode;
    private String itemName;
    private Integer sortOrder;
    private Boolean enabled;
    private Boolean builtIn;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口。
     */
    public TenantDictionaryItem() {
    }

    /**
     * 创建字典项，平台默认项 tenantId 为空，租户覆盖项绑定当前租户。
     */
    public TenantDictionaryItem(Long id, Long tenantId, String dictionaryType, String itemCode,
                                String itemName, Integer sortOrder, Boolean enabled, Boolean builtIn) {
        this.id = id;
        this.tenantId = tenantId;
        this.dictionaryType = dictionaryType;
        this.itemCode = itemCode;
        this.itemName = itemName;
        this.sortOrder = sortOrder == null ? 0 : sortOrder;
        this.enabled = enabled == null || enabled;
        this.builtIn = builtIn != null && builtIn;
        this.createdAt = LocalDateTime.now();
        this.updatedAt = this.createdAt;
    }

    /**
     * 调整字典项启停状态，已引用字典项通过停用保留历史含义。
     */
    public void changeEnabled(boolean enabled) {
        this.enabled = enabled;
        this.updatedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public String getDictionaryType() { return dictionaryType; }
    public String getItemCode() { return itemCode; }
    public String getItemName() { return itemName; }
    public Integer getSortOrder() { return sortOrder == null ? 0 : sortOrder; }
    public Boolean getEnabled() { return enabled == null || enabled; }
    public Boolean getBuiltIn() { return builtIn != null && builtIn; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
