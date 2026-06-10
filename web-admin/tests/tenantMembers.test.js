const assert = require('assert')
const fs = require('fs')
const path = require('path')

function test(name, fn) {
  try {
    fn()
    console.log(`PASS ${name}`)
  } catch (error) {
    console.error(`FAIL ${name}`)
    throw error
  }
}

function readProjectFile(relativePath) {
  return fs.readFileSync(path.join(__dirname, '..', relativePath), 'utf8')
}

// 加载成员页面组件 options，用于直接验证 methods 行为而不是只做源码字符串断言。
function loadTenantMembersComponent() {
  const source = readProjectFile('src/views/TenantMembers.vue')
  const script = source.match(/<script>([\s\S]*?)<\/script>/)[1]
    .replace(/import \{[\s\S]*?} from '..\/api\/tenant'\r?\n/, '')
    .replace(/import buttonPermissionHelper from '..\/utils\/buttonPermissions'\r?\n/, '')
    .replace(/export default/, 'return')
  const factory = new Function('buttonPermissionHelper', script)
  return factory({
    canUseButton() {
      return true
    }
  })
}

function loadTenantApi(request) {
  const sourcePath = path.resolve(__dirname, '../src/api/tenant.js')
  const source = fs.readFileSync(sourcePath, 'utf8')
    .replace(/import request from '.\/request'\r?\n/, '')
    .replace(/import \{ pathSegment } from '.\/path'\r?\n/, '')
    .replace(/export function /g, 'function ')

  const exportedNames = Array.from(source.matchAll(/function\s+([A-Za-z0-9_]+)\s*\(/g)).map(match => match[1])
  const factory = new Function('request', 'pathSegment', `${source}\nreturn { ${exportedNames.join(', ')} }`)
  return factory(request, value => encodeURIComponent(String(value)))
}

test('租户成员 API 封装邀请、启停和调整角色接口', () => {
  const calls = []
  const api = loadTenantApi({
    get(url) {
      calls.push({ method: 'get', url })
      return Promise.resolve({ data: { data: [] } })
    },
    post(url, data) {
      calls.push({ method: 'post', url, data })
      return Promise.resolve({ data: { data } })
    },
    patch(url, data) {
      calls.push({ method: 'patch', url, data })
      return Promise.resolve({ data: { data } })
    }
  })

  api.inviteTenantMember({ email: 'new-user@example.com', roleCode: 'member' })
  api.updateTenantMemberStatus(88, { status: 'inactive' })
  api.updateTenantMemberRole(88, { roleCode: 'admin' })
  api.fetchTenantDepartments()
  api.createTenantDepartment({ departmentName: '华东销售部', parentId: null })
  api.assignTenantMemberDepartment(88, { departmentId: 10 })

  assert.deepStrictEqual(calls, [
    {
      method: 'post',
      url: '/api/tenant/members',
      data: { email: 'new-user@example.com', roleCode: 'member' }
    },
    {
      method: 'patch',
      url: '/api/tenant/members/88/status',
      data: { status: 'inactive' }
    },
    {
      method: 'patch',
      url: '/api/tenant/members/88/role',
      data: { roleCode: 'admin' }
    },
    {
      method: 'get',
      url: '/api/tenant/departments'
    },
    {
      method: 'post',
      url: '/api/tenant/departments',
      data: { departmentName: '华东销售部', parentId: null }
    },
    {
      method: 'patch',
      url: '/api/tenant/members/88/department',
      data: { departmentId: 10 }
    }
  ])
})

test('成员管理页面接入邀请弹窗、成员启停和角色调整动作', () => {
  const source = readProjectFile('src/views/TenantMembers.vue')

  assert(source.includes('inviteTenantMember'))
  assert(source.includes('updateTenantMemberStatus'))
  assert(source.includes('updateTenantMemberRole'))
  assert(source.includes('inviteDialog.visible'))
  assert(source.includes('roleDialog.visible'))
  assert(source.includes('@click="openInviteDialog"'))
  assert(source.includes('@click="submitInvite"'))
  assert(source.includes('@click="toggleMemberStatus(row)"'))
  assert(source.includes('@click="openRoleDialog(row)"'))
  assert(source.includes('@click="submitRoleChange"'))
  assert(source.includes('v-model.trim="inviteDialog.form.email"'))
  assert(source.includes('v-model="inviteDialog.form.roleCode"'))
  assert(source.includes('v-model="roleDialog.form.roleCode"'))
  assert(source.includes(':modal="false"'))
  assert(source.includes('await inviteTenantMember'))
  assert(source.includes('await updateTenantMemberStatus'))
  assert(source.includes('await updateTenantMemberRole'))
  assert(source.includes('fetchTenantDepartments'))
  assert(source.includes('createTenantDepartment'))
  assert(source.includes('assignTenantMemberDepartment'))
  assert(source.includes('departmentDialog.visible'))
  assert(source.includes('previewMemberHandover'))
  assert(source.includes('handoverPreview'))
  assert(source.includes('{{ roleName(row.roleCode) }}'))
  assert(source.includes("owner: '企业所有者'"))
  assert(!source.includes('<el-option label="企业所有者" value="owner" />'))
  assert(source.includes("admin: '管理员'"))
  assert(source.includes("member: '普通成员'"))
  assert(!source.includes('prop="roleCode" label="角色"'))
  assert(source.includes('停用前交接预检'))
  assert(source.includes('部门'))
  assert(source.includes('this.$message.success'))
})

test('成员角色展示方法覆盖固定角色和未知角色 fallback', () => {
  const component = loadTenantMembersComponent()
  const roleName = component.methods.roleName

  assert.strictEqual(roleName('owner'), '企业所有者')
  assert.strictEqual(roleName('admin'), '管理员')
  assert.strictEqual(roleName('member'), '普通成员')
  assert.strictEqual(roleName('custom_role'), 'custom_role')
  assert.strictEqual(roleName(''), '-')
  assert.strictEqual(roleName(null), '-')
})
