// 运行模式只能由构建环境显式注入，未配置时按真实模式隐藏全部演示入口。
export const runtimeMode = String(process.env.VUE_APP_RUNTIME_MODE || 'real').trim().toLowerCase()

// 判断当前构建是否为演示模式，测试模式不展示快捷账号或内存租户入口。
export function isDemoMode() {
  return runtimeMode === 'demo'
}
