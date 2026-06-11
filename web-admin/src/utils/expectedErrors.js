// 判断 Vue Router 3 导航失败是否属于重复、取消或守卫中止等预期结果。
export function isExpectedNavigationFailure(error) {
  if (!error) {
    return false
  }
  if (error.name === 'NavigationDuplicated') {
    return true
  }
  return error._isRouter === true && [4, 8, 16].indexOf(error.type) >= 0
}

// 处理路由 Promise：预期导航失败静默结束，未知异常只记录不含请求数据的安全诊断。
export function handleNavigationPromise(navigation, context) {
  if (!navigation || typeof navigation.catch !== 'function') {
    return navigation
  }
  return navigation.catch(error => {
    if (!isExpectedNavigationFailure(error)) {
      reportSafeFrontendError(context || '页面跳转失败', error)
    }
  })
}

// 判断 Element UI 对话框是否由用户取消或关闭。
export function isExpectedDialogCancellation(error) {
  return error === 'cancel' || error === 'close'
}

// 记录前端安全诊断，只保留异常类型，不输出请求体、认证信息或服务端错误详情。
export function reportSafeFrontendError(context, error) {
  // eslint-disable-next-line no-console
  if (typeof console === 'undefined' || typeof console.warn !== 'function') {
    return
  }
  const errorType = error && error.name ? error.name : 'UnknownError'
  // eslint-disable-next-line no-console
  console.warn(`${context}: ${errorType}`)
}
