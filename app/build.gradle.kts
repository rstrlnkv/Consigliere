plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
}

android {
    namespace = "me.strlnkv.mafia.app"
    compileSdk = 37

    defaultConfig {
        applicationId = "me.strlnkv.mafia"
        minSdk = 26
        targetSdk = 37
        // **Версия меняется вместе со сборкой, которую отдают на телефон.**
        //
        // Пока она стояла на 0.1.0 и единице, сорок шесть коммитов уехали на устройство
        // под тем же номером: система показывала «обновлено», а приложение — прежнюю
        // строку в «О приложении», и отличить свежую сборку от вчерашней было нечем.
        // Владелец так и сказал: «у меня ничего не изменилось на телефоне».
        //
        // 0.2.0, а не 0.1.1: между версиями приложение сменило имя, переделало главный
        // экран, завело скрытие ролей, выгрузку данных, правила игры, движение и ввод
        // голосов счётом. Это вторая редакция, а не заплатка к первой.
        versionCode = 2
        versionName = "0.2.0"
    }

    buildFeatures {
        compose = true
        // Строка «Версия» на экране настроек: номер сборки называют, когда рассказывают
        // о поломке. Иначе он не доступен из кода вовсе.
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    implementation(project(":data"))

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.material3)
    implementation(libs.compose.ui)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.lifecycle.runtime.compose)
    debugImplementation(libs.compose.ui.tooling)
    implementation(libs.compose.ui.tooling.preview)

    testImplementation(libs.kotlin.test)
    // AGP 9's built-in Kotlin does not run the Kotlin Gradle plugin's automatic test-framework
    // capability substitution that a separately applied `org.jetbrains.kotlin.jvm` (as in :engine)
    // gets for free. Without this, `kotlin.test.Test` resolves to no actual annotation at all —
    // found by actually compiling, not by reading the plan.
    testImplementation(libs.kotlin.test.junit5)
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
    testImplementation(libs.coroutines.test)
}

tasks.withType<Test> {
    useJUnitPlatform()
    // Слитый манифест объявляется входом, а не просто зависимостью. `dependsOn` задаёт
    // порядок и ничего не говорит про актуальность: правка, видная только после слияния,
    // не инвалидировала бы кэш, и тест остался бы зелёным, не запустившись.
    inputs.files(tasks.named("processDebugMainManifest")).withPropertyName("mergedManifest")
    // По той же причине входом объявляются ресурсы: `IconTest` читает `res/` прямо с диска,
    // и без этой строки правка иконки не инвалидирует кэш — задача остаётся UP-TO-DATE,
    // а тест зелёным, не запустившись. Проверено мутацией: без входа обе подмены цвета
    // в монохроме и вынос знака за безопасный круг проходили молча.
    inputs.dir("src/main/res").withPropertyName("resources")
}
