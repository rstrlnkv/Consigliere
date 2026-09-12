plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

android {
    namespace = "me.strlnkv.mafia.data"
    compileSdk = 37

    defaultConfig {
        minSdk = 26
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

kotlin {
    jvmToolchain(21)
}

// One declaration for both uses — KSP writes the schema here, and the tests read it from here.
val schemaDir = layout.projectDirectory.dir("schemas")

ksp {
    arg("room.schemaLocation", schemaDir.asFile.path)
}

dependencies {
    api(project(":engine"))

    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    implementation(libs.datastore.preferences)
    implementation(libs.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    ksp(libs.room.compiler)

    testImplementation(libs.kotlin.test)
    testImplementation(libs.junit4)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.coroutines.test)
    testImplementation(libs.room.testing)
}

tasks.withType<Test> {
    // `schemas/` is read off disk by `SchemaTest` (which enumerates the directory) and by
    // `PlayerMigrationTest.createEmpty`, not through the classpath. Without this line the
    // task stays UP-TO-DATE and FROM-CACHE when only a schema moves — and the club archive's
    // guard, "a missing migration is a red test", is exactly the red that would not fire.
    inputs.dir(schemaDir).withPropertyName("roomSchemas")
}
