package com.test.testapplication.ui.components

import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.test.testapplication.ui.theme.TestApplicationTheme
import com.test.testapplication.util.AppLog

// 对比：普通 var 计数器（反例） vs 状态计数器（正例）
@Composable
fun StateDemo(modifier: Modifier = Modifier) {
    // 每次重组都会执行到这里：观察"什么时候发生重组"（tag 自动是 StateDemoKt）
    AppLog.d("StateDemo 重组中")

    // 反例：普通局部变量——每次重组都会重置，改了也不触发重组
    var plainCount = 0

    // 正例：可观察状态——remember 让它活过重组，mutableIntStateOf 让 Compose 能感知变化
    var stateCount by remember { mutableIntStateOf(0) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "反例：普通 var 计数器",
            style = MaterialTheme.typography.titleMedium
        )
        Text(
            text = "$plainCount",
            style = MaterialTheme.typography.displayMedium
        )
        Button(onClick = {
            AppLog.d("StateDemo", "普通按钮被点击，plainCount++（不会触发重组）")
            plainCount++
        }) {
            Text(text = "普通 var +1（没反应）")
        }

        Spacer(modifier = Modifier.height(32.dp))

        Text(
            text = "正例：状态计数器",
            style = MaterialTheme.typography.titleMedium
        )
        Text(
            text = "$stateCount",
            style = MaterialTheme.typography.displayMedium
        )
        Button(onClick = {
            Log.d("StateDemo", "状态按钮被点击，stateCount++ 之前 = $stateCount")
            stateCount++
            AppLog.d("StateDemo", "stateCount++ 之后 = $stateCount，接下来触发重组")
        }) {
            Text(text = "状态 +1（会刷新）")
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun StateDemoPreview() {
    TestApplicationTheme {
        StateDemo()
    }
}
