plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.juandiego.priuslauncher"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.juandiego.priuslauncher"
        minSdk = 24          // Android 7.0 en adelante
        targetSdk = 35
        versionCode = 3
        versionName = "3.0"

        // Clave de Google Maps: viene del "secret" MAPS_API_KEY de GitHub (o vacía = mapa de respaldo)
        val mapsKey = System.getenv("MAPS_API_KEY") ?: (project.findProperty("MAPS_API_KEY") as String?) ?: ""
        manifestPlaceholders["MAPS_API_KEY"] = mapsKey
        buildConfigField("String", "MAPS_API_KEY", "\"" + mapsKey + "\"")
    }

    buildFeatures {
        buildConfig = true
    }

    // Dos versiones del mismo launcher, una para cada carro
    flavorDimensions += "carro"
    productFlavors {
        create("prius") {
            dimension = "carro"
            applicationId = "com.juandiego.priuslauncher"
            // Fusión v3 + v4.2 con diseño Tesla + Apple (src/ta) + ecualizador
            versionCode = 6
            versionName = "6.0"
        }
        create("jeep") {
            dimension = "carro"
            applicationId = "com.juandiego.jeeplauncher"
            // Tesla + Apple (src/ta) con la foto del Jeep de CARO (Android 8.1) + ecualizador
            versionCode = 6
            versionName = "6.0"
        }
    }

    // CarGO v4: el mismo código para los dos carros; cada sabor pone su foto, medidas y colores
    sourceSets {
        // Prius: diseño Tesla + Apple (fusión v3 + v4.2), en su propia carpeta para no tocar el Jeep
        getByName("prius") {
            java.srcDir("src/ta/java")
            res.srcDir("src/ta/res")
            assets.srcDir("src/ta/assets")
        }
        getByName("jeep") {
            java.srcDir("src/ta/java")
            res.srcDir("src/ta/res")
            assets.srcDir("src/ta/assets")
        }
    }

    // Llave fija: así cada versión nueva se instala encima de la anterior
    signingConfigs {
        create("fija") {
            storeFile = file("prius-launcher.keystore")
            storePassword = "priuslauncher"
            keyAlias = "prius"
            keyPassword = "priuslauncher"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("fija")
        }
        // Versión final: optimizada y comprimida (más ligera y rápida)
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("fija")
        }
    }

    lint {
        abortOnError = false
        textReport = true
        textOutput = file("build/lint.txt")
        checkOnly += setOf("NewApi", "InlinedApi", "WrongConstant", "ResourceType", "MissingDefaultResource")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation("com.google.android.gms:play-services-maps:18.2.0")
}
