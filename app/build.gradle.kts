plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
android {
  namespace = "pl.personale.traduttore"
  compileSdk = 35
  defaultConfig {
    applicationId = "pl.personale.traduttore"
    minSdk = 30; targetSdk = 35
    versionCode = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()
    versionName = "0.4"
    ndk { abiFilters += "arm64-v8a" }
  }
  val ks = System.getenv("KEYSTORE_FILE")
  if (ks != null) signingConfigs.create("mia") {
    storeFile = file(ks); keyAlias = "app"
    storePassword = System.getenv("KEYSTORE_PASSWORD")
    keyPassword = System.getenv("KEYSTORE_PASSWORD")
  }
  buildTypes { release { signingConfig = signingConfigs.getByName(if (ks != null) "mia" else "debug") } }
  compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
  kotlinOptions { jvmTarget = "17" }
}
dependencies {
  implementation("com.google.mlkit:text-recognition:16.0.1")
  implementation("com.google.mlkit:translate:17.0.3")
  implementation("com.google.mlkit:language-id:17.0.6")
}
