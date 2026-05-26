// 统一生成 CSV 下载，避免各页面重复处理 BOM、默认文件名和临时地址释放。
function downloadCsvFile(filename, content, fallbackFilename) {
  const blob = new Blob([`\uFEFF${content || ''}`], { type: 'text/csv;charset=utf-8;' })
  const url = window.URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = filename || fallbackFilename || 'export.csv'
  link.click()
  window.URL.revokeObjectURL(url)
}

module.exports = {
  downloadCsvFile
}
