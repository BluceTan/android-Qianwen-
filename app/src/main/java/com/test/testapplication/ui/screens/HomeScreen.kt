package com.test.testapplication.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.test.testapplication.ui.components.StateDemo

// 首页：计数器 + 两个跳转按钮
@Composable
fun HomeScreen(
    onGoDetail: () -> Unit,
    onGoAutomation: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxSize()) {
        // StateDemo 占满剩余空间，按钮固定在底部
        StateDemo(modifier = Modifier.weight(1f))
        Button(
            onClick = onGoAutomation,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        ) {
            Text("千问智发 · 悬浮窗自动化")
        }
        Button(
            onClick = onGoDetail,
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Text("去详情页")
        }
    }
}
