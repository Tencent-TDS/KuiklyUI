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

package com.tencent.kuikly.compose.material3.navigation

import com.tencent.kuikly.core.nvi.NativeBridge
import com.tencent.kuikly.lifecycle.Lifecycle
import com.tencent.kuikly.lifecycle.LifecycleOwner
import com.tencent.kuikly.lifecycle.LifecycleRegistry
import com.tencent.kuikly.lifecycle.ViewModel
import com.tencent.kuikly.lifecycle.ViewModelProvider
import com.tencent.kuikly.lifecycle.viewmodel.CreationExtras
import kotlin.reflect.KClass
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertSame

class NavHostControllerTest {

    private class TrackerViewModel : ViewModel() {
        var cleared = false
        override fun onCleared() {
            cleared = true
        }
    }

    private val trackerFactory = object : ViewModelProvider.Factory {
        override fun <T : ViewModel> create(modelClass: KClass<T>, extras: CreationExtras): T {
            @Suppress("UNCHECKED_CAST")
            return TrackerViewModel() as T
        }
    }

    private inline fun withContextThread(block: () -> Unit) {
        val prev = NativeBridge.isContextThread
        NativeBridge.isContextThread = true
        try {
            block()
        } finally {
            NativeBridge.isContextThread = prev
        }
    }

    private fun createTabController(): NavHostController {
        val hostOwner = object : LifecycleOwner {
            val registry = LifecycleRegistry(this)
            override val lifecycle: Lifecycle get() = registry
            override val pagerId: String get() = ""
        }.apply {
            registry.currentState = Lifecycle.State.RESUMED
        }
        return NavHostController().apply {
            setLifecycleOwner(hostOwner)
            navigatorProvider.addNavigator(DialogNavigator())
            graph = createGraph(startDestination = "home") {
                composable("home") {}
                composable("discover") {}
                composable("discover_detail/{id}") {}
                composable("message") {}
                composable("detail/{id}") {}
            }
            navigate("home")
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
    fun launchSingleTopOnTabReturnReusesStartDestinationEntryAndViewModel() = withContextThread {
        val controller = createTabController()
        val initialHomeEntry = controller.currentBackStackEntry!!
        val initialVm = ViewModelProvider.create(
            initialHomeEntry.viewModelStore,
            trackerFactory,
        )[TrackerViewModel::class]

        // Switch away to discover tab, then back to start destination "home"
        controller.switchTab("discover")
        assertEquals("discover", controller.currentRoute)

        controller.switchTab("home")

        val restoredHomeEntry = controller.currentBackStackEntry!!
        assertEquals("home", restoredHomeEntry.route)
        assertEquals(initialHomeEntry.id, restoredHomeEntry.id)
        assertSame(initialHomeEntry, restoredHomeEntry)
        assertFalse(initialVm.cleared, "Start tab ViewModel must not be cleared on launchSingleTop")

        val currentVm = ViewModelProvider.create(
            restoredHomeEntry.viewModelStore,
            trackerFactory,
        )[TrackerViewModel::class]
        assertSame(initialVm, currentVm)
        assertEquals(Lifecycle.State.RESUMED, restoredHomeEntry.lifecycle.currentState)
    }

    @Test
    fun launchSingleTopOnSameDestinationUpdatesArgumentsWithoutDestroyingEntry() = withContextThread {
        val controller = createTabController()
        controller.navigate("detail/1")
        val firstEntry = controller.currentBackStackEntry!!
        val firstVm = ViewModelProvider.create(
            firstEntry.viewModelStore,
            trackerFactory,
        )[TrackerViewModel::class]
        assertEquals("1", firstEntry.arguments?.getString("id"))

        controller.navigate("detail/2") {
            launchSingleTop = true
        }

        val currentEntry = controller.currentBackStackEntry!!
        assertEquals(firstEntry.id, currentEntry.id)
        assertEquals("detail/2", currentEntry.route)
        assertEquals("2", currentEntry.arguments?.getString("id"))
        assertFalse(firstVm.cleared, "launchSingleTop must not clear ViewModelStore")
        val currentVm = ViewModelProvider.create(
            currentEntry.viewModelStore,
            trackerFactory,
        )[TrackerViewModel::class]
        assertSame(firstVm, currentVm)
    }

    @Test
    fun popBackStackWithoutSingleTopCreatesDistinctEntry() = withContextThread {
        val controller = createTabController()
        val firstHome = controller.currentBackStackEntry!!

        controller.navigate("discover")
        controller.navigate("home") {
            popUpTo("home") { inclusive = true }
        }

        val newHome = controller.currentBackStackEntry!!
        assertNotEquals(firstHome.id, newHome.id)
    }

    @Test
    fun popUpToSaveStatePreservesNestedTabSubStackUnderRootTabRoute() = withContextThread {
        val controller = createTabController()
        controller.switchTab("discover")
        controller.navigate("discover_detail/42")
        assertEquals(3, controller.backStackSize)

        val discoverEntry = controller.getBackStackEntry("discover")
        val detailEntry = controller.getBackStackEntry("discover_detail/42")

        // Switch to message tab with saveState = true
        controller.switchTab("message")
        assertEquals("message", controller.currentRoute)
        assertEquals(2, controller.backStackSize)
        assertEquals(Lifecycle.State.CREATED, discoverEntry.lifecycle.currentState)
        assertEquals(Lifecycle.State.CREATED, detailEntry.lifecycle.currentState)

        // Switch back to discover tab -> restores [discover, discover_detail/42]
        controller.switchTab("discover")
        assertEquals(3, controller.backStackSize)
        assertEquals("discover_detail/42", controller.currentRoute)
        assertSame(discoverEntry, controller.getBackStackEntry("discover"))
        assertSame(detailEntry, controller.getBackStackEntry("discover_detail/42"))
        assertEquals(Lifecycle.State.RESUMED, detailEntry.lifecycle.currentState)
    }
}
