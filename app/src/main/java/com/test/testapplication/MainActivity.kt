package com.test.testapplication

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.ui.Modifier
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.test.testapplication.automation.AutomationScreen
import com.test.testapplication.ui.screens.DetailScreen
import com.test.testapplication.ui.screens.HomeScreen
import com.test.testapplication.ui.theme.TestApplicationTheme

// App 展示
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            TestApplicationTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    // 路由表：NavHost ≈ React Router 的 <Routes>
                    val navController = rememberNavController()
                    NavHost(
                        navController = navController,
                        startDestination = "home",
                        modifier = Modifier.padding(innerPadding)
                    ) {
                        // "home" 路由 → 首页
                        composable("home") {
                            HomeScreen(
                                onGoDetail = { navController.navigate("detail") },
                                onGoAutomation = { navController.navigate("automation") }
                            )
                        }
                        // "detail" 路由 → 详情页
                        composable("detail") {
                            DetailScreen(
                                onBack = { navController.popBackStack() }
                            )
                        }
                        // "automation" 路由 → 千问智发悬浮窗自动化
                        composable("automation") {
                            AutomationScreen(
                                onBack = { navController.popBackStack() }
                            )
                        }
                    }
                }
            }
        }
    }
}
