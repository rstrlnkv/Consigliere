plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
}

/** Имя версии: редакция приложения, решение человека. Номер сборки считается, не хранится. */
val appVersion = "0.2.0"

/**
 * **The build number is the number of commits in the history — `git rev-list --count HEAD`.**
 * It feeds `versionCode` and the APK's name, and it is how Helm numbers its builds too.
 *
 * It used to live in a tracked file the packaging task rewrote in `doLast`, so every
 * `assembleDebug` dirtied the tree — ten of forty-two commits were nothing but that rewrite.
 * A counter the build writes into version control dirties the tree and conflicts with itself
 * across branches; a count of commits is stored nowhere and written by nobody, and the same
 * commit yields the same number twice, which is what reproducible means.
 *
 * Read through `providers.exec` rather than `Runtime.exec`, so the configuration cache sees
 * the read — a process started around that API is invisible to the cache, which would go on
 * serving yesterday's number after a commit that should have moved it.
 *
 * The number only rises while the pushed `main` is never rewritten: a rebase or a force-push
 * changes the set of commits under the same branch name and can send it backwards. Nothing
 * here checks that; it is held by discipline outside this file.
 *
 * **When the history cannot be counted, the build fails — it never substitutes a number.**
 * Two ways to fail to count, and both are caught: no repository at all, which exits non-zero,
 * and a shallow clone, which exits zero with a count of only the commits it fetched —
 * measured, a `--depth 5` clone answers `5`. Either would hand the phone a `versionCode` below
 * the build it already runs, and there is no safe number to put in its place.
 */
val shallowExec = providers.exec {
    commandLine("git", "rev-parse", "--is-shallow-repository")
    isIgnoreExitValue = true
}
val buildNumberExec = providers.exec {
    commandLine("git", "rev-list", "--count", "HEAD")
    isIgnoreExitValue = true
}
val buildNumber: Int = run {
    val countExit = buildNumberExec.result.get().exitValue
    if (countExit != 0) {
        throw GradleException(
            "The build number is `git rev-list --count HEAD`, and that command exited with " +
                "$countExit: this is not a readable git checkout (no .git, or sources without " +
                "their history). The build refuses to substitute a number — a versionCode below " +
                "the installed one is refused by the phone, and uninstalling to get past it " +
                "erases the club's archive.",
        )
    }
    if (shallowExec.standardOutput.asText.get().trim() == "true") {
        throw GradleException(
            "The build number is `git rev-list --count HEAD`, and this is a shallow clone: it " +
                "counts only the commits it fetched, so the number would come out too small " +
                "with no error at all. Fetch the full history (`git fetch --unshallow`) and " +
                "build again.",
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

    lint {
        // StringFormatCount is a Warning by default — it reaches the lint report but does not
        // fail `./gradlew test lint`, which is how a five-locale-key arity mismatch (Task 19,
        // Stage 3, part C, tester's finding 4) would have gone unnoticed by the one check that
        // sees both `values/` and `values-ru/` at once. Raised to an error here, the same
        // mismatch stops the build; the five deliberate one-sided templates keep their own
        // `tools:ignore="StringFormatCount"` and are unaffected.
        error += "StringFormatCount"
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
    // The debug source set's own resources are an input for the same reason: guards that walk
    // every resource pack (ResourceQuoteTest, LocaleParityTest, UntranslatedStringTest) now read
    // this directory too, and without this line an edit inside it would leave the task UP-TO-DATE.
    inputs.dir("src/debug/res").withPropertyName("debugResources")
    // The four standing documents are an input, since DocAddressTest reads them off disk.
    // `dependsOn` would set an order and say nothing about freshness: an edit to CLAUDE.md would
    // not invalidate the cache, and DocAddressTest would stay green without having run.
    // `app/build.gradle.kts` and `data/build.gradle.kts` are input files here for the same
    // reason: the documents cite a line of the first eleven times and of the second once
    // (DocLineTest), and neither was declared, so a line moving in either would have left this
    // task UP-TO-DATE at the exact moment the target it is checked against moved.
    // `app/build-number.txt` is declared here on purpose while it does not exist:
    // `AboutFactsTest` asserts its absence, and without this line the file's appearance would
    // not move the key, leaving that assertion UP-TO-DATE and green over a file it never saw.
    inputs.files(
        rootProject.layout.projectDirectory.files(
            "CLAUDE.md", "ARCHITECTURE.md", "README.md", "MOTION_SPEC.md",
            "settings.gradle.kts", "engine/build.gradle.kts", ".gitignore",
            "app/build.gradle.kts", "data/build.gradle.kts", "app/build-number.txt",
        ),
    ).withPropertyName("standingDocuments")
    // :engine's and :data's tests are not on :app's classpath, and the documents name their
    // files by path — without these two lines, moving an engine test invalidates nothing here.
    inputs.dir(rootProject.layout.projectDirectory.dir("engine/src/test")).withPropertyName("engineTestSources")
    inputs.dir(rootProject.layout.projectDirectory.dir("data/src/test")).withPropertyName("dataTestSources")
    // `LiteralLanguageTest` reads both lower modules' own sources off disk (Task 19, Stage 5,
    // part B) — the same gap the two lines above already closed for their test sources.
    inputs.dir(rootProject.layout.projectDirectory.dir("engine/src/main/kotlin")).withPropertyName("engineMainSources")
    inputs.dir(rootProject.layout.projectDirectory.dir("data/src/main/kotlin")).withPropertyName("dataMainSources")
    // `EveryMoveGoesThroughMoveTest` and its neighbours (`AppSourceTree`) read `:app`'s own
    // sources straight off disk, not through the compiled classpath — the same gap the
    // manifest and res/ lines above already closed for what those checks read.
    inputs.dir("src/main/kotlin").withPropertyName("appMainKotlinSources")
    inputs.dir("src/debug/kotlin").withPropertyName("appDebugKotlinSources")
    // `DocAddressTest` and `DocLineTest` read `:app`'s own test sources straight off disk too
    // (`AppSourceTree.projectFiles()`, the member-declaration scan) — an edit to a test's own
    // comment or KDoc does not change the compiled bytecode, so without this line the task
    // stayed UP-TO-DATE and green without having read the edit at all.
    inputs.dir("src/test/kotlin").withPropertyName("appTestKotlinSources")
    // `SectionPointerTest` reads every heading number under `docs/` (`AppSourceTree.docsFiles()`)
    // to check a `§` pointer against — without this line, renumbering or renaming a heading
    // there would leave this task UP-TO-DATE and the guard would not have run.
    inputs.dir(rootProject.layout.projectDirectory.dir("docs")).withPropertyName("specDocuments")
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
    // Every value the task configuration below reads is resolved to a plain, serializable
    // local here, before `tasks.register` — `variant` was already a lambda parameter, but
    // `appVersion` and `buildNumber` are script-level `val`s, and reading either one from
    // the renaming closure made that closure capture the whole build-script instance
    // (`this$0` on the closure's generated class) to reach them, which the configuration
    // cache refuses to serialize ("cannot serialize Gradle script object references").
    // Capturing `fileName` — a `String` computed once, right here — instead of the script
    // keeps the closure's own state to types the cache already knows how to store.
    val variantCapitalized = variant.replaceFirstChar(Char::uppercase)
    val sourceDir = layout.buildDirectory.dir("outputs/apk/$variant")
    val targetDir = rootProject.layout.projectDirectory.dir("builds")
    // The file name is assembled here rather than taken from AGP: AGP's own name is the
    // same for every build of a variant (`app-release.apk`), so two versions could not
    // sit side by side in `builds/`.
    val fileName = "consigliere-$appVersion-$buildNumber-$variant.apk"
    val collect = tasks.register<Copy>("collect${variantCapitalized}Apk") {
        description = "Copies the built $variant APK into builds/, named so its version and build are readable off the file name."
        from(sourceDir) { include("*.apk") }
        into(targetDir)
        rename { fileName }
        includeEmptyDirs = false
    }
    tasks.matching { it.name == "assemble$variantCapitalized" }
        .configureEach { finalizedBy(collect) }
}
