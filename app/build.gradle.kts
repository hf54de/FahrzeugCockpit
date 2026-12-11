plugins { id("com.android.application") }
android {
    namespace = "de.stellantisapp"
    compileSdk { version = release(37) }
    defaultConfig {
        applicationId = "de.stellantisapp"
        minSdk = 26
        targetSdk = 37
        versionCode = 38
        versionName = "0.4.20"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}
dependencies {
    testImplementation("junit:junit:4.13.2")
    testImplementation(files(rootProject.file("test-libs/json-20240303.jar")))
    androidTestImplementation("androidx.test:runner:1.5.2")
    androidTestImplementation("androidx.test.ext:junit:1.1.5")
}
