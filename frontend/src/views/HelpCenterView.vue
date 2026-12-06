<template>
  <div class="help-wrap">
    <!-- 顶部 -->
    <div class="help-header">
      <h1>📘 功能帮助中心</h1>
      <p class="sub">维护提示：直接编辑 <code>public/docs/help-center.md</code> 文件即可更新此页面</p>
      <el-input v-model="kw" placeholder="🔍 搜索，如「低保」「导出」「快捷键」..." size="large" clearable class="search" />
    </div>

    <!-- Markdown 渲染区 -->
    <div ref="contentRef" class="md-body" v-html="rendered" />
  </div>
</template>

<script setup>
import { ref, computed, onMounted, watch } from 'vue'
import { marked } from 'marked'
import hljs from 'highlight.js'
import 'highlight.js/styles/github.css'

const kw = ref('')
const rawMd = ref('')
const contentRef = ref(null)

// 配置 marked（支持代码高亮 + 锚点）
marked.setOptions({
  breaks: true,
  gfm: true,
  highlight(code, lang) {
    try {
      return hljs.highlight(code, { language: lang }).value
    } catch {
      return code
    }
  },
})

// 搜索过滤：如果有关键词，只保留匹配的段落 + 其所在的 h2 区块
const filteredMd = computed(() => {
  if (!kw.value.trim()) return rawMd.value
  const q = kw.value.trim().toLowerCase()
  const lines = rawMd.value.split('\n')
  const result = []
  let inSection = false
  let sectionBuf = []
  let hasMatchInSection = false

  const flushSection = () => {
    if (hasMatchInSection && sectionBuf.length) {
      result.push(...sectionBuf, '')
    }
    sectionBuf = []
    hasMatchInSection = false
  }

  for (const line of lines) {
    if (/^##\s/.test(line)) {
      flushSection()
      inSection = true
      sectionBuf = [line]
      hasMatchInSection = line.toLowerCase().includes(q)
    } else if (/^#\s/.test(line)) {
      flushSection()
      inSection = false
      result.push(line)
    } else if (inSection) {
      sectionBuf.push(line)
      if (line.toLowerCase().includes(q)) hasMatchInSection = true
    } else {
      result.push(line)
    }
  }
  flushSection()
  return result.join('\n')
})

const rendered = computed(() => marked.parse(filteredMd.value))

onMounted(async () => {
  try {
    const res = await fetch('/docs/help-center.md')
    rawMd.value = await res.text()
  } catch (e) {
    rawMd.value = '# 加载失败\n\n请确认 `public/docs/help-center.md` 文件存在。'
  }
})

// 搜索变化时滚动到顶部
watch(kw, () => {
  contentRef.value?.scrollTo?.({ top: 0, behavior: 'smooth' })
})
</script>

<style>
/* markdown 样式（放在全局，避免 scoped 导致 v-html 内样式不生效） */
.md-body {
  padding: 24px 40px;
  max-width: 1000px;
  margin: 0 auto;
  background: #fff;
  border-radius: 12px;
  border: 1px solid #e5e7eb;
  line-height: 1.75;
  font-size: 14.5px;
  color: #1f2937;
}
.md-body h1 { font-size: 26px; border-bottom: 2px solid #667eea; padding-bottom: 10px; margin-top: 10px; }
.md-body h2 { font-size: 20px; margin-top: 32px; padding: 8px 14px; background: linear-gradient(135deg, #eef2ff 0%, #f0f9ff 100%); border-left: 4px solid #667eea; border-radius: 4px; }
.md-body h3 { font-size: 16px; margin-top: 20px; color: #374151; border-left: 3px solid #a5b4fc; padding-left: 10px; }
.md-body p { margin: 8px 0; }
.md-body ul, .md-body ol { padding-left: 24px; margin: 8px 0; }
.md-body li { margin: 4px 0; }
.md-body code {
  background: #f3f4f6; padding: 2px 6px; border-radius: 4px;
  font-size: 13px; color: #be185d; font-family: Menlo, Consolas, monospace;
}
.md-body pre { background: #1f2937; color: #e5e7eb; padding: 16px; border-radius: 8px; overflow-x: auto; }
.md-body pre code { background: none; color: inherit; padding: 0; }
.md-body blockquote { border-left: 4px solid #667eea; background: #eef2ff; padding: 8px 16px; margin: 12px 0; border-radius: 0 6px 6px 0; color: #4338ca; }
.md-body table { border-collapse: collapse; width: 100%; margin: 12px 0; font-size: 13.5px; }
.md-body th, .md-body td { border: 1px solid #e5e7eb; padding: 8px 12px; text-align: left; }
.md-body th { background: #f9fafb; font-weight: 600; color: #374151; }
.md-body tr:nth-child(even) td { background: #f9fafb; }
.md-body hr { border: none; border-top: 1px dashed #d1d5db; margin: 20px 0; }
.md-body strong { color: #111827; }
.md-body a { color: #667eea; text-decoration: none; }
.md-body a:hover { text-decoration: underline; }

/* 搜索高亮区块动画 */
.md-body h2, .md-body h3 { transition: background 0.2s; }
</style>

<style scoped>
.help-wrap { padding: 24px 32px 40px; max-width: 1100px; margin: 0 auto; }
.help-header { margin-bottom: 20px; text-align: center; }
.help-header h1 { font-size: 28px; color: #1f2937; margin: 0 0 6px; }
.help-header .sub { color: #6b7280; margin: 0 0 16px; font-size: 13px; }
.help-header .sub code { background: #f3f4f6; padding: 1px 6px; border-radius: 3px; color: #be185d; font-size: 12px; }
.search { max-width: 560px; }
</style>