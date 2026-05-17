module.exports = {
  root: true,
  env: {
    browser: true,
    node: true,
    es2021: true
  },
  extends: [
    'plugin:vue/essential',
    'eslint:recommended'
  ],
  parserOptions: {
    parser: 'babel-eslint'
  },
  rules: {
    // 开发阶段允许 console，避免前端启动被调试日志阻塞。
    'no-console': process.env.NODE_ENV === 'production' ? 'warn' : 'off',
    'no-debugger': process.env.NODE_ENV === 'production' ? 'warn' : 'off',
    // 后台页面组件通常使用 Dashboard、Console 等单词命名，关闭该限制避免误拦截页面组件。
    'vue/multi-word-component-names': 'off'
  }
}
