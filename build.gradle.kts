// Plugin versions mirror upstream mpv-android (AGP 9 with built-in Kotlin, KGP on the classpath).
// They were NOT built in the authoring environment; the first CI run is their test.
buildscript {
    repositories {
        mavenCentral()
        google()
    }
    dependencies {
        classpath("com.android.tools.build:gradle:9.2.1")
        classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:2.2.21")
    }
}

allprojects {
    repositories {
        mavenCentral()
        google()
    }
}
