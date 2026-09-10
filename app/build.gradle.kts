plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
}

/**
 * Номер сборки — **счётчик собранных APK**, а не число, которое правят руками.
 *
 * Решение владельца: «он должен быть равен количеству сборок полных apk файлов». Пока
 * номер был константой, его забывали трогать — сорок шесть коммитов уехали на телефон
 * под одной единицей, и отличить свежую сборку от вчерашней было нечем ни в системе,
 * ни в «О приложении».
 *
 * Файл лежит в репозитории намеренно: это журнал, а не мусор. Его изменение в diff —
 * запись «отсюда ушёл ещё один apk», и она полезна ровно тем, чем полезен сам номер.
 *
 * **Счёт начинается с трёх, и прежние сборки в него не входят.** Их было заметно больше,
 * но сколько именно — восстановить нечем: до этой правки никто не считал. Придумать число
 * значило бы соврать в единственном месте приложения, которое существует ради точности.
 */
/** Имя версии: редакция приложения, решение человека. Номер сборки счётчик ведёт сам. */
val appVersion = "0.2.0"

val buildNumberFile = file("build-number.txt")
val buildNumber = buildNumberFile.takeIf { it.isFile }
    ?.readText()?.trim()?.toIntOrNull()
    ?: 1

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
        //
        // Номер сборки счётчик ведёт сам ([buildNumber]); имя версии остаётся ручным —
        // редакция это решение, а не следствие сборки.
        versionCode = buildNumber
        versionName = appVersion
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
            // Подпись отладочная — релиз здесь собирают не ради магазина, а ради замеров:
            // в отладочной сборке Compose держит проверки и не оптимизирует, и мерить
            // по ней частоту кадров значит мерить не приложение, а отладку.
            signingConfig = signingConfigs.getByName("debug")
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
    // debugImplementation(libs.compose.ui.tooling)   ← removed: it declares an exported
    // PreviewActivity with no permission and no filter, reachable in the shipped debug APK
    // by any installed app naming a composable to invoke inside this process. Nothing in
    // app/src/main uses previews (`command grep -rn '@Preview' app/src/main` finds nothing),
    // so the tooling was a door with no room behind it.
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
    // The four standing documents are an input, since DocAddressTest reads them off disk.
    // `dependsOn` would set an order and say nothing about freshness: an edit to CLAUDE.md would
    // not invalidate the cache, and DocAddressTest would stay green without having run.
    inputs.files(
        rootProject.layout.projectDirectory.files(
            "CLAUDE.md", "ARCHITECTURE.md", "README.md", "MOTION_SPEC.md",
            "settings.gradle.kts", "engine/build.gradle.kts", ".gitignore",
        ),
    ).withPropertyName("standingDocuments")
    // :engine's and :data's tests are not on :app's classpath, and the documents name their
    // files by path — without these two lines, moving an engine test invalidates nothing here.
    inputs.dir(rootProject.layout.projectDirectory.dir("engine/src/test")).withPropertyName("engineTestSources")
    inputs.dir(rootProject.layout.projectDirectory.dir("data/src/test")).withPropertyName("dataTestSources")
}

/**
 * Увеличить счётчик — **после того, как apk действительно собран**.
 *
 * Счёт висит на `doLast` самой упаковки, а не на `finalizedBy`: задача, признанная
 * `UP-TO-DATE`, `doLast` не выполняет, и повторная сборка без единой правки номер
 * не тратит. Иначе счётчик считал бы не apk, а запуски gradle.
 *
 * Записанное число — номер **следующей** сборки: нынешняя уже ушла в манифест на этапе
 * конфигурации, когда файл ещё держал её собственный номер.
 */
tasks.matching { it.name == "packageDebug" || it.name == "packageRelease" }.configureEach {
    doLast {
        buildNumberFile.writeText("${buildNumber + 1}\n")
    }
}

/**
 * Собранный apk кладётся в `builds/` в корне проекта, именем
 * `consigliere-<версия>-<сборка>-<вариант>.apk`.
 *
 * Затем, что apk отдают руками: ставят на телефон, отправляют посмотреть, держат рядом
 * предыдущий. `app/build/outputs/apk/<вариант>/app-<вариант>.apk` для этого не годится
 * дважды — путь надо помнить, а имя одинаково у всех сборок, и две версии рядом уже
 * не положить.
 *
 * Документация обещала эту папку с самого начала, а задачи не было: apk копировали
 * руками и с руками же придуманным именем. Найдено сверкой документов с кодом.
 *
 * Папка не едет в историю (`.gitignore`): десять мегабайт на сборку.
 */
listOf("debug", "release").forEach { variant ->
    val collect = tasks.register<Copy>("collect${variant.replaceFirstChar(Char::uppercase)}Apk") {
        description = "Кладёт собранный $variant-apk в builds/ именем, по которому видно версию и сборку."
        from(layout.buildDirectory.dir("outputs/apk/$variant")) { include("*.apk") }
        into(rootProject.layout.projectDirectory.dir("builds"))
        // Имя файла собирается здесь, а не берётся у AGP: у него оно одинаково для всех
        // сборок варианта (`app-release.apk`), и две версии рядом уже не положить.
        rename { "consigliere-$appVersion-$buildNumber-$variant.apk" }
        includeEmptyDirs = false
    }
    tasks.matching { it.name == "assemble${variant.replaceFirstChar(Char::uppercase)}" }
        .configureEach { finalizedBy(collect) }
}
