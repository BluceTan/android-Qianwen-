// Top-level build file where you can add configuration options common to all sub-projects/modules.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    id("base")
}

// 自定义清理任务：在项目根目录执行 .\gradlew.bat cleanAll
// 会删除所有模块的 build/ 编译产物和 .kotlin/ 编译缓存
// 使用 Gradle 内置 Delete 任务，兼容配置缓存（configuration cache）
tasks.register<Delete>("cleanAll") {
    group = "build"
    description = "清理所有模块的编译产物（build/）与 Kotlin 编译缓存（.kotlin/）"
    dependsOn("clean", ":app:clean")
    delete(".kotlin", "app/.kotlin")
}
