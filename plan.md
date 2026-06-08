# 当前任务执行单

## 状态

- 来源：`review.md`、`procedure.md`
- 当前阶段：Claude Review 整改闭环。
- 下一步待领取：5.2 附件上传下载流式改造。
- 当前目标：附件上传下载不再把二进制内容全量嵌入 JSON，降低并发内存压力。
- 暂缓范围：对象存储、异步安全扫描、生产限速与签名下载。

## 后续待领取步骤

### 5.2 `[ ]` 附件上传下载流式改造

范围：

- 对应 `review.md` 第 9 条。
- 上传从 JSON 中的完整字节数组改为 multipart 或等价的流式写入。
- 下载从 JSON bytes 改为 `ResponseEntity<Resource>` 或 `StreamingResponseBody`。
- 保留租户隔离、对象权限、容量限额、附件审计和删除逻辑。
- 前端附件 API 和对应页面上传下载调用同步调整。

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantAttachmentServiceTest,TenantFileStorageServiceTest,TenantCustomerAttachmentServiceTest,TenantContractAttachmentServiceTest,TenantTicketAttachmentServiceTest,TenantVisitAttachmentServiceTest,TenantApprovalAttachmentControllerTest" test`
- `cd web-admin && npm run test`
- `cd web-admin && npm run build`
