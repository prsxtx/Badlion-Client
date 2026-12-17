package org.polyfrost.oneconfig.internal.ui

import androidx.compose.animation.core.EaseOutCubic
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.platform.Font
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.navigation.compose.rememberNavController
import androidx.navigation.compose.currentBackStackEntryAsState
import kotlin.math.pow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import org.apache.logging.log4j.LogManager
import org.polyfrost.oneconfig.internal.ThemeConfig
import org.polyfrost.oneconfig.internal.ui.components.LocalSearchFieldFocused
import org.polyfrost.oneconfig.internal.ui.components.RetainedVisibility
import org.polyfrost.oneconfig.internal.ui.hud.screens.HudDragLayer
import org.polyfrost.oneconfig.internal.ui.navigation.graph.ModsGraph
import org.polyfrost.oneconfig.internal.ui.navigation.PageRoute
import org.polyfrost.oneconfig.internal.ui.navigation.isOn
import org.polyfrost.oneconfig.internal.ui.shell.LocalShell
import org.polyfrost.oneconfig.internal.ui.shell.LocalShellNavController
import org.polyfrost.oneconfig.internal.ui.shell.Shell
import org.polyfrost.oneconfig.internal.ui.shell.ShellController
import org.polyfrost.oneconfig.internal.ui.themes.Theme
import org.polyfrost.oneconfig.internal.ui.themes.ThemeRegistry
import org.polyfrost.oneconfig.internal.ui.themes.LocalTheme
import org.polyfrost.oneconfig.internal.ui.themes.UITypography
import org.polyfrost.oneconfig.api.hud.v1.HudManager

private val LOGGER = LogManager.getLogger("OneConfig/UI")

fun guiCloseAnimationMillis(): Long =
    if (!ThemeConfig.guiClosingAnimation) 0L
    else (ThemeConfig.animationTime * 1000f).toLong().coerceIn(1L, MAX_CLOSE_ANIMATION_MS)

private const val MAX_CLOSE_ANIMATION_MS = 160L

private const val GRAPH_WAIT_TIMEOUT_MS = 10_000L

@Composable
fun OneConfigInterface(
    windowWidth: Float,
    windowHeight: Float,
    initialRoute: Any = ModsGraph,
    /** Set when [initialRoute] is a page the user was already on which is put back without a transition and keeps its search */
    restoring: Boolean = false,
    openRevision: Int = 0,
    onCloseRequest: () -> Unit = {},
    onCloseReady: ((requestClose: () -> Unit) -> Unit)? = null,
    onOpenReady: ((requestOpen: () -> Unit) -> Unit)? = null,
    shell: ShellController = ShellController.shared,
    shellBackdrop: DrawScope.(Offset) -> Unit = {}
) {
    ThemeRegistry.init()

    val navController = rememberNavController()
    val visibleEntry by navController.currentBackStackEntryAsState()
    val wardrobe = visibleEntry.isOn(COSMETICS_ROUTE) || visibleEntry == null && initialRoute == COSMETICS_ROUTE
    DisposableEffect(navController) {
        shell.navigation.attach(navController)
        onDispose { shell.navigation.detach(navController) }
    }

    LaunchedEffect(initialRoute, openRevision) {
        shell.navigation.attach(navController)
        val alreadyThere = initialRoute == shell.navigation.currentRoute
        if (!restoring) shell.search.clear()

        try {
            if (!alreadyThere) {
                shell.transitions.beginOpening()
                // an initial navigation fires a page transition gated by "Show opening page animation" unless
                // the page is only being put back which should look like it was never left
                val animateOpening = !restoring && ThemeConfig.showOpeningPageAnimation
                // the NavHost only sets its graph once the Shell is composed so wait for it or navigate()
                // crashes with "must call setGraph() before getGraph()"
                if (animateOpening) {
                    var attempts = 0
                    while (attempts++ < 600) {
                        val ready = try {
                            navController.graph; true
                        } catch (_: IllegalStateException) {
                            false
                        }
                        if (ready) break
                        withFrameNanos { }
                    }
                } else {
                    withTimeoutOrNull(GRAPH_WAIT_TIMEOUT_MS) {
                        navController.currentBackStackEntryFlow.first()
                    }
                }
                try {
                    shell.navigation.navigate(initialRoute, clearSearch = !restoring, animate = animateOpening)
                } catch (t: Throwable) {
                    LOGGER.error("Failed to open the OneConfig UI on {}, falling back to the mods page", initialRoute, t)
                    runCatching { shell.navigation.navigate(ModsGraph) }
                }
            }
        } finally {
            shell.transitions.finishOpening()
        }
    }

    var visible by remember { mutableStateOf(false) }
    var opened by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        visible = true
    }

    LaunchedEffect(visible) {
        if (visible) opened = true
        else if (opened) onCloseRequest()
    }

    val searchFocused = remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val requestClose: () -> Unit = {
        // commit any field still being edited before configs save, but keep search focused for reopening
        if (!searchFocused.value) focusManager.clearFocus()
        visible = false
    }
    val requestOpen: () -> Unit = { visible = true }

    SideEffect {
        onCloseReady?.invoke(requestClose)
        onOpenReady?.invoke(requestOpen)
    }

    CompositionLocalProvider(
        LocalCloseRequest provides requestClose,
        LocalSearchFieldFocused provides searchFocused,
        LocalShell provides shell,
        LocalShellNavController provides navController,
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            if (!wardrobe && HudManager.inWorld) HudDragLayer()

            val currentDensity = LocalDensity.current
            val density = if (wardrobe) {
                minOf(windowWidth / 1280f, windowHeight / 708f)
            } else {
                minOf(
                    (windowWidth * 0.62f).coerceAtLeast(900f).coerceAtMost(windowWidth * EDGE_MARGIN_FRACTION) / DESIGN_WIDTH_DP,
                    (windowHeight * 0.62f).coerceAtLeast(506f).coerceAtMost(windowHeight * EDGE_MARGIN_FRACTION) / DESIGN_HEIGHT_DP,
                )
            }
            val adjustedDensity = Density(density.coerceAtLeast(0.25f), currentDensity.fontScale)

            CompositionLocalProvider(LocalDensity provides adjustedDensity) {
                CompositionLocalProvider(
                    LocalLifecycleOwner provides shell.session,
                    LocalViewModelStoreOwner provides shell.session,
                ) {
                    Theme(pixelGrid = false) {
                        val animMs = (ThemeConfig.animationTime * 1000f).toInt().coerceAtLeast(1)
                        val enterMs = if (ThemeConfig.guiOpenAnimation) animMs else 1
                        val exitMs = guiCloseAnimationMillis().toInt().coerceAtLeast(1)
                        val dragAlpha by animateFloatAsState(
                            targetValue = if (shell.layout.hudDragging) ThemeConfig.hudDragUiOpacity.coerceIn(0f, 1f) else 1f,
                            animationSpec = tween(150),
                            label = "hudDragShellAlpha"
                        )

                        val activeTheme = LocalTheme.current
                        val menuTheme = remember(activeTheme) {
                            activeTheme.copy(
                                typography = UITypography(menuFont),
                                backgroundShape = RoundedCornerShape(4.dp),
                                sideBarNavigationEntryShape = RoundedCornerShape(3.dp),
                            ).withControlTrackColor(activeTheme.controlTrackColor)
                        }
                        CompositionLocalProvider(LocalTheme provides menuTheme) {
                        RetainedVisibility(
                            visible = visible,
                            enter = tween(enterMs, easing = EaseOutExpo),
                            exit = tween(exitMs, easing = EaseOutCubic),
                            alphaMultiplier = dragAlpha,
                            openKey = openRevision,
                            modifier = Modifier.onGloballyPositioned {
                                shell.layout.updateShellBounds(it.boundsInRoot())
                            },
                        ) { _ ->
                            Shell(windowWidth, windowHeight, shellBackdrop)
                        }
                        }
                    }
                }
            }
        }
    }
}

internal val COSMETICS_ROUTE = PageRoute("polyplus:wardrobe")
internal const val DESIGN_WIDTH_DP  = 1018f
internal const val DESIGN_HEIGHT_DP = 573f
internal const val EDGE_MARGIN_FRACTION = 0.94f
private val menuFont by lazy { FontFamily(Font("assets/polyplus/mainmenu/reference/Roboto-Regular.ttf")) }

private val EaseOutExpo = Easing { x -> if (x >= 1f) 1f else 1f - 2f.pow(-10f * x) }

val LocalCloseRequest = staticCompositionLocalOf { {} }
