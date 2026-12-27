plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
android {
    namespace = "cz.spanelskaslovicka.app"
    compileSdk = 35
    defaultConfig { applicationId = "cz.spanelskaslovicka.app"; minSdk = 23; targetSdk = 34; versionCode = System.getenv("SPAN_VERSION_CODE")?.toInt() ?: 75; versionName = "1.0" }
    defaultConfig.testInstrumentationRunner = "cz.spanelskaslovicka.app.RegressionRunner"
    sourceSets.getByName("main").assets.srcDir(rootProject.file("database"))
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}
dependencies { testImplementation("junit:junit:4.13.2") }

// Export the very document reviewed alongside the package importer.
val packageDocs = tasks.register<Sync>("packageDocs") {
    from(rootProject.file("docs/PACKAGES.md"))
    into(layout.buildDirectory.dir("generated/packageDocs"))
}
android.sourceSets.getByName("main").assets.srcDir(layout.buildDirectory.dir("generated/packageDocs"))
tasks.named("preBuild").configure { dependsOn(packageDocs) }
