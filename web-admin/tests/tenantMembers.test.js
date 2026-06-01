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

function loadTenantApi(request) {
  const sourcePath = path.resolve(__dirname, '../src/api/tenant.js')
  const source = fs.readFileSync(sourcePath, 'utf8')
    .replace(/import request from '.\/request'\r?\n\r?\n/, '')
    .replace(/export function /g, 'function ')

  const exportedNames = Array.from(source.matchAll(/function\s+([A-Za-z0-9_]+)\s*\(/g)).map(match => match[1])
  const factory = new Function('request', `${source}\nreturn { ${exportedNames.join(', ')} }`)
  return factory(request)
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
  assert(source.includes('停用前交接预检'))
  assert(source.includes('部门'))
  assert(source.includes('this.$message.success'))
})
