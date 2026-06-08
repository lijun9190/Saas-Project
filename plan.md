# 当前任务执行单

## 状态

- 来源：`review.md`、`procedure.md`
- 当前阶段：Claude Review 整改闭环。
- 下一步待领取：5.1 附件真实类型识别。
- 当前目标：服务端识别附件真实 MIME，避免只相信扩展名和前端声明的 `contentType`。
- 暂缓范围：附件上传下载流式改造、对象存储、异步安全扫描。

## 后续待领取步骤

### 5.1 `[ ]` 附件真实类型识别

范围：

- 调整 `backend/saas-admin-api/src/main/java/com/aicode/saas/service/LocalFileStorageService.java` 和附件上传链路。
- 服务端读取文件头部字节识别真实类型，保存服务端判定后的安全 MIME。
- 扩展名、声明 MIME 和真实类型冲突时，以服务端识别为准；无法识别时使用 `application/octet-stream` 并强制附件下载。
- 文档类附件的异步安全扫描仅做后续规划，不阻塞本步骤。

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantAttachmentServiceTest,TenantFileStorageServiceTest,TenantCustomerAttachmentServiceTest,TenantContractAttachmentServiceTest,TenantTicketAttachmentServiceTest,TenantVisitAttachmentServiceTest,TenantApprovalAttachmentControllerTest" test`
