// 原生 Bridge 封装：安卓壳通过 window.NativeBridge 暴露能力。
// 在普通浏览器预览时没有 Bridge，相关功能会给出提示。
export function hasBridge() {
  return typeof window !== 'undefined' && !!window.NativeBridge
}

function call(name, fallback) {
  if (!hasBridge() || typeof window.NativeBridge[name] !== 'function') return fallback
  return window.NativeBridge[name].apply(window.NativeBridge, Array.prototype.slice.call(arguments, 2))
}

export const bridge = {
  hasAllFilesAccess() {
    return !!call('hasAllFilesAccess', false)
  },
  requestAllFilesAccess() {
    call('requestAllFilesAccess', null)
  },
  outputDir() {
    return call('outputDir', '/storage/emulated/0/Download/yuanmazhenghe')
  },
  checkFile(path) {
    try {
      return JSON.parse(call('checkFile', '{"exists":false}', path))
    } catch (e) {
      return { exists: false }
    }
  },
  checkPath(path) {
    try {
      const raw = call('checkPath', null, path)
      if (raw) return JSON.parse(raw)
    } catch (e) {}
    // 旧壳回退
    const f = this.checkFile(path)
    return { exists: !!f.exists, type: f.exists ? 'zip' : 'none', size: f.size || 0 }
  },
  copyText(text) {
    if (hasBridge()) {
      call('copyText', null, text)
      return true
    }
    return false
  },
  pickZip(onResult) {
    if (!hasBridge()) return false
    window.__onPickZip = (json) => {
      try { onResult(JSON.parse(json)) } catch (e) { onResult({ error: '选择文件失败' }) }
    }
    call('pickZip', null)
    return true
  },
  pickDir(onResult) {
    if (!hasBridge()) return false
    window.__onPickDir = (json) => {
      try { onResult(JSON.parse(json)) } catch (e) { onResult({ error: '选择文件夹失败' }) }
    }
    call('pickDir', null)
    return true
  },
  startMerge(options, onProgress, onDone) {
    if (!hasBridge()) return false
    window.__onMergeProgress = (json) => {
      try { onProgress(JSON.parse(json)) } catch (e) {}
    }
    window.__onMergeDone = (json) => {
      try { onDone(JSON.parse(json)) } catch (e) { onDone({ error: '整合失败：结果解析错误' }) }
    }
    call('startMerge', null, JSON.stringify(options))
    return true
  }
}
