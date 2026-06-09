const assert = require('assert')
const fs = require('fs')
const path = require('path')

function readProjectFile(relativePath) {
  return fs.readFileSync(path.resolve(__dirname, '..', '..', relativePath), 'utf8')
}

const highRiskPatchFiles = [
  'audit_log_structured_schema_patch.sql',
  'commercial_plan_entitlement_schema_patch.sql',
  'commercial_subscription_schema_patch.sql',
  'crm_advanced_report_relationship_schema_patch.sql',
  'crm_automation_execution_log_action_schema_patch.sql',
  'crm_automation_rule_structured_schema_patch.sql',
  'crm_contact_decision_chain_schema_patch.sql',
  'crm_contract_import_profile_schema_patch.sql',
  'crm_customer_note_soft_delete_schema_patch.sql',
  'crm_customer_owner_transfer_reason_schema_patch.sql',
  'crm_customer_profile_schema_patch.sql',
  'crm_extended_governance_schema_patch.sql',
  'crm_lead_attribution_schema_patch.sql',
  'crm_lead_import_profile_schema_patch.sql',
  'crm_opportunity_import_profile_schema_patch.sql',
  'crm_renewal_opportunity_source_schema_patch.sql',
  'crm_template_report_schema_patch.sql',
  'crm_tenant_lead_form_schema_patch.sql',
  'crm_tenant_numbering_rule_schema_patch.sql',
  'platform_ops_event_status_schema_patch.sql',
  'rbac_role_data_scope_schema_patch.sql',
  'report_view_field_config_schema_patch.sql',
  'tenant_department_schema_patch.sql',
  'user_session_version_schema_patch.sql'
]

function test(name, fn) {
  try {
    fn()
    console.log(`PASS ${name}`)
  } catch (error) {
    console.error(`FAIL ${name}`)
    throw error
  }
}

test('SQL patch 幂等性清单覆盖高风险脚本和后续处置边界', () => {
  const source = readProjectFile('docs/sql-patch-idempotency-checklist.md')

  highRiskPatchFiles.forEach(fileName => {
    assert(source.includes(fileName), `missing ${fileName}`)
  })
  assert(source.includes('6.2 优先幂等化'))
  assert(source.includes('迁移工具规划'))
  assert(source.includes('ALTER TABLE ADD COLUMN'))
  assert(source.includes('ADD INDEX'))
  assert(source.includes('CREATE TABLE'))
})

test('SQL patch 执行器策略明确 DELIMITER 脚本兼容边界', () => {
  const source = readProjectFile('docs/sql-patch-idempotency-checklist.md')
  ;[
    'MySQL CLI',
    'DELIMITER',
    'Spring JDBC',
    'Flyway',
    'Liquibase',
    '重写或拆分'
  ].forEach(keyword => {
    assert(source.includes(keyword), `missing ${keyword}`)
  })
})

test('SQL patch 幂等性清单不记录连接信息或凭据', () => {
  const source = readProjectFile('docs/sql-patch-idempotency-checklist.md').toLowerCase()
  ;['jdbc:', 'mysql://', 'password', 'passwd', 'secret', 'token=', 'apikey', 'api_key'].forEach(keyword => {
    assert(!source.includes(keyword), `sensitive keyword leaked: ${keyword}`)
  })
})

test('高风险 SQL patch 不保留顶层非幂等 DDL', () => {
  highRiskPatchFiles.forEach(fileName => {
    const source = readProjectFile(`backend/saas-admin-api/src/main/resources/db/${fileName}`)
    const statements = source
      .split(/\r?\n/)
      .filter(line => !line.trim().startsWith('--'))
      .join('\n')
      .split(';')

    const unsafeStatements = statements
      .map(statement => statement.replace(/\s+/g, ' ').trim())
      .filter(Boolean)
      .filter(statement => {
        const dynamicSql = /\bCREATE\s+PROCEDURE\b|\bPREPARE\b|\bEXECUTE\b|SET\s+@|CONCAT\s*\(/i.test(statement)
        if (dynamicSql) {
          return false
        }
        const rawCreateTable = /\bCREATE\s+TABLE\b(?!\s+IF\s+NOT\s+EXISTS)/i.test(statement)
        const rawAlterAdd = /\bALTER\s+TABLE\b.*\bADD\s+(COLUMN|INDEX|KEY|UNIQUE\s+KEY)\b/i.test(statement)
        const rawDropIndex = /\bDROP\s+INDEX\b/i.test(statement)
        return rawCreateTable || rawAlterAdd || rawDropIndex
      })

    assert.deepStrictEqual(unsafeStatements, [], `${fileName} contains unsafe top-level DDL`)
  })
})
