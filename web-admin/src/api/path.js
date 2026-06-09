// 编码 URL path segment，避免订单号、对象类型或报表类型中的保留字符破坏路径结构。
export function pathSegment(value) {
  return encodeURIComponent(String(value))
}
