package com.example.miuixdemo

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 让内容绘制到状态栏/导航栏下面，Miuix 的各组件会自己处理 inset
        enableEdgeToEdge()
        setContent {
            App()
        }
    }
}
