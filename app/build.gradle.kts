plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
android {
    namespace = "cz.spanelskaslovicka.app"
    compileSdk = 35
    defaultConfig { applicationId = "cz.spanelskaslovicka.app"; minSdk = 23; targetSdk = 34; versionCode = System.getenv("SPAN_VERSION_CODE")?.toInt() ?: 37; versionName = "0.7.1" }
    defaultConfig.testInstrumentationRunner = "cz.spanelskaslovicka.app.RegressionRunner"
    sourceSets.getByName("main").assets.srcDir(rootProject.file("database"))
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}
dependencies { testImplementation("junit:junit:4.13.2") }
