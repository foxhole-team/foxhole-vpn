package com.foxhole.vpn.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.ui.FrameRateCategory
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.preferredFrameRate
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.foxhole.vpn.router.scene.LocalRouterSceneExit
import com.foxhole.vpn.router.scene.RouterSceneExit
import com.foxhole.vpn.ui.motion.LocalModalSurface
import com.foxhole.vpn.ui.motion.modalAppearance
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun VpnBottomSheet(
    onDismiss: () -> Unit,
    onBack: (() -> Unit)? = null,
    gesturesEnabled: Boolean = true,
    footerContent: (@Composable ColumnScope.() -> Unit)? = null,
    heightFraction: Float? = null,
    swipeEnabled: Boolean = true,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = LocalVpnColors.current
    val dismiss = rememberUpdatedState(onDismiss)
    val allowDismiss = rememberUpdatedState(gesturesEnabled)
    val closing = remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val gestures = remember { VpnSheetGestures() }
    val routerExit = remember(scope) { RouterSceneExit(scope) }
    val requestHide = remember { mutableStateOf<() -> Unit>({}) }
    val confirmValueChange = remember<(SheetValue) -> Boolean> {
        {
            canSettleSheet(it == SheetValue.Hidden, allowDismiss.value, closing.value, routerExit, requestHide.value)
        }
    }
    val sheetState =
        rememberModalBottomSheetState(skipPartiallyExpanded = true, confirmValueChange = confirmValueChange)
    val onClose: () -> Unit = {
        if (allowDismiss.value && !closing.value) {
            closing.value = true
            scope.launch {
                try {
                    routerExit.withSheetHide { sheetState.hide() }
                    if (!sheetState.isVisible) dismiss.value()
                } finally { closing.value = false }
            }
        }
    }
    SideEffect { requestHide.value = onClose }
    VpnModalTheme {
        val modal = modalAppearance()
        val shape = androidx.compose.material3.BottomSheetDefaults.ExpandedShape
        ModalBottomSheet(
            onDismissRequest = {
                if (allowDismiss.value && !closing.value) {
                    if (routerExit.active && sheetState.isVisible) onClose() else dismiss.value()
                }
            },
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
            sheetGesturesEnabled = gesturesEnabled && swipeEnabled && !closing.value && !routerExit.active,
            shape = shape,
            scrimColor = modal.scrim,
            containerColor = modal.surface,
            contentColor = colors.foreground,
            dragHandle = null,
            contentWindowInsets = { WindowInsets.ime.only(WindowInsetsSides.Bottom) },
            content = {
                CompositionLocalProvider(
                    LocalRouterSceneExit provides routerExit,
                    LocalModalSurface provides modal.surface,
                    LocalVpnColors provides colors.copy(muted = modal.secondary, faint = modal.faint)
                ) {
                    VpnSheetDialogContent(
                        onBack?.let { back -> { routerExit.beforeBack(back) } },
                        gesturesEnabled,
                        swipeEnabled,
                        footerContent,
                        heightFraction,
                        content,
                        gestures,
                        onClose
                    )
                }
            },
        )
    }
}

private fun canSettleSheet(
    hidden: Boolean,
    dismissAllowed: Boolean,
    closing: Boolean,
    scene: RouterSceneExit,
    requestHide: () -> Unit
): Boolean {
    if (!hidden) return true
    if (dismissAllowed && !closing && scene.active) {
        requestHide()
        return false
    }
    return dismissAllowed
}

private fun requestedSheetHeight(heightFraction: Float?, density: Density, normalAvailable: Int): Dp? =
    heightFraction?.takeIf { normalAvailable > 0 }?.let { fraction ->
        require(fraction > 0f && fraction <= 1f)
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
    swipeEnabled: Boolean,
    footerContent: (@Composable ColumnScope.() -> Unit)?,
    heightFraction: Float?,
    content: @Composable ColumnScope.() -> Unit,
    gestures: VpnSheetGestures,
    onClose: () -> Unit,
) {
    CompositionLocalProvider(LocalVpnSheetClose provides onClose, LocalVpnSheetGestures provides gestures) {
        val sceneOwnsExit = LocalRouterSceneExit.current?.active == true
        BackHandler(enabled = !gesturesEnabled || onBack != null || sceneOwnsExit) {
            if (gesturesEnabled) (onBack ?: onClose).invoke()
        }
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
            Modifier.fillMaxWidth().testTag(VPN_SHEET_SURFACE_TAG).then(
                if (swipeEnabled) {
                    Modifier.pointerInput(gestures) {
                        // Initial-pass parent dispatch runs before a hit scrollable claims this gesture.
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            gestures.begin()
                        }
                    }.nestedScroll(gestures).then(
                        if (sceneOwnsExit && gesturesEnabled) {
                            Modifier.routerSheetDismissSwipe(gestures, onClose)
                        } else {
                            Modifier
                        }
                    )
                } else {
                    Modifier
                }
            ).then(
                when {
                    requestedHeight != null -> Modifier.height(requestedHeight)
                    normalAvailable > 0 -> Modifier.heightIn(max = maximumHeight)
                    else -> Modifier
                }
            ).padding(top = 12.dp, bottom = navigationPadding)
        ) {
            VpnNoticeWindow()
            Column(
                bodyWeight(footerContent != null, requestedHeight != null).fillMaxWidth().clipToBounds()
            ) { content() }
            footerContent?.invoke(this)
        }
    }
}

internal const val VPN_SHEET_SURFACE_TAG = "vpn_sheet_surface"

private fun ColumnScope.bodyWeight(hasFooter: Boolean, fixedHeight: Boolean): Modifier =
    if (hasFooter || fixedHeight) Modifier.weight(1f, fill = fixedHeight) else Modifier
