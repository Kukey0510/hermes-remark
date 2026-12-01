plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.kukey.hermesremark"
    compileSdk = 36

    // 稳定签名：CI 里由 secrets 解出 keystore 并注入环境变量；本地没有就不设，
    // 否则每次 CI 生成的 debug key 都不同 → 新包只能卸载重装（不能覆盖升级）。
    val stableKeystore = System.getenv("REMARK_KEYSTORE")?.takeIf { file(it).exists() }
    signingConfigs {
        if (stableKeystore != null) {
            create("stable") {
                storeFile = file(stableKeystore)
                storePassword = System.getenv("REMARK_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("REMARK_KEY_ALIAS")
                keyPassword = System.getenv("REMARK_KEY_PASSWORD")
            }
        }
    }

    defaultConfig {
        applicationId = "com.kukey.hermesremark"
        minSdk = 31
        targetSdk = 36
        versionCode = System.getenv("REMARK_VERSION_CODE")?.toIntOrNull() ?: 1
        versionName = "1.0"
    }
    buildTypes {
        debug {
            manifestPlaceholders["networkSecurityConfig"] = "@xml/network_security_config_debug"
            if (System.getenv("REMARK_KEYSTORE") != null) signingConfig = signingConfigs.getByName("stable")
        }
        release {
            isMinifyEnabled = false
            manifestPlaceholders["networkSecurityConfig"] = "@xml/network_security_config"
            if (System.getenv("REMARK_KEYSTORE") != null) signingConfig = signingConfigs.getByName("stable")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true; buildConfig = true }
    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    debugImplementation(libs.compose.ui.tooling)
    implementation(libs.activity.compose)
    implementation(libs.navigation.compose)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    implementation(libs.okhttp)
    implementation(libs.work.runtime)
}

// Run the dependency-free JVM checks as part of the usual debug unit-test entry point.
val reminderBoundaryChecks by tasks.registering(JavaExec::class) {
    dependsOn("compileDebugUnitTestKotlin", "compileDebugUnitTestJavaWithJavac")
    classpath = files(providers.provider {
        tasks.named<Test>("testDebugUnitTest").get().classpath
    })
    mainClass.set("com.kukey.hermesremark.alarm.ReminderBoundaryChecks")
}

tasks.withType<Test>().configureEach {
    if (name == "testDebugUnitTest") {
        dependsOn(reminderBoundaryChecks)
        include("**/*.class")
        exclude("**/ReminderBoundaryChecks*.class")
    }
}
