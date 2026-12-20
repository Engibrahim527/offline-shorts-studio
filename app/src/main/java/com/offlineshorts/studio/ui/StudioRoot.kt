package com.offlineshorts.studio.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.offlineshorts.studio.engine.VideoKind

@Composable
fun StudioRoot(openRequest: String?, onOpened: () -> Unit) {
    val nav = rememberNavController()
    val vm: StudioViewModel = viewModel()
    val str = LocalStrings.current
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route ?: "home"
    val tabs = listOf("home", "library", "settings")

    LaunchedEffect(openRequest) {
        if (openRequest != null) {
            nav.navigate("video/$openRequest")
            onOpened()
        }
    }

    Scaffold(
        bottomBar = {
            if (route in tabs) NavigationBar {
                val items = listOf(
                    Triple("home", str.tabCreate, Icons.Filled.AddCircle),
                    Triple("library", str.tabLibrary, Icons.Filled.VideoLibrary),
                    Triple("settings", str.tabSettings, Icons.Filled.Settings),
                )
                for ((r, label, icon) in items) NavigationBarItem(
                    selected = route == r,
                    onClick = {
                        nav.navigate(r) {
                            popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    icon = { Icon(icon, null) },
                    label = { Text(label) },
                )
            }
        },
    ) { pad ->
        NavHost(nav, startDestination = "home", modifier = Modifier.padding(pad)) {
            composable("home") { HomeScreen(vm, onKind = { nav.navigate("new/${it.id}") }, onOpen = { p -> nav.navigate(if (vm.store.hasVideo(p.id)) "video/${p.id}" else "edit/${p.id}") }) }
            composable("new/{kind}") { e ->
                val kind = VideoKind.of(e.arguments?.getString("kind") ?: "comedy")
                NewScreen(vm, kind, onBack = { nav.popBackStack() }, onCreated = { p ->
                    nav.navigate("edit/${p.id}") { popUpTo("home") }
                })
            }
            composable("edit/{id}") { e ->
                EditorScreen(vm, e.arguments!!.getString("id")!!, onBack = { nav.popBackStack() }, onRender = { id ->
                    vm.render(id)
                    nav.navigate("video/$id") { popUpTo("edit/$id") { inclusive = true } }
                })
            }
            composable("video/{id}") { e ->
                val id = e.arguments!!.getString("id")!!
                VideoScreen(vm, id, onBack = { nav.popBackStack() }, onEdit = { nav.navigate("edit/$id") { popUpTo("video/$id") { inclusive = true } } })
            }
            composable("library") { LibraryScreen(vm, onOpen = { p -> nav.navigate(if (vm.store.hasVideo(p.id)) "video/${p.id}" else "edit/${p.id}") }) }
            composable("settings") { SettingsScreen(vm) }
        }
    }
}
