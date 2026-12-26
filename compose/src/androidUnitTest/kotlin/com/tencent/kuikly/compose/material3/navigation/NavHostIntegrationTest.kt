/*
 * Tencent is pleased to support the open source community by making KuiklyUI
 * available.
 * Copyright (C) 2026 Tencent. All rights reserved.
 * Licensed under the License of KuiklyUI;
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 * https://github.com/Tencent-TDS/KuiklyUI/blob/main/LICENSE
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

@file:OptIn(
    com.tencent.kuikly.compose.ui.InternalComposeUiApi::class,
    com.tencent.kuikly.compose.ui.ExperimentalComposeUiApi::class,
    com.tencent.kuikly.compose.foundation.ExperimentalFoundationApi::class,
)

package com.tencent.kuikly.compose.material3.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.tencent.kuikly.compose.ComposeContainer
import com.tencent.kuikly.compose.animation.EnterTransition
import com.tencent.kuikly.compose.animation.ExitTransition
import com.tencent.kuikly.compose.animation.core.tween
import com.tencent.kuikly.compose.animation.slideInHorizontally
import com.tencent.kuikly.compose.animation.slideOutHorizontally
import com.tencent.kuikly.compose.platform.Configuration
import com.tencent.kuikly.compose.ui.platform.LocalActivity
import com.tencent.kuikly.compose.ui.platform.LocalConfiguration
import com.tencent.kuikly.compose.ui.platform.LocalOnBackPressedDispatcherOwner
import com.tencent.kuikly.compose.ui.scene.ComposeScene
import com.tencent.kuikly.compose.ui.scene.KuiklyComposeScene
import com.tencent.kuikly.compose.ui.unit.Density
import com.tencent.kuikly.compose.ui.unit.IntRect
import com.tencent.kuikly.core.base.ViewBuilder
import com.tencent.kuikly.core.manager.BridgeManager
import com.tencent.kuikly.core.manager.PagerManager
import com.tencent.kuikly.core.nvi.NativeBridge
import com.tencent.kuikly.core.views.DivView
import com.tencent.kuikly.lifecycle.Lifecycle
import com.tencent.kuikly.lifecycle.LifecycleOwner
import com.tencent.kuikly.lifecycle.LifecycleRegistry
import com.tencent.kuikly.lifecycle.ViewModel
import com.tencent.kuikly.lifecycle.ViewModelStore
import com.tencent.kuikly.lifecycle.ViewModelStoreOwner
import com.tencent.kuikly.lifecycle.compose.LocalLifecycleOwner
import com.tencent.kuikly.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import com.tencent.kuikly.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Dispatchers
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue

class NavHostIntegrationTest {

    private class TabViewModel : ViewModel() {
        var cleared = false
        var counter = 0
        override fun onCleared() {
            cleared = true
        }
    }

    private fun runNavHostTest(
        block: (NavHostFixture) -> Unit,
    ) {
        val pagerId = "NavHostIntegrationTest"
        val bridge = NativeBridge().apply {
            delegate = object : NativeBridge.NativeBridgeDelegate {
                override fun callNative(
                    methodId: Int,
                    arg0: Any?,
                    arg1: Any?,
                    arg2: Any?,
                    arg3: Any?,
                    arg4: Any?,
                    arg5: Any?,
                ): Any? = null
            }
        }
        val previousContextThread = NativeBridge.isContextThread
        NativeBridge.isContextThread = true
        @Suppress("DEPRECATION")
        val previousPageId = BridgeManager.currentPageId
        @Suppress("DEPRECATION")
        fun setPageId(value: String) {
            BridgeManager.currentPageId = value
        }

        BridgeManager.registerNativeBridge(pagerId, bridge)
        PagerManager.registerPageRouter(pagerId) {
            object : ComposeContainer() {
                override fun body(): ViewBuilder = {}
            }
        }
        setPageId(pagerId)
        PagerManager.createPager(pagerId, pagerId, "{\"density\":2.0}")
        val pager = PagerManager.getPager(pagerId) as ComposeContainer
        val rootView = DivView().apply { this.pagerId = pagerId }
        val hostLifecycleOwner = object : LifecycleOwner {
            val registry = LifecycleRegistry(this)
            override val lifecycle: Lifecycle get() = registry
            override val pagerId: String get() = pagerId
        }.apply {
            registry.currentState = Lifecycle.State.RESUMED
        }
        val hostViewModelStoreOwner = object : ViewModelStoreOwner {
            override val viewModelStore = ViewModelStore()
        }
        val scene = KuiklyComposeScene(
            rootKView = rootView,
            density = Density(2f),
            boundsInWindow = IntRect(0, 0, 400, 800),
            coroutineContext = Dispatchers.Unconfined,
        )
        try {
            block(
                NavHostFixture(
                    scene = scene,
                    pager = pager,
                    hostLifecycleOwner = hostLifecycleOwner,
                    hostViewModelStoreOwner = hostViewModelStoreOwner,
                )
            )
        } finally {
            scene.close()
            hostViewModelStoreOwner.viewModelStore.clear()
            PagerManager.destroyPager(pagerId)
            setPageId(previousPageId)
            NativeBridge.isContextThread = previousContextThread
        }
    }

    private class NavHostFixture(
        val scene: ComposeScene,
        val pager: ComposeContainer,
        val hostLifecycleOwner: LifecycleOwner,
        val hostViewModelStoreOwner: ViewModelStoreOwner,
    ) {
        private var nanoTime = 1_000_000L

        fun setContent(content: @Composable () -> Unit) {
            scene.setContent {
                CompositionLocalProvider(
                    LocalLifecycleOwner provides hostLifecycleOwner,
                    LocalViewModelStoreOwner provides hostViewModelStoreOwner,
                    LocalActivity provides pager,
                    LocalOnBackPressedDispatcherOwner provides pager,
                    LocalConfiguration provides Configuration(pager),
                    content = content,
                )
            }
            pumpFrames(4)
        }

        fun pumpFrames(count: Int = 6) {
            repeat(count) {
                nanoTime += 16_666_667L
                scene.render(null, nanoTime)
            }
        }
    }

    private fun NavHostController.switchTab(route: String) {
        val startRoute = graph?.startDestinationRoute ?: ""
        navigate(route) {
            popUpTo(startRoute) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    @Test
    fun fourTabNavigationPreservesStartTabViewModelAndNonStartTabSaveableState() {
        runNavHostTest { fixture ->
            lateinit var navController: NavHostController
            val seenViewModels = mutableMapOf<String, TabViewModel>()
            val saveableIncrements = mutableMapOf<String, () -> Unit>()
            val saveableValues = mutableMapOf<String, Int>()

            fixture.setContent {
                navController = rememberNavController()
                NavHost(
                    navController = navController,
                    startDestination = "tab_home",
                    enterTransition = { EnterTransition.None },
                    exitTransition = { ExitTransition.None },
                    popEnterTransition = { EnterTransition.None },
                    popExitTransition = { ExitTransition.None },
                    preferNativeSlideAnimation = false,
                ) {
                    listOf("tab_home", "tab_discover", "tab_message", "tab_profile").forEach { tab ->
                        composable(tab) {
                            val vm = viewModel { TabViewModel() }
                            seenViewModels.getOrPut(tab) { vm }
                            var count by rememberSaveable { mutableIntStateOf(0) }
                            saveableIncrements[tab] = { count++ }
                            saveableValues[tab] = count
                        }
                    }
                }
            }

            // Initial start tab
            val initialHomeVm = seenViewModels["tab_home"]!!
            initialHomeVm.counter = 100
            saveableIncrements["tab_home"]!!.invoke()
            fixture.pumpFrames()
            assertEquals(1, saveableValues["tab_home"])

            // Switch to tab_discover and mutate both rememberSaveable and ViewModel
            navController.switchTab("tab_discover")
            fixture.pumpFrames()
            val discoverVm = seenViewModels["tab_discover"]!!
            discoverVm.counter = 200
            saveableIncrements["tab_discover"]!!.invoke()
            saveableIncrements["tab_discover"]!!.invoke()
            fixture.pumpFrames()
            assertEquals(2, saveableValues["tab_discover"])

            // Switch to tab_message (tab_discover is popped with saveState = true)
            navController.switchTab("tab_message")
            fixture.pumpFrames()
            assertFalse(discoverVm.cleared, "Saved tab ViewModel must stay alive while in savedStates")

            // Switch back to start tab "tab_home" (hits launchSingleTop = true)
            navController.switchTab("tab_home")
            fixture.pumpFrames()
            assertFalse(initialHomeVm.cleared, "Start tab ViewModel must not be cleared on launchSingleTop")
            assertEquals(100, seenViewModels["tab_home"]?.counter)
            assertEquals(1, saveableValues["tab_home"], "Start tab rememberSaveable must be preserved")

            // Tapping start tab again while already on top still preserves everything
            navController.switchTab("tab_home")
            fixture.pumpFrames()
            assertFalse(initialHomeVm.cleared)
            assertEquals(1, saveableValues["tab_home"])

            // Switch back to "tab_discover" (restores state from savedStates)
            navController.switchTab("tab_discover")
            fixture.pumpFrames()
            assertEquals(200, seenViewModels["tab_discover"]?.counter)
            assertEquals(2, saveableValues["tab_discover"], "Non-start tab rememberSaveable must be restored")
        }
    }

    @Test
    fun navHostProvidesLocalLifecycleOwnerAndLocalViewModelStoreOwnerForComposableAndDialog() {
        runNavHostTest { fixture ->
            lateinit var navController: NavHostController
            val observedOwners = mutableMapOf<String, Pair<LifecycleOwner, ViewModelStoreOwner?>>()
            val routeVms = mutableMapOf<String, TabViewModel>()

            fixture.setContent {
                navController = rememberNavController()
                NavHost(
                    navController = navController,
                    startDestination = "home",
                    enterTransition = { EnterTransition.None },
                    exitTransition = { ExitTransition.None },
                    popEnterTransition = { EnterTransition.None },
                    popExitTransition = { ExitTransition.None },
                    preferNativeSlideAnimation = false,
                ) {
                    composable("home") {
                        observedOwners["home"] = LocalLifecycleOwner.current to LocalViewModelStoreOwner.current
                        routeVms["home"] = viewModel { TabViewModel() }
                    }
                    composable("detail") {
                        observedOwners["detail"] = LocalLifecycleOwner.current to LocalViewModelStoreOwner.current
                        routeVms["detail"] = viewModel { TabViewModel() }
                    }
                    dialog("confirm_dialog") {
                        observedOwners["confirm_dialog"] = LocalLifecycleOwner.current to LocalViewModelStoreOwner.current
                        routeVms["confirm_dialog"] = viewModel { TabViewModel() }
                    }
                }
            }

            val homeEntry = navController.getBackStackEntry("home")
            assertSame(homeEntry, observedOwners["home"]?.first)
            assertSame(homeEntry, observedOwners["home"]?.second)

            navController.navigate("detail")
            fixture.pumpFrames()
            val detailEntry = navController.getBackStackEntry("detail")
            assertSame(detailEntry, observedOwners["detail"]?.first)
            assertSame(detailEntry, observedOwners["detail"]?.second)
            assertNotSame(routeVms["home"], routeVms["detail"])

            navController.navigate("confirm_dialog")
            fixture.pumpFrames()
            val dialogEntry = navController.getBackStackEntry("confirm_dialog")
            assertSame(dialogEntry, observedOwners["confirm_dialog"]?.first)
            assertSame(dialogEntry, observedOwners["confirm_dialog"]?.second)
            assertNotSame(routeVms["detail"], routeVms["confirm_dialog"])

            // Popping dialog clears its ViewModel
            navController.popBackStack()
            fixture.pumpFrames()
            assertTrue(routeVms["confirm_dialog"]!!.cleared)
            assertFalse(routeVms["detail"]!!.cleared)

            // Popping detail clears its ViewModel
            navController.popBackStack()
            fixture.pumpFrames()
            assertTrue(routeVms["detail"]!!.cleared)
            assertFalse(routeVms["home"]!!.cleared)
        }
    }

    @Test
    fun poppedEntryWithoutSaveStateDiscardsSaveableStateOnReturn() {
        runNavHostTest { fixture ->
            lateinit var navController: NavHostController
            var detailCount = -1
            var incrementDetail: (() -> Unit)? = null

            fixture.setContent {
                navController = rememberNavController()
                NavHost(
                    navController = navController,
                    startDestination = "home",
                    enterTransition = { EnterTransition.None },
                    exitTransition = { ExitTransition.None },
                    popEnterTransition = { EnterTransition.None },
                    popExitTransition = { ExitTransition.None },
                    preferNativeSlideAnimation = false,
                ) {
                    composable("home") {}
                    composable("detail") {
                        var count by rememberSaveable { mutableIntStateOf(0) }
                        incrementDetail = { count++ }
                        detailCount = count
                    }
                }
            }

            navController.navigate("detail")
            fixture.pumpFrames()
            incrementDetail!!.invoke()
            fixture.pumpFrames()
            assertEquals(1, detailCount)

            // Pop without saveState -> state must be cleaned up
            navController.popBackStack()
            fixture.pumpFrames()

            // Navigate again -> fresh state
            navController.navigate("detail")
            fixture.pumpFrames()
            assertEquals(0, detailCount)
        }
    }

    @Test
    fun launchSingleTopWithNewArgumentsRecomposesWithoutClearingViewModel() {
        runNavHostTest { fixture ->
            lateinit var navController: NavHostController
            var renderedArg: String? = null
            lateinit var detailVm: TabViewModel

            fixture.setContent {
                navController = rememberNavController()
                NavHost(
                    navController = navController,
                    startDestination = "home",
                    enterTransition = { EnterTransition.None },
                    exitTransition = { ExitTransition.None },
                    popEnterTransition = { EnterTransition.None },
                    popExitTransition = { ExitTransition.None },
                    preferNativeSlideAnimation = false,
                ) {
                    composable("home") {}
                    composable("detail/{id}") { entry ->
                        detailVm = viewModel { TabViewModel() }
                        renderedArg = entry.arguments?.getString("id")
                    }
                }
            }

            navController.navigate("detail/1")
            fixture.pumpFrames()
            assertEquals("1", renderedArg)
            val firstVm = detailVm
            firstVm.counter = 77

            navController.navigate("detail/2") {
                launchSingleTop = true
            }
            fixture.pumpFrames()

            assertEquals("2", renderedArg)
            assertFalse(firstVm.cleared)
            assertSame(firstVm, detailVm)
            assertEquals(77, detailVm.counter)
        }
    }

    @Test
    fun nestedTabSubStackRestoresSaveableStateAndViewModelAfterTabSwitch() {
        runNavHostTest { fixture ->
            lateinit var navController: NavHostController
            var subCount = -1
            var incrementSub: (() -> Unit)? = null
            var subVm: TabViewModel? = null

            fixture.setContent {
                navController = rememberNavController()
                NavHost(
                    navController = navController,
                    startDestination = "tab_home",
                    enterTransition = { EnterTransition.None },
                    exitTransition = { ExitTransition.None },
                    popEnterTransition = { EnterTransition.None },
                    popExitTransition = { ExitTransition.None },
                    preferNativeSlideAnimation = false,
                ) {
                    composable("tab_home") {}
                    composable("tab_discover") {}
                    composable("discover_detail/{id}") {
                        subVm = viewModel { TabViewModel() }
                        var count by rememberSaveable { mutableIntStateOf(0) }
                        incrementSub = { count++ }
                        subCount = count
                    }
                    composable("tab_message") {}
                }
            }

            navController.switchTab("tab_discover")
            fixture.pumpFrames()
            navController.navigate("discover_detail/42")
            fixture.pumpFrames()
            val initialSubVm = subVm!!
            incrementSub!!.invoke()
            fixture.pumpFrames()
            assertEquals(1, subCount)

            // Switch away to tab_message (saves [tab_discover, discover_detail/42])
            navController.switchTab("tab_message")
            fixture.pumpFrames()
            assertFalse(initialSubVm.cleared)

            // Switch back to tab_discover -> restores sub-stack back to discover_detail/42
            navController.switchTab("tab_discover")
            fixture.pumpFrames()
            assertEquals("discover_detail/42", navController.currentRoute)
            assertSame(initialSubVm, subVm)
            assertEquals(1, subCount)
        }
    }

    @Test
    fun animatedPopCompletesLifecycleCleanupAndDiscardsSaveableStateAfterTransition() {
        runNavHostTest { fixture ->
            lateinit var navController: NavHostController
            var detailCount = -1
            var incrementDetail: (() -> Unit)? = null
            var detailVm: TabViewModel? = null

            fixture.setContent {
                navController = rememberNavController()
                NavHost(
                    navController = navController,
                    startDestination = "home",
                    enterTransition = { slideInHorizontally(tween(64)) { it } },
                    exitTransition = { slideOutHorizontally(tween(64)) { -it / 3 } },
                    popEnterTransition = { slideInHorizontally(tween(64)) { -it / 3 } },
                    popExitTransition = { slideOutHorizontally(tween(64)) { it } },
                    preferNativeSlideAnimation = false,
                ) {
                    composable("home") {}
                    composable("detail") {
                        detailVm = viewModel { TabViewModel() }
                        var count by rememberSaveable { mutableIntStateOf(0) }
                        incrementDetail = { count++ }
                        detailCount = count
                    }
                }
            }

            navController.navigate("detail")
            fixture.pumpFrames(10)
            val firstVm = detailVm!!
            incrementDetail!!.invoke()
            fixture.pumpFrames(4)
            assertEquals(1, detailCount)

            // Start animated pop
            navController.popBackStack()
            fixture.pumpFrames(1)
            // Transition still in progress -> ViewModel is not cleared until exit completes
            assertFalse(firstVm.cleared, "ViewModel should stay alive while exit transition is running")

            // Advance past 64ms transition duration so AnimatedContent disposes popped entry
            fixture.pumpFrames(10)
            assertTrue(firstVm.cleared, "ViewModel must be cleared after exit transition completes")

            // Re-entering detail must start with clean SaveableState
            navController.navigate("detail")
            fixture.pumpFrames(10)
            assertEquals(0, detailCount)
        }
    }
}
