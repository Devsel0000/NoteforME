plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.noteforme"
    compileSdk = 37
    defaultConfig {
        applicationId = "com.noteforme"
        minSdk = 29 // 저지연 필기(front-buffer)가 Android 10+
        targetSdk = 36
        versionCode = 2
        versionName = "0.2"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    buildFeatures { compose = true }

    // 기기 테스트(connectedItestAndroidTest)는 끝나면 설치한 앱을 지움.
    // 실사용 앱(com.noteforme)의 노트까지 지워지지 않게, 테스트는 이름이 다른 앱(com.noteforme.itest)으로만 돌림
    testBuildType = "itest"
    buildTypes {
        create("itest") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".itest"
            matchingFallbacks += "debug"
        }
    }
    sourceSets { getByName("itest") { kotlin.directories.add("src/release/java") } } // SampleData 자리
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.09.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material3:material3-window-size-class")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.ink:ink-authoring:1.0.0")
    implementation("androidx.ink:ink-brush:1.0.0")
    implementation("androidx.ink:ink-strokes:1.0.0")
    implementation("androidx.ink:ink-geometry:1.0.0")
    implementation("androidx.ink:ink-rendering:1.0.0")
    implementation("androidx.input:input-motionprediction:1.0.0")
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test:runner:1.7.0")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
}
