package com.xiaobai.yuanmazhenghe.glass

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.fastCoerceIn
import androidx.compose.ui.util.fastRoundToInt
import androidx.compose.ui.util.lerp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.colorControls
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import com.kyant.shapes.Capsule
import com.kyant.shapes.RoundedRectangle
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sign

/**
 * 液态玻璃导航（横排底栏 / 竖排侧栏共用一套三层结构）。
 *
 * 结构与参数照 Kyant AndroidLiquidGlass 官方 catalog 示例 LiquidBottomTabs
 * （与格式转换 App 已落地的 LiquidBottomNavView 同源）：
 * 1. 容器 drawBackdrop(页面 backdrop, 形状, vibrancy 色彩控制 + blur(8dp)
 *    + lens(24dp,24dp))，surface 压 containerColor（近白 alpha 0.58，
 *    FlClash prism_ui pill 材质，避免官方 0.4 太透发灰），按压整条微放大，
 *    拖动整条橡皮筋偏移。
 * 2. alpha=0 的主题色 tab 副本 layerBackdrop 录制为 tabsBackdrop，
 *    lens 随 pressProgress 0→24dp，按压图标放大 1.2 倍。
 * 3. 透镜气泡 combinedBackdrop(页面, tabs)，lens(10dp*p, 14dp*p,
 *    chromaticAberration) + Highlight/Shadow/InnerShadow 随按压出现，
 *    DampedDragAnimation 弹簧（pressedScale=78/56）+ 速度拉伸/squash。
 *
 * 尺寸对齐开源酷安客户端 c001apk LiquidNavigationBar 参数（只学参数，
 * 未复制其 AGPL 代码）：横排高 64、圆角=高/2（Capsule）；竖排圆角 28。
 * 竖排为微信 iPhone Duo 式侧边胶囊（宽 76、高 216，3 项触控适配放大）。
 */
data class GlassNavItem(val iconRes: Int, val label: String)

private val LocalTabScale = staticCompositionLocalOf { { 1f } }

@Composable
fun LiquidGlassNav(
    items: List<GlassNavItem>,
    selected: Int,
    onSelect: (Int) -> Unit,
    backdrop: Backdrop,
    accent: Color,
    vertical: Boolean,
    modifier: Modifier = Modifier
) {
    val tabsCount = items.size
    // 蓝白企业风 tint：玻璃结构/透镜/弹簧不变，仅材质偏冷白、图标深蓝灰
    val containerColor = Color(0xFFF2F7FD).copy(alpha = 0.58f)
    val itemColor = Color(0xFF33475E)
    val tabsBackdrop = rememberLayerBackdrop()
    val view = LocalView.current
    val animationScope = rememberCoroutineScope()

    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val density = LocalDensity.current
        val axisPx = if (vertical) constraints.maxHeight.toFloat()
        else constraints.maxWidth.toFloat()
        val tabSize = with(density) { (axisPx - 8f.dp.toPx()) / tabsCount }
        val barShape = if (vertical) RoundedRectangle(28.dp) else Capsule()

        val offsetAnimation = remember { Animatable(0f) }
        val panelOffset by remember(density, axisPx) {
            derivedStateOf {
                val fraction = (offsetAnimation.value / axisPx).fastCoerceIn(-1f, 1f)
                with(density) { 4f.dp.toPx() * fraction.sign * EaseOut.transform(abs(fraction)) }
            }
        }

        var currentIndex by remember { mutableIntStateOf(selected) }
        val dampedDragAnimation = remember(animationScope) {
            DampedDragAnimation(
                animationScope = animationScope,
                initialValue = selected.toFloat(),
                valueRange = 0f..(tabsCount - 1).toFloat(),
                visibilityThreshold = 0.001f,
                initialScale = 1f,
                pressedScale = 78f / 56f,
                onDragStarted = {},
                onDragStopped = {
                    val targetIndex = targetValue.fastRoundToInt().fastCoerceIn(0, tabsCount - 1)
                    currentIndex = targetIndex
                    animateToValue(targetIndex.toFloat())
                    animationScope.launch {
                        offsetAnimation.animateTo(0f, spring(1f, 300f, 0.5f))
                    }
                },
                onDrag = { _, dragAmount ->
                    val delta = if (vertical) dragAmount.y else dragAmount.x
                    updateValue(
                        (targetValue + delta / tabSize).fastCoerceIn(0f, (tabsCount - 1).toFloat())
                    )
                    animationScope.launch {
                        offsetAnimation.snapTo(offsetAnimation.value + delta)
                    }
                }
            )
        }
        LaunchedEffect(selected) {
            if (selected != currentIndex) currentIndex = selected
        }
        // 修复「整合页访问不了」：原实现 LaunchedEffect 只以 dampedDragAnimation
        // 为 key，闭包里的 selected 永远是首次组合的值 0。切到历史/说明后再点
        // 整合（index 0）时 index != selected(0) 为假，onSelect 永不回调，
        // 页面回不到整合页。用 rememberUpdatedState 读最新 selected/onSelect。
        val latestSelected by rememberUpdatedState(selected)
        val latestOnSelect by rememberUpdatedState(onSelect)
        LaunchedEffect(dampedDragAnimation) {
            snapshotFlow { currentIndex }
                .drop(1)
                .collectLatest { index ->
                    dampedDragAnimation.animateToValue(index.toFloat())
                    if (index != latestSelected) {
                        view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                        latestOnSelect(index)
                    }
                }
        }

        val interactiveHighlight = remember(animationScope, vertical, tabSize) {
            InteractiveHighlight(
                animationScope = animationScope,
                position = { size, _ ->
                    if (vertical) Offset(
                        size.width / 2f,
                        (dampedDragAnimation.value + 0.5f) * tabSize + panelOffset
                    ) else Offset(
                        (dampedDragAnimation.value + 0.5f) * tabSize + panelOffset,
                        size.height / 2f
                    )
                }
            )
        }

        @Composable
        fun TabCell(item: GlassNavItem, index: Int, recorded: Boolean, cellModifier: Modifier) {
            val scale = LocalTabScale.current
            Column(
                cellModifier
                    .clip(Capsule())
                    .clickable(interactionSource = null, indication = null, role = Role.Tab) {
                        currentIndex = index
                    }
                    .semantics { contentDescription = item.label }
                    .graphicsLayer {
                        val s = scale()
                        scaleX = s
                        scaleY = s
                    },
                verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val color = if (recorded) accent else itemColor
                Image(
                    painter = painterResource(item.iconRes),
                    contentDescription = null,
                    modifier = Modifier.size(24.dp),
                    colorFilter = ColorFilter.tint(color)
                )
                BasicText(
                    text = item.label,
                    style = TextStyle(color = color, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                )
            }
        }

        // 1) 容器 + 可见 tab（官方第一层）
        val containerModifier = Modifier
            .align(Alignment.Center)
            .graphicsLayer {
                if (vertical) translationY = panelOffset else translationX = panelOffset
            }
            .drawBackdrop(
                backdrop = backdrop,
                shape = { barShape },
                effects = {
                    colorControls(0.03f, 1.06f, 2.1f)
                    blur(8f.dp.toPx())
                    lens(24f.dp.toPx(), 24f.dp.toPx())
                },
                layerBlock = {
                    val progress = dampedDragAnimation.pressProgress
                    val scale = lerp(1f, 1f + 16f.dp.toPx() / size.width, progress)
                    scaleX = scale
                    scaleY = scale
                },
                onDrawSurface = { drawRect(containerColor) }
            )
            .then(interactiveHighlight.modifier)
            .fillMaxSize()
            .padding(4.dp)

        if (vertical) {
            Column(containerModifier, horizontalAlignment = Alignment.CenterHorizontally) {
                items.forEachIndexed { i, item ->
                    TabCell(item, i, false, Modifier.fillMaxWidth().weight(1f))
                }
            }
        } else {
            Row(containerModifier, verticalAlignment = Alignment.CenterVertically) {
                items.forEachIndexed { i, item ->
                    TabCell(item, i, false, Modifier.fillMaxHeight().weight(1f))
                }
            }
        }

        // 2) alpha=0 主题色副本录制（官方第二层）
        CompositionLocalProvider(
            LocalTabScale provides { lerp(1f, 1.2f, dampedDragAnimation.pressProgress) }
        ) {
            val recordedModifier = Modifier
                .align(Alignment.Center)
                .clearAndSetSemantics {}
                .alpha(0f)
                .layerBackdrop(tabsBackdrop)
                .graphicsLayer {
                    if (vertical) translationY = panelOffset else translationX = panelOffset
                }
                .drawBackdrop(
                    backdrop = backdrop,
                    shape = { barShape },
                    effects = {
                        val progress = dampedDragAnimation.pressProgress
                        colorControls(0.03f, 1.06f, 2.1f)
                        blur(8f.dp.toPx())
                        lens(24f.dp.toPx() * progress, 24f.dp.toPx() * progress)
                    },
                    highlight = {
                        Highlight.Default.copy(alpha = dampedDragAnimation.pressProgress)
                    },
                    onDrawSurface = { drawRect(containerColor) }
                )
                .then(interactiveHighlight.modifier)
                .fillMaxSize()
                .padding(4.dp)
            if (vertical) {
                Column(recordedModifier, horizontalAlignment = Alignment.CenterHorizontally) {
                    items.forEachIndexed { i, item ->
                        TabCell(item, i, true, Modifier.fillMaxWidth().weight(1f))
                    }
                }
            } else {
                Row(recordedModifier, verticalAlignment = Alignment.CenterVertically) {
                    items.forEachIndexed { i, item ->
                        TabCell(item, i, true, Modifier.fillMaxHeight().weight(1f))
                    }
                }
            }
        }

        // 3) 透镜气泡（官方第三层）
        Box(
            Modifier
                .align(if (vertical) Alignment.TopCenter else Alignment.CenterStart)
                .padding(4.dp)
                .graphicsLayer {
                    if (vertical) translationY = dampedDragAnimation.value * tabSize + panelOffset
                    else translationX = dampedDragAnimation.value * tabSize + panelOffset
                }
                .then(interactiveHighlight.gestureModifier)
                .then(dampedDragAnimation.modifier)
                .drawBackdrop(
                    backdrop = rememberCombinedBackdrop(backdrop, tabsBackdrop),
                    shape = { Capsule() },
                    effects = {
                        val progress = dampedDragAnimation.pressProgress
                        lens(
                            10f.dp.toPx() * progress,
                            14f.dp.toPx() * progress,
                            chromaticAberration = true
                        )
                    },
                    highlight = {
                        Highlight.Default.copy(alpha = dampedDragAnimation.pressProgress)
                    },
                    shadow = { Shadow(alpha = dampedDragAnimation.pressProgress) },
                    innerShadow = {
                        val progress = dampedDragAnimation.pressProgress
                        InnerShadow(radius = 8f.dp * progress, alpha = progress)
                    },
                    layerBlock = {
                        scaleX = dampedDragAnimation.scaleX
                        scaleY = dampedDragAnimation.scaleY
                        val velocity = dampedDragAnimation.velocity / 10f
                        if (vertical) {
                            scaleY /= 1f - (velocity * 0.75f).fastCoerceIn(-0.2f, 0.2f)
                            scaleX *= 1f - (velocity * 0.25f).fastCoerceIn(-0.2f, 0.2f)
                        } else {
                            scaleX /= 1f - (velocity * 0.75f).fastCoerceIn(-0.2f, 0.2f)
                            scaleY *= 1f - (velocity * 0.25f).fastCoerceIn(-0.2f, 0.2f)
                        }
                    },
                    onDrawSurface = {
                        val progress = dampedDragAnimation.pressProgress
                        drawRect(Color(0xFF0A4DA1).copy(0.12f), alpha = 1f - progress)
                        drawRect(Color(0xFF0A4DA1).copy(alpha = 0.04f * progress))
                    }
                )
                .then(
                    if (vertical) Modifier.fillMaxWidth().fillMaxHeight(1f / tabsCount)
                    else Modifier.fillMaxHeight().fillMaxWidth(1f / tabsCount)
                )
        )
    }
}
