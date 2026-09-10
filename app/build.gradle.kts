plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
}

/** Имя версии: редакция приложения, решение человека. Номер сборки считается, не хранится. */
val appVersion = "0.2.0"

/**
 * Номер сборки — **число коммитов в истории**, посчитанное заново на каждой сборке, той же
 * командой Helm использует для собственного номера (`Helm/Scripts/package-app.sh:70`): владелец
 * решил, что там, где два проекта решают одну задачу по-разному, способ Helm — умолчание, и это
 * первое применение этого правила.
 *
 * Раньше число хранил `app/build-number.txt`, который упаковка переписывала в `doLast`, и каждая
 * `assembleDebug` пачкала дерево — десять из последних сорока двух коммитов были только этой
 * перезаписью. Счётчик, который пишет в контроль версий сама сборка, — известный антипаттерн:
 * он пачкает дерево и конфликтует сам с собой между ветками. Число коммитов не хранится нигде и
 * не пишется никем — тот же код (тот же коммит) даёт то же число дважды, что и есть
 * воспроизводимость.
 *
 * `providers.exec` вместо `Runtime.exec`, чтобы чтение оставалось видимым кэшу конфигурации —
 * запуск процесса в обход этого API для кэша не существует, и он продолжит отдавать вчерашнее
 * число после правки, которая должна была его сдвинуть.
 *
 * Число растёт монотонно только пока запушенный `main` не переписывают: перебазирование или
 * принудительный пуш меняет множество коммитов под тем же именем ветки, и число может пойти
 * назад — это не проверяется здесь и держится дисциплиной вне этого файла.
 *
 * **Если историю посчитать нельзя — нет `.git`, мелкая (shallow) копия, исходники без истории —
 * сборка обязана упасть, а не подставить единицу.** Единица, предложенная телефону, на котором
 * уже стоит сборка с большим `versionCode`, либо будет отвергнута, либо — хуже — принята и
 * перепутана с чужой сборкой; безопасной подстановки для этого числа нет.
 */
val buildNumberExec = providers.exec {
    commandLine("git", "rev-list", "--count", "HEAD")
    isIgnoreExitValue = true
}
val buildNumber = buildNumberExec.result.get().exitValue.let { exitValue ->
    if (exitValue != 0) {
        throw GradleException(
            "Номер сборки берётся из `git rev-list --count HEAD`, и команда завершилась " +
                "с кодом $exitValue. Это дерево — не читаемая git-копия (нет `.git`, мелкая " +
                "(shallow) копия или архив без истории). Подставить сюда 1 нельзя: телефон, на " +
                "котором уже стоит сборка с бОльшим versionCode, либо откажется ставить эту, " +
                "либо примет её и перепутает со старой.",
        )
    }
    buildNumberExec.standardOutput.asText.get().trim().toInt()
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
