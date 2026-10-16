package com.noteforme

import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import kotlin.math.max

// 시안 "색조와 테마" 보드 그대로. 종이(페이지)는 다크 모드에서도 흰색 유지
data class Palette(
    val bg: Color, val surface: Color, val line: Color, val editorBg: Color, val bar: Color,
    val text: Color, val muted: Color, val accent: Color, val accentSoft: Color, val danger: Color, val dark: Boolean,
)

private val LightPalette = Palette(
    bg = Color(0xFFF3F3F0), surface = Color(0xFFFFFFFF), line = Color(0xFFE2E2DD), editorBg = Color(0xFFE4E4DF), bar = Color(0xFFF7F7F4),
    text = Color(0xFF1C1C1E), muted = Color(0xFF6B6B70), accent = Color(0xFF3048C4), accentSoft = Color(0xFFEEF0FA), danger = Color(0xFFA1261B), dark = false,
)
private val DarkPalette = Palette(
    bg = Color(0xFF17181B), surface = Color(0xFF222429), line = Color(0xFF33363C), editorBg = Color(0xFF101113), bar = Color(0xFF1C1E22),
    text = Color(0xFFECECEE), muted = Color(0xFFA3A5AC), accent = Color(0xFF8C9EFF), accentSoft = Color(0xFF262C4A), danger = Color(0xFFFF8A80), dark = true,
)

private val LocalPalette = staticCompositionLocalOf { LightPalette }

val pal: Palette
    @Composable @ReadOnlyComposable get() = LocalPalette.current

@Composable
fun NoteTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val p = if (dark) DarkPalette else LightPalette
    val scheme = if (dark) {
        darkColorScheme(primary = p.accent, onPrimary = Color(0xFF10163A), background = p.bg, surface = p.surface, surfaceContainerHigh = p.surface, onSurface = p.text, error = p.danger)
    } else {
        lightColorScheme(primary = p.accent, background = p.bg, surface = p.surface, surfaceContainerHigh = p.surface, onSurface = p.text, error = p.danger)
    }
    MaterialTheme(colorScheme = scheme) {
        CompositionLocalProvider(LocalPalette provides p, LocalContentColor provides p.text, content = content)
    }
}

// 선 아이콘 (시안의 SVG 경로 그대로, 24 격자). 아이콘 라이브러리 대신 몇 개만
object Ico {
    const val SEARCH = "M11 5a6 6 0 1 0 0 12a6 6 0 1 0 0 -12M20 20l-4.5 -4.5"
    const val PLUS = "M12 5v14M5 12h14"
    const val BOOKMARK = "M7 4h10a1 1 0 0 1 1 1v15l-6 -4 -6 4V5a1 1 0 0 1 1 -1"
    const val IMAGE = "M5 4h14a1 1 0 0 1 1 1v14a1 1 0 0 1 -1 1H5a1 1 0 0 1 -1 -1V5a1 1 0 0 1 1 -1M4 16l5 -5 4 4 3 -3 4 4M9 8.5h.01"
    const val PDF = "M14 3H7a2 2 0 0 0 -2 2v14a2 2 0 0 0 2 2h10a2 2 0 0 0 2 -2V8zM14 3v5h5M12 11v7M9 15l3 3 3 -3"
    const val NOTES = "M6 3h12a2 2 0 0 1 2 2v14a2 2 0 0 1 -2 2H6a2 2 0 0 1 -2 -2V5a2 2 0 0 1 2 -2M8 7h8M8 11h8M8 15h5"
    const val FOLDER = "M3 7a2 2 0 0 1 2 -2h4l2 2h8a2 2 0 0 1 2 2v8a2 2 0 0 1 -2 2H5a2 2 0 0 1 -2 -2z"
    const val FOLDER_PLUS = "M3 7a2 2 0 0 1 2 -2h4l2 2h8a2 2 0 0 1 2 2v8a2 2 0 0 1 -2 2H5a2 2 0 0 1 -2 -2zM12 10v6M9 13h6"
    const val CLOUD = "M7 18a4 4 0 0 1 -0.6 -8A6 6 0 0 1 18 9a4.5 4.5 0 0 1 -0.5 9z"
    const val BACK = "M15 5l-7 7 7 7"
    const val CLOSE = "M7 7l10 10M17 7L7 17"
    const val MORE = "M5.5 12h0.01M12 12h0.01M18.5 12h0.01"
    const val UNDO = "M9 14L4 9l5 -5M4 9h10a6 6 0 0 1 0 12h-3"
    const val REDO = "M15 14l5 -5 -5 -5M20 9H10a6 6 0 0 0 0 12h3"
    const val PAGES = "M8 3h10a2 2 0 0 1 2 2v12M6 7h8a2 2 0 0 1 2 2v10a2 2 0 0 1 -2 2H6a2 2 0 0 1 -2 -2V9a2 2 0 0 1 2 -2"
    const val EXPORT = "M12 3v12M8 7l4 -4 4 4M5 14v5a2 2 0 0 0 2 2h10a2 2 0 0 0 2 -2v-5"
    const val HAND = "M9 11V5a1.5 1.5 0 0 1 3 0v5M12 10V4a1.5 1.5 0 0 1 3 0v6M15 10V6a1.5 1.5 0 0 1 3 0v7a7 7 0 0 1 -7 7h-0.5a6 6 0 0 1 -5 -2.7L3 14a1.5 1.5 0 0 1 2.4 -1.8L9 15"
    const val TRASH = "M4 7h16M10 11v6M14 11v6M6 7l1 12a2 2 0 0 0 2 2h6a2 2 0 0 0 2 -2l1 -12M9 7V4h6v3"
    const val UP = "M6 15l6 -6 6 6"
    const val DOWN = "M6 9l6 6 6 -6"
    const val EDIT = "M4 20h4L19 9l-4 -4L4 16zM13.5 6.5l4 4"
    const val COPY = "M9 9h10a1 1 0 0 1 1 1v10a1 1 0 0 1 -1 1H9a1 1 0 0 1 -1 -1V10a1 1 0 0 1 1 -1M5 15H4a1 1 0 0 1 -1 -1V4a1 1 0 0 1 1 -1h10a1 1 0 0 1 1 1v1"
    const val MOVE = "M3 7a2 2 0 0 1 2 -2h4l2 2h8a2 2 0 0 1 2 2v8a2 2 0 0 1 -2 2H5a2 2 0 0 1 -2 -2zM9 13h7M13 10l3 3 -3 3"
    const val CHECK = "M5 12l5 5 9 -10"
    const val PAGE_PLUS = "M7 3h10a2 2 0 0 1 2 2v14a2 2 0 0 1 -2 2H7a2 2 0 0 1 -2 -2V5a2 2 0 0 1 2 -2M12 9v6M9 12h6"
}

@Composable
fun LineIcon(path: String, tint: Color, modifier: Modifier = Modifier, size: Dp = 20.dp, weight: Float = 1.8f) {
    val v = remember(path, weight) {
        ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
            .addPath(
                addPathNodes(path), fill = null, stroke = SolidColor(Color.Black), strokeLineWidth = weight,
                strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
            ).build()
    }
    Icon(v, null, modifier.size(size), tint = tint)
}

// ---------- 메뉴: ⋯ 버튼에서 스프링으로 펼쳐지는 팝업 ----------
class MenuScope(val close: () -> Unit)

/** 기준(부모 Box)의 오른쪽 아래로 펼침. 아래 공간이 모자라면 위로, 화면 밖이면 안쪽으로 */
private class MenuPosition(private val gap: Int) : PopupPositionProvider {
    var above = false
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
        val x = (anchorBounds.right - popupContentSize.width).coerceIn(gap, max(gap, windowSize.width - popupContentSize.width - gap))
        above = anchorBounds.bottom + popupContentSize.height + gap > windowSize.height
        val y = if (above) (anchorBounds.top - popupContentSize.height).coerceAtLeast(gap) else anchorBounds.bottom
        return IntOffset(x, y)
    }
}

@Composable
fun Menu(expanded: Boolean, onDismiss: () -> Unit, content: @Composable MenuScope.() -> Unit) {
    val state = remember { MutableTransitionState(false) }
    state.targetState = expanded
    if (!state.currentState && !state.targetState) return // 닫힘 애니메이션까지 끝나면 팝업 제거
    val gap = with(LocalDensity.current) { 8.dp.roundToPx() }
    val position = remember(gap) { MenuPosition(gap) }
    Popup(popupPositionProvider = position, onDismissRequest = onDismiss, properties = PopupProperties(focusable = true)) {
        val t = rememberTransition(state, label = "menu")
        val p by t.animateFloat(
            { if (targetState) spring(dampingRatio = 0.72f, stiffness = 520f) else tween(110) }, label = "open",
        ) { if (it) 1f else 0f }
        val shape = RoundedCornerShape(14.dp)
        Column(
            Modifier
                .graphicsLayer {
                    alpha = p.coerceIn(0f, 1f)
                    scaleX = 0.9f + 0.1f * p
                    scaleY = 0.8f + 0.2f * p
                    translationY = (if (position.above) 6.dp else (-6).dp).toPx() * (1 - p)
                    transformOrigin = TransformOrigin(1f, if (position.above) 1f else 0f) // ⋯ 버튼 쪽에서 자라남
                }
                .padding(top = 4.dp, bottom = 4.dp)
                .width(IntrinsicSize.Max).widthIn(min = 196.dp)
                .shadow(18.dp, shape, ambientColor = Color.Black.copy(alpha = 0.25f))
                .clip(shape).background(pal.surface).border(1.dp, pal.line, shape)
                .padding(6.dp),
        ) { MenuScope(onDismiss).content() }
    }
}

@Composable
fun MenuScope.MenuItem(text: String, icon: String? = null, danger: Boolean = false, onClick: () -> Unit) {
    val c = if (danger) pal.danger else pal.text
    Row(
        Modifier.fillMaxWidth().heightIn(min = 44.dp).clip(RoundedCornerShape(10.dp))
            .clickable { close(); onClick() }.padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (icon != null) LineIcon(icon, if (danger) c else pal.muted, size = 18.dp)
        Text(text, fontSize = 15.sp, color = c, maxLines = 1)
    }
}
