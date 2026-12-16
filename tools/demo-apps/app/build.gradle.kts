plugins {
    id("com.android.application")
}

// name, label, color, android:appCategory, launcher category, has TV banner
val demoApps = listOf(
    listOf("cinemax", "CineMax", "#C62828", "video", "LEANBACK", "yes"),
    listOf("serieland", "Serieland", "#1565C0", "video", "LEANBACK", "yes"),
    listOf("kidstv", "Kids TV", "#F9A825", "video", "LEANBACK", "yes"),
    listOf("deportes", "Deportes+", "#2E7D32", "video", "LEANBACK", "yes"),
    listOf("ritmo", "Ritmo Music", "#00897B", "audio", "LEANBACK", "yes"),
    listOf("podcasts", "Podcasts", "#6A1B9A", "audio", "PHONE", "no"),
    listOf("galaxyrace", "Galaxy Race", "#EF6C00", "game", "LEANBACK", "yes"),
    listOf("puzzlebox", "Puzzle Box", "#00838F", "game", "LEANBACK", "yes"),
    listOf("noticias", "Noticias 24", "#37474F", "news", "PHONE", "no"),
    listOf("fotos", "Fotos", "#AD1457", "image", "PHONE", "no"),
    listOf("tiempo", "El Tiempo", "#0277BD", "productivity", "PHONE", "no"),
    listOf("navegador", "Navegador", "#455A64", "productivity", "LEANBACK", "yes"),
)

android {
    namespace = "com.example.demotv"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.example.demotv"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
    }
    flavorDimensions += "app"
    productFlavors {
        for ((name, label, color, category, launcher, banner) in demoApps.map { it }) {
            create(name) {
                dimension = "app"
                applicationIdSuffix = ".$name"
                resValue("string", "app_label", label)
                resValue("color", "brand", color)
                manifestPlaceholders["category"] = category
                manifestPlaceholders["launcherCategory"] =
                    if (launcher == "LEANBACK") "android.intent.category.LEANBACK_LAUNCHER" else "android.intent.category.LAUNCHER"
                manifestPlaceholders["banner"] = if (banner == "yes") "@drawable/banner" else "@null"
            }
        }
    }
}

operator fun <T> List<T>.component6(): T = this[5]
