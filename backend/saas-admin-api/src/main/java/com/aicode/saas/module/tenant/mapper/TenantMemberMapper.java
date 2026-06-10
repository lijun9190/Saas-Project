package com.aicode.saas.module.tenant.mapper;

import com.aicode.saas.module.tenant.model.TenantMember;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 企业成员 Mapper，负责 tenant_member 表的基础增删改查。
 */
public interface TenantMemberMapper extends BaseMapper<TenantMember> {

    /**
     * 锁定当前租户全部启用 owner，串行化 owner 停用、降级、授予和转移操作。
     */
    @Select("SELECT id, tenant_id, user_id, role_code, department_id, status, joined_at "
            + "FROM tenant_member WHERE tenant_id = #{tenantId} AND role_code = 'owner' "
            + "AND status = 'active' ORDER BY id FOR UPDATE")
    List<TenantMember> selectActiveOwnersForUpdate(@Param("tenantId") Long tenantId);
}
