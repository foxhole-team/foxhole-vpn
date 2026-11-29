package com.foxhole.vpn.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.FrameRateCategory
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.preferredFrameRate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.foxhole.vpn.R
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun VpnBottomSheet(
    onDismiss: () -> Unit,
    onBack: (() -> Unit)? = null,
    gesturesEnabled: Boolean = true,
    footerContent: (@Composable ColumnScope.() -> Unit)? = null,
    heightFraction: Float? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = LocalVpnColors.current
    val dismiss = rememberUpdatedState(onDismiss)
    val allowDismiss = rememberUpdatedState(gesturesEnabled)
    val closing = remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val gestures = remember { VpnSheetGestures() }
    val confirmValueChange = remember { { value: SheetValue -> value != SheetValue.Hidden || allowDismiss.value } }
    val sheetState =
        rememberModalBottomSheetState(skipPartiallyExpanded = true, confirmValueChange = confirmValueChange)
    val sheetMotionSpec = remember { MaterialSheetMotion.fastSpatialSpec() }
    val hideMotionSpec = remember {
        androidx.compose.animation.core.tween<Float>(180, easing = androidx.compose.animation.core.FastOutSlowInEasing)
    }
    val onClose: () -> Unit = {
        if (allowDismiss.value && !closing.value) {
            closing.value = true
            scope.launch {
                try {
                    sheetState.hide()
                    if (!sheetState.isVisible) dismiss.value()
                } finally { closing.value = false }
            }
        }
    }
    VpnModalTheme {
        ModalBottomSheet(
            onDismissRequest = { if (allowDismiss.value) dismiss.value() },
            sheetState = sheetState,
            modifier = (
                if (sheetState.isAnimationRunning) {
                    Modifier.preferredFrameRate(
                        FrameRateCategory.High
                    )
                } else {
                    Modifier
                }
                )
                .semantics {
                    if (gesturesEnabled) {
                        dismiss {
                            onClose()
                            true
                        }
                    }
                },
            sheetGesturesEnabled = gesturesEnabled,
            containerColor = colors.panel,
            contentColor = colors.foreground,
            dragHandle = null,
            contentWindowInsets = { WindowInsets.ime.only(WindowInsetsSides.Bottom) },
            content = {
                SideEffect { MaterialSheetMotion.applyFastSpatialSpec(sheetState, sheetMotionSpec, hideMotionSpec) }
                VpnSheetDialogContent(
                    onBack,
                    gesturesEnabled,
                    footerContent,
                    heightFraction,
                    content,
                    colors,
                    gestures,
                    onClose
                )
            },
        )
    }
}

private fun requestedSheetHeight(heightFraction: Float?, density: Density, normalAvailable: Int): Dp? =
    heightFraction?.let { fraction ->
        require(fraction > 0f && fraction <= .85f)
        with(density) { (normalAvailable * fraction).toDp() }
    }

internal val LocalVpnSheetClose = staticCompositionLocalOf<() -> Unit> { {} }

@Composable
internal fun VpnModalTheme(content: @Composable () -> Unit) {
    val typography = MaterialTheme.typography
    val modal = remember(typography) {
        typography.copy(
            labelLarge = typography.bodyMedium,
            labelMedium = typography.bodySmall,
            labelSmall = typography.bodySmall
        )
    }
    MaterialTheme(typography = modal, content = content)
}

@Composable
private fun VpnSheetDialogContent(
    onBack: (() -> Unit)?,
    gesturesEnabled: Boolean,
    footerContent: (@Composable ColumnScope.() -> Unit)?,
    heightFraction: Float?,
    content: @Composable ColumnScope.() -> Unit,
    colors: VpnColors,
    gestures: VpnSheetGestures,
    onClose: () -> Unit,
) {
    CompositionLocalProvider(LocalVpnSheetClose provides onClose, LocalVpnSheetGestures provides gestures) {
        BackHandler(enabled = !gesturesEnabled || onBack != null) { if (gesturesEnabled) onBack?.invoke() }
        val density = LocalDensity.current
        val windowHeight = LocalWindowInfo.current.containerSize.height
        val topInset = WindowInsets.systemBars.getTop(density)
        val bottomInset = WindowInsets.systemBars.getBottom(density)
        val navigationInset = WindowInsets.navigationBars.getBottom(density)
        val imeInset = WindowInsets.ime.getBottom(density)
        val navigationPadding =
            with(density) { if (imeInset > navigationInset) 0.dp else navigationInset.toDp() }
        val normalAvailable = (windowHeight - topInset - bottomInset).coerceAtLeast(0)
        val maximumHeight = with(density) {
            (normalAvailable * .85f).toDp()
        }
        // Reserve the dialog navigation area explicitly; parent inset consumption must not erase it.
        // Native content insets retain IME avoidance without adding the navigation area twice.
        // Constant window constraints; AnimatedContent owns page-height motion.
        val requestedHeight = requestedSheetHeight(heightFraction, density, normalAvailable)
        Column(
            Modifier.fillMaxWidth().pointerInput(gestures) {
                // Initial-pass parent dispatch runs before a hit scrollable claims this gesture.
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    gestures.begin()
                }
            }.nestedScroll(gestures).then(
                when {
                    requestedHeight != null -> Modifier.height(requestedHeight)
                    windowHeight > 0 -> Modifier.heightIn(max = maximumHeight)
                    else -> Modifier
                }
            ).padding(bottom = navigationPadding)
        ) {
            val handleDescription = stringResource(R.string.vpn_sheet_handle)
            Box(
                Modifier.fillMaxWidth().height(24.dp).semantics { contentDescription = handleDescription },
                contentAlignment = Alignment.Center
            ) {
                Box(Modifier.width(32.dp).height(4.dp).background(colors.muted, RoundedCornerShape(2.dp)))
            }
            VpnNoticeWindow()
            Column(
                Modifier.weight(1f, fill = heightFraction != null).fillMaxWidth().clipToBounds()
            ) { content() }
            footerContent?.invoke(this)
        }
    }
}
