import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// 안드로이드 플러그인도 안드로이드 의존도 넣지 않는다. 그래서 여기서 android.*를 쓰면 컴파일이 실패한다.
plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_17
        // 빌드에 쓰는 JDK에만 있는 새 API를 쓰지 못하게 한다.
        freeCompilerArgs.add("-Xjdk-release=17")
    }
}

dependencies {
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.serialization.json)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
