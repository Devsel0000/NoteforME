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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SnackbarVisuals
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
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
import android.graphics.Typeface
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

// 시안 "색조와 테마" 보드 그대로. 종이(페이지)는 다크 모드에서도 흰색 유지
data class Palette(
    val bg: Color, val surface: Color, val line: Color, val editorBg: Color, val bar: Color,
    val text: Color, val muted: Color, val accent: Color, val accentSoft: Color, val danger: Color, val dark: Boolean,
    val dangerSoft: Color, val onAccent: Color, val accentTrack: Color, // accentTrack: 슬라이더의 남은 구간
) {
    /** 비활성 아이콘/글자: muted를 흐리게 (pal.line은 대비 1.2~1.4:1이라 안 보임) */
    val disabled: Color get() = muted.copy(alpha = 0.38f)
}

private val LightPalette = Palette(
    bg = Color(0xFFF3F3F0), surface = Color(0xFFFFFFFF), line = Color(0xFFE2E2DD), editorBg = Color(0xFFE4E4DF), bar = Color(0xFFF7F7F4),
    text = Color(0xFF1C1C1E), muted = Color(0xFF6B6B70), accent = Color(0xFF3048C4), accentSoft = Color(0xFFEEF0FA), danger = Color(0xFFA1261B), dark = false,
    dangerSoft = Color(0xFFFBEAE8), onAccent = Color(0xFFFFFFFF), accentTrack = Color(0xFFD6DCF5),
)
private val DarkPalette = Palette(
    bg = Color(0xFF17181B), surface = Color(0xFF222429), line = Color(0xFF33363C), editorBg = Color(0xFF101113), bar = Color(0xFF1C1E22),
    text = Color(0xFFECECEE), muted = Color(0xFFA3A5AC), accent = Color(0xFF8C9EFF), accentSoft = Color(0xFF262C4A), danger = Color(0xFFFF8A80), dark = true,
    dangerSoft = Color(0xFF3A2220), onAccent = Color(0xFF10163A), accentTrack = Color(0xFF39426E),
)

private val LocalPalette = staticCompositionLocalOf { LightPalette }

val pal: Palette
    @Composable @ReadOnlyComposable get() = LocalPalette.current

@Composable
fun NoteTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val p = if (dark) DarkPalette else LightPalette
    // 지정하지 않은 자리에는 Material 기본 보라색이 나오므로, 화면에 쓰이는 자리는 모두 팔레트 색으로 채움
    val scheme = (if (dark) darkColorScheme() else lightColorScheme()).copy(
        primary = p.accent, onPrimary = p.onAccent, primaryContainer = p.accentSoft, onPrimaryContainer = p.accent,
        secondary = p.accent, onSecondary = p.onAccent, secondaryContainer = p.accentTrack, onSecondaryContainer = p.accent,
        tertiary = p.accent, onTertiary = p.onAccent, tertiaryContainer = p.accentSoft, onTertiaryContainer = p.accent,
        background = p.bg, onBackground = p.text, surface = p.surface, onSurface = p.text, surfaceVariant = p.bg, onSurfaceVariant = p.muted,
        surfaceTint = p.accent, surfaceContainerLowest = p.surface, surfaceContainerLow = p.surface, surfaceContainer = p.surface,
        surfaceContainerHigh = p.surface, surfaceContainerHighest = p.line, outline = p.muted, outlineVariant = p.line, error = p.danger,
    )
    val base = Typography()
    val typography = base.copy(
        bodyLarge = base.bodyLarge.copy(fontSize = Type.bodyLarge),
        bodyMedium = base.bodyMedium.copy(fontSize = Type.body),
        bodySmall = base.bodySmall.copy(fontSize = Type.caption),
        labelLarge = base.labelLarge.copy(fontSize = Type.body),
        labelMedium = base.labelMedium.copy(fontSize = Type.caption),
    )
    val shapes = Shapes(small = RoundedCornerShape(Radius.small), medium = RoundedCornerShape(Radius.medium), large = RoundedCornerShape(Radius.large))
    MaterialTheme(colorScheme = scheme, typography = typography, shapes = shapes) {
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
        const val PASTE = "M9 5H7a2 2 0 0 0 -2 2v12a2 2 0 0 0 2 2h10a2 2 0 0 0 2 -2V7a2 2 0 0 0 -2 -2h-2M9 5a2 2 0 0 1 2 -2h2a2 2 0 0 1 2 2v0a2 2 0 0 1 -2 2h-2a2 2 0 0 1 -2 -2z"
    const val BOLD = "M7 5h6a3.5 3.5 0 0 1 0 7H7zm0 7h7a3.5 3.5 0 0 1 0 7H7z"
    const val ITALIC = "M11 5h6M7 19h6M14 5l-4 14"
    const val COPY = "M9 9h10a1 1 0 0 1 1 1v10a1 1 0 0 1 -1 1H9a1 1 0 0 1 -1 -1V10a1 1 0 0 1 1 -1M5 15H4a1 1 0 0 1 -1 -1V4a1 1 0 0 1 1 -1h10a1 1 0 0 1 1 1v1"
    const val MOVE = "M3 7a2 2 0 0 1 2 -2h4l2 2h8a2 2 0 0 1 2 2v8a2 2 0 0 1 -2 2H5a2 2 0 0 1 -2 -2zM9 13h7M13 10l3 3 -3 3"
    const val CHECK = "M5 12l5 5 9 -10"
    const val PAGE_PLUS = "M7 3h10a2 2 0 0 1 2 2v14a2 2 0 0 1 -2 2H7a2 2 0 0 1 -2 -2V5a2 2 0 0 1 2 -2M12 9v6M9 12h6"
    const val SETTINGS = "M10.3 21a1.9 1.9 0 0 1-1.8-1.3l-.4-1.2a1.9 1.9 0 0 0-2.3-1.2l-1.2.4a1.9 1.9 0 0 1-2.2-.9l-1.7-3a1.9 1.9 0 0 1 .5-2.4l1-.8a1.9 1.9 0 0 0 0-2.6l-1-.8a1.9 1.9 0 0 1-.5-2.4l1.7-3a1.9 1.9 0 0 1 2.2-.9l1.2.4a1.9 1.9 0 0 0 2.3-1.2l.4-1.2A1.9 1.9 0 0 1 10.3 3h3.4a1.9 1.9 0 0 1 1.8 1.3l.4 1.2a1.9 1.9 0 0 0 2.3 1.2l1.2-.4a1.9 1.9 0 0 1 2.2.9l1.7 3a1.9 1.9 0 0 1-.5 2.4l-1 .8a1.9 1.9 0 0 0 0 2.6l1 .8a1.9 1.9 0 0 1 .5 2.4l-1.7 3a1.9 1.9 0 0 1-2.2.9l-1.2-.4a1.9 1.9 0 0 0-2.3 1.2l-.4 1.2a1.9 1.9 0 0 1-1.8 1.3zM12 15a3 3 0 1 0 0-6 3 3 0 0 0 0 6"
    const val GRID = "M4 4h6v6H4zm10 0h6v6h-6zM4 14h6v6H4zm10 0h6v6h-6z"
    const val EYE = "M1 12s4-8 11-8 11 8 11 8-4 8-11 8-11-8-11-8zM12 9a3 3 0 1 0 0 6 3 3 0 0 0 0-6z"
    const val EYE_OFF = "M17.94 17.94A10.07 10.07 0 0 1 12 20c-7 0-11-8-11-8a18.45 18.45 0 0 1 5.06-5.94M9.9 4.24A9.12 9.12 0 0 1 12 4c7 0 11 8 11 8a18.5 18.5 0 0 1-2.16 3.19m-6.72-1.07a3 3 0 1 1-4.24-4.24M1 1l22 22"
    const val RULER = "M19.8 4.2a2.5 2.5 0 0 0-3.5 0l-12 12a2.5 2.5 0 0 0 0 3.5l1.4 1.4a2.5 2.5 0 0 0 3.5 0l12-12a2.5 2.5 0 0 0 0-3.5zM7.5 16.5l2-2M9.5 18.5l3-3M11.5 20.5l2-2M13.5 14.5l2-2M15.5 16.5l3-3M17.5 12.5l2-2"
    const val TAPE = "M4 7h16a2 2 0 0 1 2 2v6a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V9a2 2 0 0 1 2-2zM8 7v10M16 7v10"
    const val CROP = "M8 5v10a1 1 0 0 0 1 1h10M5 8h10a1 1 0 0 1 1 1v10M1 5h4M5 1v4M19 23v-4M23 19h-4"
    const val ROTATE = "M20 11A8.1 8.1 0 0 0 4.5 9M4 5v4h4M4 13a8.1 8.1 0 0 0 15.5 2M20 19v-4h-4"
    const val DOCK = "M4 4h16a2 2 0 0 1 2 2v12a2 2 0 0 1 -2 2H4a2 2 0 0 1 -2 -2V6a2 2 0 0 1 2 -2M4 9h16"
    const val DOWNLOAD = "M4 17v2a2 2 0 0 0 2 2h12a2 2 0 0 0 2 -2v-2M7 11l5 5 5 -5M12 4v12"
    const val WARN = "M12 3l10 18H2zM12 10v5M12 18h.01"
    const val MOON = "M12 3a9 9 0 1 0 9 9c0 -.46 -.04 -.92 -.1 -1.36a5.389 5.389 0 0 1 -4.4 2.26a5.405 5.405 0 0 1 -5.4 -5.4c0 -1.81 .89 -3.42 2.26 -4.4a8.88 8.88 0 0 0 -1.36 -.1"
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

/** 디자인 토큰. 사용 빈도 집계(MainActivity+Editor+Theme): 글자 13sp 38회·14sp 17회·12sp 14회·15sp 12회·16sp 3회 등 → 5단계로 흡수 */
object Type {
    val caption = 12.sp // 11, 12
    val body = 14.sp // 13, 14
    val bodyLarge = 16.sp // 15, 16, 17
    val title = 20.sp // 18, 20, 21, 22
    val display = 24.sp
}

/** 모서리: 6·8 → small, 10·12·14 → medium, 16·18·20 → large (2·4·24dp는 썸네일·핸들 같은 예외라 그대로) */
object Radius {
    val small = 8.dp
    val medium = 12.dp
    val large = 18.dp
}

/** 크기: 터치 영역 최소와 아이콘 크기 */
object Dim {
    val touch = 48.dp
    val iconSmall = 16.dp
    val iconMedium = 18.dp
    val icon = 20.dp
    val iconLarge = 22.dp
}

// ---------- 알림(스낵바): Toast 대신. 실패는 색뿐 아니라 아이콘+글자로 구분 ----------
class SnackVisuals(override val message: String, override val actionLabel: String?, val error: Boolean, override val duration: SnackbarDuration) : SnackbarVisuals {
    override val withDismissAction = false
}

class Snacker(private val host: SnackbarHostState, private val scope: CoroutineScope) {
    /** 되돌리기처럼 동작이 있으면 약 5초, 그냥 알림은 기본 길이. 실패는 8초 */
    fun show(message: String, error: Boolean = false, actionLabel: String? = null, onAction: () -> Unit = {}) {
        scope.launch {
            host.currentSnackbarData?.dismiss()
            val timed = actionLabel != null || error
            val v = SnackVisuals(message, actionLabel, error, if (timed) SnackbarDuration.Indefinite else SnackbarDuration.Short)
            val r = if (timed) withTimeoutOrNull(if (actionLabel != null) 5000L else 8000L) { host.showSnackbar(v) } else host.showSnackbar(v)
            if (r == SnackbarResult.ActionPerformed) onAction()
        }
    }
}

val LocalSnacker = staticCompositionLocalOf<Snacker> { error("LocalSnacker가 제공되지 않았습니다") }

@Composable
fun AppSnackHost(host: SnackbarHostState, modifier: Modifier = Modifier) {
    SnackbarHost(host, modifier) { data ->
        val v = data.visuals as? SnackVisuals
        val error = v?.error == true
        val container = if (error) pal.dangerSoft else pal.text
        val content = if (error) pal.danger else pal.bg
        val actionColor = if (error) pal.danger else if (pal.dark) LightPalette.accent else DarkPalette.accent
        Snackbar(
            modifier = Modifier.padding(12.dp),
            shape = RoundedCornerShape(Radius.medium),
            containerColor = container, contentColor = content,
            action = data.visuals.actionLabel?.let { label -> { TextButton(onClick = { data.performAction() }) { Text(label, color = actionColor, fontWeight = FontWeight.Bold) } } },
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                LineIcon(if (error) Ico.WARN else Ico.CHECK, content, size = Dim.iconMedium, weight = 2.2f)
                Text(data.visuals.message, fontSize = Type.body)
            }
        }
    }
}

/** 아이콘만 있는 버튼. label은 TalkBack이 읽는 이름(필수). 토글이면 state로 켜짐/꺼짐을 알린다 */
@Composable
fun IconBtn(
    icon: String, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
    tint: Color = pal.text, size: Dp = 20.dp, weight: Float = 1.8f, state: String? = null, on: Boolean = false,
) {
    androidx.compose.material3.IconButton(
        onClick = onClick,
        // 눈에 보이는 크기는 호출부 modifier가 정하되, 눌리는 영역은 항상 48dp 이상
        modifier = Modifier.sizeIn(minWidth = Dim.touch, minHeight = Dim.touch).then(modifier).semantics {
            contentDescription = label
            if (state != null) stateDescription = state
        },
        enabled = enabled,
    ) {
        // on = 켜진 토글: 색뿐 아니라 모서리의 작은 점으로도 알림
        Box(Modifier.size(size)) {
            LineIcon(icon, tint, size = size, weight = weight)
            if (on) Box(Modifier.align(Alignment.TopEnd).offset(3.dp, (-3).dp).size(7.dp).background(pal.accent, CircleShape).border(1.dp, pal.bar, CircleShape))
        }
    }
}

/** 여러 개 중 고르는 칩. 고른 표시는 앱 어디서나 같게: 연한 남색 바탕 + 남색 테두리 + 남색 글자 */
@Composable
fun SelectChip(selected: Boolean, onClick: () -> Unit, label: String, modifier: Modifier = Modifier, small: Boolean = false) {
    Box(
        modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(Radius.small))
            .background(if (selected) pal.accentSoft else pal.bg)
            .border(1.dp, if (selected) pal.accent else pal.line, RoundedCornerShape(Radius.small))
            .selectable(selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = if (small) 2.dp else 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label, fontSize = if (small) Type.caption else Type.body, maxLines = 1, softWrap = false,
            color = if (selected) pal.accent else pal.text, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
        )
    }
}

/** 토글 상태 문구 */
fun onOff(on: Boolean) = if (on) "켜짐" else "꺼짐"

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
        val shape = RoundedCornerShape(Radius.medium)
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
        Modifier.fillMaxWidth().heightIn(min = Dim.touch).clip(RoundedCornerShape(Radius.medium))
            .clickable(role = Role.Button) { close(); onClick() }.padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (icon != null) LineIcon(icon, if (danger) c else pal.muted, size = Dim.iconMedium)
        Text(text, fontSize = Type.bodyLarge, color = c, maxLines = 1)
    }
}

data class AppFontOption(val key: String, val label: String)

val APP_FONTS = listOf(
    AppFontOption("sans", "나눔고딕"),
    AppFontOption("serif", "나눔명조"),
    AppFontOption("monospace", "코딩체"),
    AppFontOption("rounded", "주아체"),
    AppFontOption("handwriting", "손글씨"),
)

object AppFonts {
    val sansFamily: FontFamily by lazy {
        FontFamily(
            Font(R.font.nanum_gothic_regular, FontWeight.Normal),
            Font(R.font.nanum_gothic_bold, FontWeight.Bold),
        )
    }
    val serifFamily: FontFamily by lazy {
        FontFamily(
            Font(R.font.nanum_myeongjo_regular, FontWeight.Normal),
            Font(R.font.nanum_myeongjo_bold, FontWeight.Bold),
        )
    }
    val monoFamily: FontFamily by lazy {
        FontFamily(
            Font(R.font.nanum_gothic_coding_regular, FontWeight.Normal),
            Font(R.font.nanum_gothic_coding_bold, FontWeight.Bold),
        )
    }
    val roundedFamily: FontFamily by lazy {
        FontFamily(Font(R.font.jua_regular, FontWeight.Normal))
    }
    val handwritingFamily: FontFamily by lazy {
        FontFamily(Font(R.font.nanum_pen_script_regular, FontWeight.Normal))
    }

    fun composeFamily(key: String): FontFamily = when (key) {
        "serif" -> serifFamily
        "monospace" -> monoFamily
        "rounded" -> roundedFamily
        "handwriting" -> handwritingFamily
        else -> sansFamily
    }

    @Volatile private var cachedRes: android.content.res.Resources? = null
    @Volatile private var sansReg: Typeface? = null
    @Volatile private var sansBold: Typeface? = null
    @Volatile private var serifReg: Typeface? = null
    @Volatile private var serifBold: Typeface? = null
    @Volatile private var monoReg: Typeface? = null
    @Volatile private var monoBold: Typeface? = null
    @Volatile private var roundedTf: Typeface? = null
    @Volatile private var handwritingTf: Typeface? = null

    fun setResources(res: android.content.res.Resources) {
        cachedRes = res
    }

    @Synchronized
    fun init(res: android.content.res.Resources) {
        cachedRes = res
        if (sansReg != null) return
        runCatching { sansReg = res.getFont(R.font.nanum_gothic_regular) }
        runCatching { sansBold = res.getFont(R.font.nanum_gothic_bold) }
        runCatching { serifReg = res.getFont(R.font.nanum_myeongjo_regular) }
        runCatching { serifBold = res.getFont(R.font.nanum_myeongjo_bold) }
        runCatching { monoReg = res.getFont(R.font.nanum_gothic_coding_regular) }
        runCatching { monoBold = res.getFont(R.font.nanum_gothic_coding_bold) }
        runCatching { roundedTf = res.getFont(R.font.jua_regular) }
        runCatching { handwritingTf = res.getFont(R.font.nanum_pen_script_regular) }
    }

    private fun loadIfNeeded(current: Typeface?, resId: Int): Typeface? {
        if (current != null) return current
        val r = cachedRes ?: return null
        return runCatching { r.getFont(resId) }.getOrNull()
    }

    fun applyToPaint(paint: android.text.TextPaint, key: String, bold: Boolean = false, italic: Boolean = false) {
        val (tf, hasRealBold) = when (key) {
            "serif" -> {
                val b = if (bold) loadIfNeeded(serifBold, R.font.nanum_myeongjo_bold)?.also { serifBold = it } else null
                val r = b ?: loadIfNeeded(serifReg, R.font.nanum_myeongjo_regular)?.also { serifReg = it }
                r to (b != null)
            }
            "monospace" -> {
                val b = if (bold) loadIfNeeded(monoBold, R.font.nanum_gothic_coding_bold)?.also { monoBold = it } else null
                val r = b ?: loadIfNeeded(monoReg, R.font.nanum_gothic_coding_regular)?.also { monoReg = it }
                r to (b != null)
            }
            "rounded" -> (loadIfNeeded(roundedTf, R.font.jua_regular)?.also { roundedTf = it }) to false
            "handwriting" -> (loadIfNeeded(handwritingTf, R.font.nanum_pen_script_regular)?.also { handwritingTf = it }) to false
            else -> {
                val b = if (bold) loadIfNeeded(sansBold, R.font.nanum_gothic_bold)?.also { sansBold = it } else null
                val r = b ?: loadIfNeeded(sansReg, R.font.nanum_gothic_regular)?.also { sansReg = it }
                r to (b != null)
            }
        }
        paint.typeface = tf ?: when (key) {
            "serif" -> Typeface.SERIF
            "monospace" -> Typeface.MONOSPACE
            else -> Typeface.SANS_SERIF
        }
        paint.isFakeBoldText = bold && !hasRealBold
        paint.textSkewX = if (italic) -0.22f else 0f
    }
}
