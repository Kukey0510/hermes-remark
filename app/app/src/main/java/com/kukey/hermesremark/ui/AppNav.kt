package com.kukey.hermesremark.ui

import androidx.compose.runtime.Composable
import androidx.navigation.NavType
import androidx.navigation.compose.*
import androidx.navigation.navArgument
import com.kukey.hermesremark.AppContainer

@Composable fun AppNav(container: AppContainer) {
    val nav = rememberNavController()
    NavHost(nav, startDestination = if (container.tokens.configured) "list" else "settings") {
        composable("list") { ListScreen(container, { nav.navigate("detail/$it") }, { nav.navigate("settings") }) }
        composable("detail/{id}", arguments = listOf(navArgument("id") { type = NavType.StringType })) {
            DetailScreen(container, it.arguments!!.getString("id")!!, nav::popBackStack)
        }
        composable("settings") {
            SettingsScreen(container) {
                nav.navigate("list") { popUpTo("settings") { inclusive = true }; launchSingleTop = true }
            }
        }
    }
}
