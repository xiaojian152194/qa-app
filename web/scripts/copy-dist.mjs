#!/usr/bin/env node
/**
 * 把前端构建产物 web/dist/ 复制到后端静态资源目录
 * server/src/main/resources/static/，用于打「前端内嵌进 jar」的单镜像包。
 *
 * 目标目录会先清空再整体复制，保证旧哈希文件不残留；只用 Node 内置 fs，
 * 不引入第三方依赖。dist 不存在时直接失败，避免误清空后端静态目录。
 */
import { cpSync, existsSync, mkdirSync, readdirSync, rmSync, statSync } from 'node:fs'
import { dirname, join, relative, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'

/**
 * 递归复制目录。
 *
 * 注意：Node 22.x（Windows）上 `fs.cpSync(srcDir, dstDir, { recursive: true })`
 * 遇到含中文的路径会以 0xC0000409 崩溃；逐文件调用 cpSync 正常，
 * 因此这里自己遍历目录，仍只使用 Node 内置 API。
 */
function copyDir(from, to) {
  mkdirSync(to, { recursive: true })
  for (const entry of readdirSync(from, { withFileTypes: true })) {
    const src = join(from, entry.name)
    const dst = join(to, entry.name)
    if (entry.isDirectory()) {
      copyDir(src, dst)
    } else {
      cpSync(src, dst)
    }
  }
}

const scriptDir = dirname(fileURLToPath(import.meta.url))
const webDir = resolve(scriptDir, '..')
const distDir = join(webDir, 'dist')
const targetDir = resolve(webDir, '..', 'server', 'src', 'main', 'resources', 'static')

if (!existsSync(distDir) || !statSync(distDir).isDirectory()) {
  console.error(`[copy-dist] 未找到前端构建产物：${distDir}`)
  console.error('[copy-dist] 请先执行 `pnpm build`（或直接执行 `pnpm build:server`）。')
  process.exit(1)
}

const distIndex = join(distDir, 'index.html')
if (!existsSync(distIndex)) {
  console.error(`[copy-dist] 构建产物缺少 index.html：${distIndex}`)
  process.exit(1)
}

rmSync(targetDir, { recursive: true, force: true })
copyDir(distDir, targetDir)

/** 递归统计文件数与总字节数，便于日志核对产物完整性 */
function summarize(dir) {
  let files = 0
  let bytes = 0
  for (const entry of readdirSync(dir, { withFileTypes: true })) {
    const full = join(dir, entry.name)
    if (entry.isDirectory()) {
      const sub = summarize(full)
      files += sub.files
      bytes += sub.bytes
    } else if (entry.isFile()) {
      files += 1
      bytes += statSync(full).size
    }
  }
  return { files, bytes }
}

const { files, bytes } = summarize(targetDir)
console.log(`[copy-dist] 已复制 ${files} 个文件（${(bytes / 1024 / 1024).toFixed(2)} MB）`)
console.log(`[copy-dist] ${relative(webDir, distDir)} -> ${relative(webDir, targetDir)}`)
