<!--
  液态玻璃导航栏（v5 重做：酷安风 + 微信 iPhone Duo 式）
  参考参数（只学参数/结构/行为，未复制代码）：
  - TG-Twilight/c001apk（AGPL，非官方酷安客户端）basic_glass.dart 的
    LiquidNavigationBar：横排高 64、左右边距 20、底边距 12、圆角=高/2 的
    胶囊、3 项限宽 248；竖排圆角 28、限高 176/限宽 128；玻璃底为
    surfaceContainer 色 alpha .9 + 背景模糊（公开后端 sigma 4，真实折射
    shader 未公开）；选中透镜/选中底为 primaryContainer 色；拖动时按位置
    换算选中项、松手才确认切换。面板圆角 28。
  - 微信 8.0.81 iPhone Duo 适配（爱范儿/新浪报道，无源码）：底部标签变
    悬浮半透明玻璃胶囊、边缘高光、滑动透出背后内容；大屏/横屏标签栏
    改竖排贴右侧；玻璃由系统 UIGlassEffect 渲染，H5 无法等同，用
    backdrop-filter 高模糊+高饱和+边缘高光近似。
  - graypxl/liquid-glass-vue（MIT）glass-nav 的 items/activeIndex/
    showLabels API 形态（上一版沿用，本版保留）。
-->
<template>
  <view
    class="lg-nav"
    :class="{ 'lg-nav--vertical': vertical }"
    role="tablist"
    :aria-label="ariaLabel"
    @touchstart="onTouchStart"
    @touchmove.stop.prevent="onTouchMove"
    @touchend="onTouchEnd"
    @touchcancel="onTouchEnd"
    @mousedown="onMouseDown"
  >
    <!-- 选中透镜：更亮的玻璃小胶囊 -->
    <view
      class="lg-lens"
      :class="{ 'lg-lens--dragging': dragging, 'lg-lens--pressed': pressed }"
      :style="lensStyle"
    ></view>
    <view
      v-for="(item, i) in items"
      :key="i"
      class="lg-item"
      :class="{ 'lg-item--active': i === displayIndex }"
      role="tab"
      :aria-selected="i === displayIndex"
      @click="select(i)"
    >
      <svg class="lg-icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
        <path v-for="(d, j) in iconPaths(item.icon)" :key="j" :d="d" />
      </svg>
      <text v-if="showLabels" class="lg-label">{{ item.label }}</text>
    </view>
  </view>
</template>

<script>
const ICONS = {
  merge: ['M7 3h7l4 4v14H7z', 'M14 3v4h4', 'M10.5 12l-2 2.5 2 2.5', 'M15.5 12l2 2.5-2 2.5'],
  history: ['M4.5 8.5A8 8 0 1 1 4 13', 'M4 4v5h5', 'M12 8v4.5l3 2'],
  info: ['M12 21a9 9 0 1 0 0-18 9 9 0 0 0 0 18z', 'M12 11v5', 'M12 7.8h.01']
}

export default {
  name: 'LiquidGlassNavbar',
  props: {
    items: { type: Array, required: true },
    activeIndex: { type: Number, default: 0 },
    showLabels: { type: Boolean, default: true },
    vertical: { type: Boolean, default: false },
    ariaLabel: { type: String, default: '主导航' }
  },
  emits: ['update:activeIndex', 'change'],
  data() {
    return {
      dragging: false,
      pressed: false,
      dragIndex: null,
      startPos: 0,
      startIndex: 0,
      moved: false,
      barLength: 0
    }
  },
  computed: {
    displayIndex() {
      if (this.dragIndex != null) return Math.round(this.dragIndex)
      return this.activeIndex
    },
    lensStyle() {
      const n = this.items.length
      const pos = this.dragIndex != null ? this.dragIndex : this.activeIndex
      if (this.vertical) {
        return {
          height: `calc(${100 / n}% - 8px)`,
          transform: `translateY(calc(${pos * 100}% + ${pos * 8}px))`
        }
      }
      return {
        width: `calc(${100 / n}% - 8px)`,
        transform: `translateX(calc(${pos * 100}% + ${pos * 8}px))`
      }
    }
  },
  methods: {
    iconPaths(name) {
      return ICONS[name] || ICONS.info
    },
    select(i) {
      if (this.moved) return
      this.emitSelect(i)
    },
    emitSelect(i) {
      if (i !== this.activeIndex) {
        this.$emit('update:activeIndex', i)
        this.$emit('change', i)
      }
    },
    measure() {
      try {
        const el = this.$el
        if (el && el.getBoundingClientRect) {
          const r = el.getBoundingClientRect()
          this.barLength = this.vertical ? r.height : r.width
        }
      } catch (e) {}
    },
    pointPos(e) {
      const t = (e.touches && e.touches[0]) || (e.changedTouches && e.changedTouches[0]) || e
      return this.vertical ? t.clientY : t.clientX
    },
    onTouchStart(e) { this.beginDrag(this.pointPos(e)) },
    onTouchMove(e) { this.moveDrag(this.pointPos(e)) },
    onTouchEnd() { this.endDrag() },
    onMouseDown(e) {
      this.beginDrag(this.vertical ? e.clientY : e.clientX)
      const move = (ev) => this.moveDrag(this.vertical ? ev.clientY : ev.clientX)
      const up = () => {
        this.endDrag()
        window.removeEventListener('mousemove', move)
        window.removeEventListener('mouseup', up)
      }
      window.addEventListener('mousemove', move)
      window.addEventListener('mouseup', up)
    },
    beginDrag(pos) {
      this.measure()
      this.pressed = true
      this.moved = false
      this.startPos = pos
      this.startIndex = this.activeIndex
      this.dragIndex = this.activeIndex
    },
    moveDrag(pos) {
      if (!this.pressed || !this.barLength) return
      const itemLen = this.barLength / this.items.length
      const delta = (pos - this.startPos) / itemLen
      if (Math.abs(pos - this.startPos) > 6) {
        this.moved = true
        this.dragging = true
      }
      const max = this.items.length - 1
      this.dragIndex = Math.min(max, Math.max(0, this.startIndex + delta))
    },
    endDrag() {
      if (!this.pressed) return
      const wasDrag = this.dragging
      const target = this.dragIndex != null ? Math.round(this.dragIndex) : this.activeIndex
      this.pressed = false
      this.dragging = false
      this.dragIndex = null
      if (wasDrag) this.emitSelect(target)
      setTimeout(() => { this.moved = false }, 60)
    }
  }
}
</script>

<style lang="scss" scoped>
/*
  玻璃参数（对齐参考并按 H5 换算）：
  - 横排高 64px（c001apk LiquidNavigationBar height=max(64, text+40)），
    圆角=高/2；3 项宽 300px（c001apk 限宽 248 偏紧凑，微信式标签带
    图标+小字，放大到 300 保证触控与呼吸感）。
  - 玻璃底：近乎透明的白色 alpha .38→.22 渐变 + blur(22px)
    saturate(200%) brightness(1.07)（c001apk 公开后端 sigma 4 磨砂、
    tint alpha .9 是无 shader 时的降级；有折射时底更透，H5 用高模糊
    高饱和近似折射后的清透感，不要灰蒙蒙实底）。
  - 边缘：1px 白 alpha .75 描边 + inset 顶部高光 + 底部微暗内阴影，
    模拟玻璃厚度与边缘高光（微信 Duo 报道的悬浮玻璃边缘高光）。
  - 透镜：primaryContainer 式浅绿玻璃（rgba(178,238,205,.55)）叠白
    高光，自身再 backdrop blur(6px) saturate(220%) 制造折射错位感。
*/
.lg-nav {
  position: relative;
  display: flex;
  align-items: stretch;
  width: min(300px, calc(100vw - 40px));
  height: 64px;
  margin: 0 auto;
  padding: 4px;
  border-radius: 999px;
  box-sizing: border-box;
  background: linear-gradient(160deg, rgba(255, 255, 255, 0.46), rgba(255, 255, 255, 0.2) 55%, rgba(255, 255, 255, 0.3));
  -webkit-backdrop-filter: blur(22px) saturate(200%) brightness(1.07);
  backdrop-filter: blur(22px) saturate(200%) brightness(1.07);
  border: 1px solid rgba(255, 255, 255, 0.75);
  box-shadow:
    0 16px 40px rgba(23, 43, 32, 0.16),
    0 3px 10px rgba(23, 43, 32, 0.08),
    inset 0 1px 0 rgba(255, 255, 255, 0.95),
    inset 0 -1px 0 rgba(23, 43, 32, 0.05),
    inset 1px 0 0 rgba(255, 255, 255, 0.35),
    inset -1px 0 0 rgba(23, 43, 32, 0.04);
  touch-action: none;
  user-select: none;
  -webkit-user-select: none;
  -webkit-tap-highlight-color: transparent;
}
@supports not ((backdrop-filter: blur(1px)) or (-webkit-backdrop-filter: blur(1px))) {
  .lg-nav {
    background: rgba(250, 252, 250, 0.94);
  }
}
/* 竖排（微信 Duo 式右侧栏）：圆角 28（c001apk vertical），宽 76、高随项数 */
.lg-nav--vertical {
  flex-direction: column;
  width: 76px;
  height: min(264px, calc(100vh - 48px));
  border-radius: 28px;
  padding: 6px 4px;
}
.lg-lens {
  position: absolute;
  top: 4px;
  bottom: 4px;
  left: 4px;
  border-radius: 999px;
  background: linear-gradient(160deg, rgba(255, 255, 255, 0.85), rgba(196, 243, 216, 0.55) 60%, rgba(255, 255, 255, 0.65));
  -webkit-backdrop-filter: blur(6px) saturate(220%) brightness(1.1);
  backdrop-filter: blur(6px) saturate(220%) brightness(1.1);
  border: 1px solid rgba(255, 255, 255, 0.95);
  box-shadow:
    0 6px 18px rgba(10, 140, 80, 0.18),
    inset 0 1px 0 rgba(255, 255, 255, 1),
    inset 0 -8px 14px rgba(10, 160, 90, 0.14),
    inset 0 0 0 1px rgba(255, 255, 255, 0.35);
  transition: transform 0.55s cubic-bezier(0.3, 1.45, 0.4, 1), scale 0.3s cubic-bezier(0.3, 1.6, 0.4, 1);
  pointer-events: none;
}
.lg-nav--vertical .lg-lens {
  top: 6px;
  left: 4px;
  right: 4px;
  bottom: auto;
  border-radius: 22px;
}
.lg-lens--pressed {
  scale: 1.05 1.1;
}
.lg-lens--dragging {
  transition: scale 0.3s cubic-bezier(0.3, 1.6, 0.4, 1);
  scale: 1.09 1.16;
}
.lg-nav--vertical .lg-lens--pressed {
  scale: 1.1 1.05;
}
.lg-nav--vertical .lg-lens--dragging {
  scale: 1.16 1.09;
}
.lg-item {
  position: relative;
  z-index: 1;
  flex: 1;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 2px;
  color: #5c665e;
  cursor: pointer;
  transition: color 0.25s ease, transform 0.35s cubic-bezier(0.3, 1.45, 0.4, 1);
}
.lg-item--active {
  color: #079a55;
  transform: translateY(-1px);
}
.lg-nav--vertical .lg-item--active {
  transform: none;
}
.lg-icon {
  width: 24px;
  height: 24px;
  display: block;
  transition: transform 0.35s cubic-bezier(0.3, 1.6, 0.4, 1);
}
.lg-item--active .lg-icon {
  fill: rgba(10, 180, 100, 0.16);
  stroke-width: 2;
  transform: scale(1.08);
}
.lg-label {
  font-size: 11px;
  line-height: 1.2;
  font-weight: 500;
  letter-spacing: 0.5px;
}
.lg-item--active .lg-label {
  font-weight: 700;
}
@media (prefers-reduced-motion: reduce) {
  .lg-lens, .lg-item, .lg-icon {
    transition: none;
  }
}
</style>
