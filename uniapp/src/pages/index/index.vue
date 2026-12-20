<template>
  <view class="page" :class="{ 'page--side-nav': sideNav }">
    <view class="glow glow-a"></view>
    <view class="glow glow-b"></view>
    <view class="glow glow-c"></view>
    <view class="shell">
      <!-- 顶栏 -->
      <view class="topbar">
        <view class="brand">
          <view class="brand-mark"><text class="brand-mark-text">&lt;/&gt;</text></view>
          <view class="brand-text">
            <text class="title">源码整合工具</text>
            <text class="subtitle">zip 源码包 / 文件夹目录 → AI 易读 Markdown</text>
          </view>
        </view>
        <view class="topbar-status">
          <view class="status-pill" :class="hasAccess ? 'status-pill--ok' : 'status-pill--warn'" @click="hasAccess || requestAccess()">
            <view class="status-dot"></view>
            <text>{{ hasAccess ? '文件权限已授予' : '点此授予文件权限' }}</text>
          </view>
        </view>
      </view>

      <view v-show="activeTab === 0" class="layout">
        <!-- 左栏：输入 + 选项 + 执行 -->
        <view class="col col-left">
          <view class="panel">
            <view class="panel-head">
              <text class="panel-title">输入源</text>
              <wd-tag v-if="fileInfo && fileInfo.exists" type="success" plain>{{ sourceTypeLabel }}</wd-tag>
            </view>
            <view class="panel-body">
              <wd-input
                v-model="sourcePath"
                label="路径"
                type="textarea"
                :rows="2"
                clearable
                placeholder="zip 或文件夹路径都行，如 /storage/emulated/0/Download/myproject.zip 或 /storage/emulated/0/Download/myproject"
              />
              <view class="hint">
                <text>常用目录：/storage/emulated/0/Download/　/storage/emulated/0/Documents/</text>
              </view>
              <view class="btn-row">
                <wd-button type="primary" plain @click="pickZip">选择 zip</wd-button>
                <wd-button type="primary" plain @click="pickDir">选择文件夹</wd-button>
                <wd-button type="info" plain @click="checkPath">检查路径</wd-button>
              </view>
              <view v-if="fileInfo" class="file-info">
                <wd-tag :type="fileInfo.exists && fileInfo.type !== 'file' ? 'success' : 'danger'">
                  {{ fileInfoText }}
                </wd-tag>
              </view>
            </view>
          </view>

          <view class="panel">
            <view class="panel-head">
              <text class="panel-title">整合选项</text>
            </view>
            <view class="panel-body">
              <wd-cell-group border>
                <wd-cell title="排除依赖/构建目录" label=".git、node_modules、build、.gradle 等不展开">
                  <template #value>
                    <wd-switch v-model="excludeDirs" />
                  </template>
                </wd-cell>
                <wd-cell title="清单包含跳过文件" label="二进制/图片等在清单中标注跳过原因">
                  <template #value>
                    <wd-switch v-model="includeSkipped" />
                  </template>
                </wd-cell>
                <wd-cell title="单文件大小上限" :label="maxFileKB + ' KB，超过的文本文件跳过并标注'">
                  <template #value>
                    <text class="slider-val">{{ maxFileKB }} KB</text>
                  </template>
                </wd-cell>
              </wd-cell-group>
              <view class="slider-wrap">
                <wd-slider v-model="maxFileKB" :min="64" :max="4096" :step="64" />
              </view>
              <view class="output-row">
                <text class="output-label">输出目录</text>
                <text class="mono output-path">{{ outputDir }}</text>
              </view>
              <view class="hint"><text>目录不存在会自动新建，成品重名自动加序号、不覆盖。</text></view>
            </view>
          </view>

          <view v-if="!hasAccess" class="warn">
            <text class="warn-title">需要「所有文件访问」权限</text>
            <text class="warn-text">按路径读取 zip / 文件夹、写入 Download/yuanmazhenghe 都需要这个权限。点下面按钮去系统设置里给本应用打开，回来后即可整合。</text>
            <wd-button type="warning" block @click="requestAccess">去授权</wd-button>
          </view>

          <wd-button type="primary" block size="large" :loading="merging" :disabled="merging" @click="startMerge">
            {{ merging ? '整合中…' : '开始整合' }}
          </wd-button>
        </view>

        <!-- 右栏：进度/日志 + 结果 + 历史 -->
        <view class="col col-right">
          <view class="panel">
            <view class="panel-head">
              <text class="panel-title">执行与进度</text>
              <wd-tag :type="statusTagType" plain>{{ statusLabel }}</wd-tag>
            </view>
            <view class="panel-body">
              <wd-progress :percentage="progress" />
              <text class="progress-text">{{ progressText || '尚未开始，填写路径后点「开始整合」。' }}</text>
              <view class="log-box">
                <view v-if="!logs.length" class="log-empty">
                  <text>日志输出将显示在这里</text>
                </view>
                <view v-for="(line, i) in logs" :key="i" class="log-line">
                  <text>{{ line }}</text>
                </view>
              </view>
            </view>
          </view>

          <view class="panel">
            <view class="panel-head">
              <text class="panel-title">整合结果</text>
              <wd-tag v-if="result" type="success" plain>{{ result.sourceType === 'folder' ? '文件夹' : 'zip' }}</wd-tag>
            </view>
            <view class="panel-body">
              <view v-if="!result" class="empty">
                <text class="empty-title">暂无结果</text>
                <text class="empty-text">整合完成后，输出文件路径与统计会显示在这里。</text>
              </view>
              <view v-else>
                <wd-cell-group border>
                  <wd-cell title="源" :label="result.sourceName || result.zipName" />
                  <wd-cell title="输出文件" :label="result.outputPath" />
                </wd-cell-group>
                <view class="stat-row">
                  <view class="stat"><text class="stat-num">{{ result.total }}</text><text class="stat-label">条目总数</text></view>
                  <view class="stat"><text class="stat-num">{{ result.textCount }}</text><text class="stat-label">已整合文本</text></view>
                  <view class="stat"><text class="stat-num">{{ result.skippedCount }}</text><text class="stat-label">跳过</text></view>
                </view>
                <view class="btn-row">
                  <wd-button type="primary" @click="copyResultPath">复制结果路径</wd-button>
                </view>
              </view>
            </view>
          </view>

        </view>
      </view>

      <!-- 历史视图 -->
      <view v-show="activeTab === 1" class="single-col">
        <view class="panel">
          <view class="panel-head">
            <text class="panel-title">历史记录</text>
            <wd-button v-if="history.length" type="info" plain size="small" @click="clearHistory">清空</wd-button>
          </view>
          <view class="panel-body">
            <view v-if="!history.length" class="empty">
              <text class="empty-title">暂无历史记录</text>
              <text class="empty-text">最近 10 次整合会保存在这里，点一条可回填路径。</text>
            </view>
            <wd-cell-group v-else border>
              <wd-cell
                v-for="(h, i) in history"
                :key="i"
                :title="h.name || h.zipName"
                :label="(h.type === 'folder' ? '文件夹 · ' : 'zip · ') + h.time + ' → ' + h.outputPath"
                clickable
                @click="reuseHistory(h)"
              />
            </wd-cell-group>
          </view>
        </view>
      </view>

      <!-- 说明视图 -->
      <view v-show="activeTab === 2" class="single-col">
        <view class="panel">
          <view class="panel-head">
            <text class="panel-title">使用说明</text>
            <wd-tag type="info" plain>v1.0</wd-tag>
          </view>
          <view class="panel-body about-body">
            <text class="about-h">这个工具做什么</text>
            <text class="about-p">把手机里的 zip 源码包或文件夹目录，整合为一个 AI 易读的 Markdown 文件：完整目录树、文件清单（含跳过原因）、每个文本文件的相对路径与完整源码（代码块带语言标识）。整合好的 md 可直接发给 AI 阅读。</text>
            <text class="about-h">用法</text>
            <text class="about-p">1. 在「整合」页输入 zip 或文件夹路径，或点「选择 zip / 选择文件夹」。
2. 点「检查路径」确认类型与文件数，按需调整整合选项。
3. 点「开始整合」，在进度与日志里看过程；完成后复制结果路径。</text>
            <text class="about-h">输出目录</text>
            <text class="about-p mono">{{ outputDir }}</text>
            <text class="about-p">目录不存在会自动新建；文件名「名称_整合.md」，重名自动加序号、不覆盖。默认排除 .git、node_modules、build 等依赖/构建目录，二进制与图片只在清单中标注跳过；文本编码 UTF-8 优先、GBK 回退。</text>
            <text class="about-h">权限说明</text>
            <text class="about-p">按路径读取 zip / 文件夹、写入输出目录，需要系统「所有文件访问」权限。未授予时「整合」页顶部会提示并提供「去授权」跳转；授权后回来即可使用。当前状态：{{ hasAccess ? '已授予' : '未授予' }}。</text>
            <text class="about-h">关于</text>
            <text class="about-p">源码整合工具 v1.0 · 作者：小白。界面为酷安式浅色清爽风 + 微信 iPhone Duo 式悬浮液态玻璃导航（横屏/大屏自动竖排贴右侧），设计参数参照开源酷安客户端 c001apk 的液态玻璃导航与微信 Duo 适配报道，在本工程内实现。</text>
          </view>
        </view>
      </view>

      <view class="footer">
        <text>作者：小白 · 成品为单个 Markdown 文件，含目录树、文件清单与全部文本源码，可直接发给 AI 阅读。</text>
      </view>
    </view>

    <!-- 底部悬浮液态玻璃导航 -->
    <view class="bottom-nav" :class="{ 'bottom-nav--side': sideNav }">
      <liquid-glass-navbar
        :items="navItems"
        :active-index="activeTab"
        show-labels
        :vertical="sideNav"
        aria-label="主导航"
        @update:active-index="activeTab = $event"
      />
    </view>
  </view>
</template>

<script>
import { bridge, hasBridge } from '../../utils/bridge.js'
import LiquidGlassNavbar from '../../components/liquid-glass-navbar/liquid-glass-navbar.vue'

export default {
  components: { LiquidGlassNavbar },
  data() {
    return {
      activeTab: 0,
      sideNav: false,
      navItems: [
        { label: '整合', icon: 'merge' },
        { label: '历史', icon: 'history' },
        { label: '说明', icon: 'info' }
      ],
      sourcePath: '',
      fileInfo: null,
      excludeDirs: true,
      includeSkipped: true,
      maxFileKB: 1024,
      hasAccess: false,
      outputDir: '/storage/emulated/0/Download/yuanmazhenghe',
      merging: false,
      progress: 0,
      progressText: '',
      status: 'idle', // idle | running | done | failed
      logs: [],
      result: null,
      history: []
    }
  },
  computed: {
    sourceTypeLabel() {
      if (!this.fileInfo) return ''
      return this.fileInfo.type === 'folder' ? '文件夹' : 'zip 包'
    },
    fileInfoText() {
      const f = this.fileInfo
      if (!f) return ''
      if (!f.exists) return '路径不存在或无权限读取，请检查'
      if (f.type === 'folder') {
        return '文件夹存在 · 约 ' + (f.fileCount || 0) + (f.countCapped ? '+' : '') + ' 个文件'
      }
      if (f.type === 'zip') {
        let t = 'zip 文件存在 · ' + this.formatSize(f.size)
        if (f.fileCount != null) t += ' · ' + f.fileCount + ' 个条目'
        return t
      }
      return '这是普通文件，只支持 .zip；整合目录请填文件夹路径'
    },
    statusLabel() {
      return { idle: '待开始', running: '整合中', done: '已完成', failed: '失败' }[this.status]
    },
    statusTagType() {
      return { idle: 'info', running: 'primary', done: 'success', failed: 'danger' }[this.status]
    }
  },
  watch: {
    // 横竖屏/切后台不丢输入：草稿实时落本地存储
    sourcePath(v) { try { uni.setStorageSync('ymzh_last_path', v) } catch (e) {} },
    excludeDirs(v) { try { uni.setStorageSync('ymzh_opt_exclude', v) } catch (e) {} },
    includeSkipped(v) { try { uni.setStorageSync('ymzh_opt_skipped', v) } catch (e) {} },
    maxFileKB(v) { try { uni.setStorageSync('ymzh_opt_maxkb', v) } catch (e) {} }
  },
  onLoad() {
    this.refreshAccess()
    this.outputDir = bridge.outputDir()
    try {
      this.history = uni.getStorageSync('ymzh_history') || []
      const last = uni.getStorageSync('ymzh_last_path')
      if (last) this.sourcePath = last
      const ex = uni.getStorageSync('ymzh_opt_exclude')
      if (ex !== '' && ex != null) this.excludeDirs = !!ex
      const sk = uni.getStorageSync('ymzh_opt_skipped')
      if (sk !== '' && sk != null) this.includeSkipped = !!sk
      const mk = uni.getStorageSync('ymzh_opt_maxkb')
      if (mk) this.maxFileKB = mk
    } catch (e) {}
  },
  onShow() {
    this.refreshAccess()
  },
  mounted() {
    this.updateSideNav()
    this._onResize = () => this.updateSideNav()
    if (typeof window !== 'undefined') window.addEventListener('resize', this._onResize)
  },
  beforeUnmount() {
    if (typeof window !== 'undefined' && this._onResize) window.removeEventListener('resize', this._onResize)
  },
  methods: {
    updateSideNav() {
      // 微信 Duo 式：大屏/横屏（宽>=900 且横向）导航竖排贴右侧
      try {
        const w = window.innerWidth
        const h = window.innerHeight
        this.sideNav = w >= 900 && w > h
      } catch (e) { this.sideNav = false }
    },
    refreshAccess() {
      this.hasAccess = hasBridge() ? bridge.hasAllFilesAccess() : false
    },
    formatSize(n) {
      if (n == null) return ''
      if (n < 1024) return n + ' B'
      if (n < 1024 * 1024) return (n / 1024).toFixed(1) + ' KB'
      return (n / 1024 / 1024).toFixed(2) + ' MB'
    },
    toast(msg) {
      uni.showToast({ title: msg, icon: 'none', duration: 2600 })
    },
    log(msg) {
      this.logs.push(msg)
      if (this.logs.length > 80) this.logs.splice(0, this.logs.length - 80)
    },
    requestAccess() {
      if (!hasBridge()) return this.toast('请在安卓 App 内使用')
      bridge.requestAllFilesAccess()
    },
    pickZip() {
      const ok = bridge.pickZip((res) => {
        if (res.error) return this.toast(res.error)
        this.sourcePath = res.path
        this.fileInfo = { exists: true, type: 'zip', size: res.size }
        this.log('已选择 zip：' + res.path)
      })
      if (!ok) this.toast('请在安卓 App 内使用')
    },
    pickDir() {
      const ok = bridge.pickDir((res) => {
        if (res.error) return this.toast(res.error)
        this.sourcePath = res.path
        this.fileInfo = { exists: true, type: 'folder', fileCount: res.fileCount }
        this.log('已选择文件夹：' + res.path + (res.copied ? '（已复制到缓存处理）' : ''))
        if (res.copied && res.skippedCount) {
          this.log('复制时跳过 ' + res.skippedCount + ' 个无法读取的条目')
        }
        // 真实路径时补一次检查拿文件数
        if (!res.copied && hasBridge()) this.fileInfo = bridge.checkPath(res.path)
      })
      if (!ok) this.toast('请在安卓 App 内使用')
    },
    checkPath() {
      const p = this.sourcePath.trim()
      if (!p) return this.toast('先输入 zip 或文件夹路径')
      if (!hasBridge()) return this.toast('请在安卓 App 内使用')
      this.fileInfo = bridge.checkPath(p)
      this.toast(this.fileInfoText)
    },
    startMerge() {
      const p = this.sourcePath.trim()
      if (!p) return this.toast('先输入 zip / 文件夹路径，或点选择按钮')
      if (!hasBridge()) return this.toast('请在安卓 App 内使用')
      this.refreshAccess()
      if (!this.hasAccess) {
        this.toast('需要先授予「所有文件访问」权限')
        return
      }
      // 先识别类型，普通文件直接拦下
      const info = bridge.checkPath(p)
      this.fileInfo = info
      if (!info.exists) return this.toast('路径不存在或无权限读取，请检查')
      if (info.type === 'file') return this.toast('文件只支持 .zip；整合源码目录请填文件夹路径')
      this.merging = true
      this.status = 'running'
      this.progress = 0
      this.progressText = '准备中…'
      this.result = null
      this.logs = []
      this.log('开始整合（' + (info.type === 'folder' ? '文件夹' : 'zip') + '）：' + p)
      const ok = bridge.startMerge(
        {
          path: p,
          excludeDirs: this.excludeDirs,
          includeSkipped: this.includeSkipped,
          maxFileBytes: this.maxFileKB * 1024
        },
        (prog) => {
          if (prog.percent != null) this.progress = prog.percent
          if (prog.message) {
            this.progressText = prog.message
            this.log(prog.message)
          }
        },
        (res) => {
          this.merging = false
          if (res.error) {
            this.status = 'failed'
            this.progressText = '失败'
            this.log('失败：' + res.error)
            this.toast(res.error)
            return
          }
          this.status = 'done'
          this.progress = 100
          this.progressText = '整合完成'
          this.result = res
          this.log('完成：' + res.outputPath)
          this.saveHistory(res)
          this.toast('整合完成')
        }
      )
      if (!ok) {
        this.merging = false
        this.status = 'idle'
        this.toast('请在安卓 App 内使用')
      }
    },
    saveHistory(res) {
      const item = {
        name: res.sourceName || res.zipName,
        zipName: res.zipName,
        type: res.sourceType || 'zip',
        zipPath: this.sourcePath.trim(),
        outputPath: res.outputPath,
        time: new Date().toLocaleString()
      }
      this.history = [item].concat(this.history).slice(0, 10)
      try { uni.setStorageSync('ymzh_history', this.history) } catch (e) {}
    },
    reuseHistory(h) {
      this.sourcePath = h.zipPath
      this.fileInfo = null
      this.activeTab = 0
      this.toast('已填入上次路径')
    },
    clearHistory() {
      this.history = []
      try { uni.removeStorageSync('ymzh_history') } catch (e) {}
    },
    copyResultPath() {
      if (!this.result) return
      if (bridge.copyText(this.result.outputPath)) {
        this.toast('路径已复制')
      } else {
        uni.setClipboardData({ data: this.result.outputPath })
      }
    }
  }
}
</script>

<style lang="scss" scoped>
/*
  v5 UI：酷安式浅色清爽 + 微信 Duo 液态玻璃
  tokens：底 #f3f6f3；卡片白、圆角 24（c001apk 面板 28 略收）、柔和阴影；
  强调绿 #079a55（酷安/微信绿一带）；字阶 标题 20/卡题 16/正文 14/辅助 12
  （c001apk 顶栏题 16、副文 12）；页面边距 16，卡片间距 14。
*/
.page {
  --wot-color-theme: #079a55;
  --brand: #079a55;
  --ink: #1b201c;
  --sub: #6d766e;
  position: relative;
  background: linear-gradient(180deg, #eef5ef 0%, #f5f7f4 240px, #f3f6f3 100%);
  min-height: 100vh;
  box-sizing: border-box;
  padding: 14px 16px calc(104px + env(safe-area-inset-bottom));
  color: var(--ink);
  font-size: 14px;
  overflow-x: hidden;
}
/* 背景光晕：给玻璃栏/顶栏背后一点可折射的颜色，不要廉价大渐变 */
.glow {
  position: fixed;
  border-radius: 50%;
  filter: blur(70px);
  pointer-events: none;
  z-index: 0;
}
.glow-a {
  width: 340px; height: 340px;
  left: -120px; top: -110px;
  background: rgba(64, 205, 130, 0.34);
}
.glow-b {
  width: 300px; height: 300px;
  right: -110px; top: 90px;
  background: rgba(96, 180, 240, 0.26);
}
.glow-c {
  width: 360px; height: 360px;
  left: 22%; bottom: -190px;
  background: rgba(255, 196, 120, 0.24);
}
.shell {
  position: relative;
  z-index: 1;
  max-width: 1180px;
  margin: 0 auto;
}
/* 顶部悬浮玻璃标题胶囊（与底部栏呼应，不堆砌） */
.topbar {
  position: sticky;
  top: 10px;
  z-index: 40;
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  padding: 12px 16px;
  border-radius: 26px;
  background: linear-gradient(160deg, rgba(255,255,255,.62), rgba(255,255,255,.34));
  -webkit-backdrop-filter: blur(20px) saturate(190%) brightness(1.06);
  backdrop-filter: blur(20px) saturate(190%) brightness(1.06);
  border: 1px solid rgba(255,255,255,.8);
  box-shadow: 0 12px 32px rgba(23,43,32,.10), inset 0 1px 0 rgba(255,255,255,.95);
}
@supports not ((backdrop-filter: blur(1px)) or (-webkit-backdrop-filter: blur(1px))) {
  .topbar { background: rgba(250,252,250,.95); }
}
.brand {
  display: flex;
  align-items: center;
  gap: 12px;
  min-width: 0;
}
.brand-mark {
  width: 42px;
  height: 42px;
  flex: none;
  border-radius: 14px;
  background: linear-gradient(150deg, #17c46e, #079a55);
  box-shadow: 0 8px 18px rgba(7,154,85,.32), inset 0 1px 0 rgba(255,255,255,.5);
  display: flex;
  align-items: center;
  justify-content: center;
}
.brand-mark-text {
  color: #fff;
  font-family: monospace;
  font-size: 15px;
  font-weight: 700;
}
.brand-text {
  display: flex;
  flex-direction: column;
  min-width: 0;
}
.title {
  font-size: 19px;
  font-weight: 700;
  color: var(--ink);
  letter-spacing: .3px;
}
.subtitle {
  margin-top: 2px;
  font-size: 12px;
  color: var(--sub);
}
.topbar-status { display: flex; gap: 8px; }
.status-pill {
  display: flex;
  align-items: center;
  gap: 7px;
  padding: 7px 13px;
  border-radius: 999px;
  font-size: 12px;
  font-weight: 600;
  background: rgba(255,255,255,.55);
  border: 1px solid rgba(255,255,255,.85);
  box-shadow: inset 0 1px 0 rgba(255,255,255,.9), 0 4px 12px rgba(23,43,32,.07);
  color: #3d4a40;
}
.status-dot {
  width: 8px; height: 8px;
  border-radius: 50%;
  background: #f5a623;
  box-shadow: 0 0 0 3px rgba(245,166,35,.18);
}
.status-pill--ok .status-dot {
  background: #12b76a;
  box-shadow: 0 0 0 3px rgba(18,183,106,.18);
}
.status-pill--warn { color: #8a5f10; }

.layout {
  margin-top: 16px;
  display: flex;
  flex-direction: column;
  gap: 14px;
}
.col {
  display: flex;
  flex-direction: column;
  gap: 14px;
  min-width: 0;
}
.panel {
  background: rgba(255,255,255,.92);
  border: 1px solid rgba(255,255,255,.9);
  border-radius: 24px;
  box-shadow: 0 10px 28px rgba(23,43,32,.06), 0 2px 6px rgba(23,43,32,.04);
  overflow: hidden;
}
.panel-head {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 16px 18px 0;
}
.panel-title {
  font-size: 16px;
  font-weight: 700;
  color: var(--ink);
  flex: 1;
}
.panel-body { padding: 14px 18px 18px; }
.hint {
  margin-top: 10px;
  font-size: 12px;
  color: #97a199;
  word-break: break-all;
  line-height: 1.6;
}
.btn-row {
  margin-top: 14px;
  display: flex;
  gap: 10px;
  flex-wrap: wrap;
}
.file-info { margin-top: 12px; }
.slider-wrap { padding: 14px 4px 2px; }
.slider-val {
  font-size: 14px;
  color: var(--ink);
  font-family: monospace;
}
.output-row {
  margin-top: 12px;
  display: flex;
  flex-direction: column;
  gap: 4px;
}
.output-label { font-size: 12px; color: #97a199; }
.mono { font-family: monospace; }
.output-path {
  font-size: 13px;
  color: #3d4a40;
  word-break: break-all;
}
.warn {
  background: rgba(255,248,232,.92);
  border: 1px solid #f3dfae;
  border-radius: 24px;
  padding: 18px;
  display: flex;
  flex-direction: column;
  gap: 10px;
  box-shadow: 0 10px 28px rgba(138,95,16,.08);
}
.warn-title { font-size: 15px; font-weight: 700; color: #8a5f10; }
.warn-text { font-size: 13px; line-height: 1.65; color: #7a641f; }
.progress-text {
  display: block;
  margin-top: 10px;
  font-size: 13px;
  color: #4c584e;
  word-break: break-all;
  line-height: 1.6;
}
.log-box {
  margin-top: 12px;
  background: #17211b;
  border-radius: 18px;
  padding: 13px 15px;
  max-height: 240px;
  overflow-y: auto;
  box-shadow: inset 0 1px 0 rgba(255,255,255,.08);
}
.log-empty { font-size: 12px; color: #71806f; font-family: monospace; }
.log-line {
  font-size: 12px;
  color: #cfe3d2;
  font-family: monospace;
  line-height: 1.75;
  word-break: break-all;
}
.empty {
  padding: 20px 8px;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 6px;
  text-align: center;
}
.empty-title { font-size: 14px; font-weight: 600; color: #5c665e; }
.empty-text { font-size: 12px; color: #97a199; line-height: 1.6; }
.stat-row { margin-top: 14px; display: flex; gap: 10px; }
.stat {
  flex: 1;
  background: #eef7f0;
  border-radius: 18px;
  padding: 13px 8px;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 4px;
}
.stat-num {
  font-size: 21px;
  font-weight: 700;
  color: #079a55;
  font-family: monospace;
}
.stat-label { font-size: 12px; color: var(--sub); }
.footer {
  padding: 18px 4px 6px;
  font-size: 12px;
  color: #97a199;
  line-height: 1.65;
  text-align: center;
}
.single-col {
  margin-top: 16px;
  display: flex;
  flex-direction: column;
  gap: 14px;
}
.about-body { display: flex; flex-direction: column; gap: 8px; }
.about-h {
  margin-top: 12px;
  font-size: 15px;
  font-weight: 700;
  color: var(--ink);
}
.about-h:first-child { margin-top: 0; }
.about-p {
  font-size: 13px;
  line-height: 1.75;
  color: #4c584e;
  white-space: pre-line;
  word-break: break-all;
}

/* Wot 组件圆润化：按钮胶囊、输入框大圆角、单元格去硬边 */
.page :deep(.wd-button) { border-radius: 999px !important; }
.page :deep(.wd-button--large) { height: 52px !important; font-size: 16px !important; font-weight: 700; }
.page :deep(.wd-input) {
  background: #f2f5f2 !important;
  border-radius: 18px !important;
  padding: 6px 14px !important;
}
.page :deep(.wd-cell-group) { border-radius: 18px !important; overflow: hidden; }
.page :deep(.wd-cell) { background: #f7faf7 !important; }
.page :deep(.wd-tag) { border-radius: 999px !important; }
.page :deep(.wd-progress__outer) { border-radius: 999px !important; }

/* 平板竖屏：双栏 */
@media (min-width: 768px) {
  .page { padding: 20px 24px calc(108px + env(safe-area-inset-bottom)); }
  .title { font-size: 21px; }
  .layout {
    display: grid;
    grid-template-columns: minmax(340px, 5fr) minmax(0, 7fr);
    gap: 18px;
    align-items: start;
    margin-top: 18px;
  }
  .col { gap: 18px; }
  .panel-body { padding: 16px 20px 20px; }
  .panel-head { padding: 18px 20px 0; }
  .log-box { max-height: 340px; }
  .single-col { max-width: 860px; margin-left: auto; margin-right: auto; width: 100%; }
}

/* 底部悬浮玻璃栏：边距对齐 c001apk（左右 20、底 12） */
.bottom-nav {
  position: fixed;
  left: 20px;
  right: 20px;
  bottom: calc(12px + env(safe-area-inset-bottom));
  z-index: 50;
  display: flex;
  justify-content: center;
  pointer-events: none;
}
.bottom-nav > * { pointer-events: auto; }

/* 大屏/横屏：微信 Duo 式右侧竖排玻璃栏，内容让出右侧空间 */
.page--side-nav { padding-bottom: 24px; padding-right: 116px; }
.bottom-nav--side {
  left: auto;
  right: calc(16px + env(safe-area-inset-right));
  top: 0;
  bottom: 0;
  align-items: center;
}

</style>
