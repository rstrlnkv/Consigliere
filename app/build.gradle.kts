plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
}

import java.nio.file.Files
import org.gradle.process.ExecOutput
import org.gradle.process.ProcessExecutionException

/** Имя версии: редакция приложения, решение человека. Номер сборки считается, не хранится. */
val appVersion = "0.2.0"

/**
 * **The build number is the number of commits in the history — `git rev-list --count HEAD`.**
 * It feeds `versionCode` and the APK's name, and it is how Helm numbers its builds too
 * (`Helm/Scripts/package-app.sh`, outside this tree) — the gate below takes its shape from
 * that script.
 *
 * It used to live in a tracked file the packaging task rewrote in `doLast`, so every
 * `assembleDebug` dirtied the tree — ten of forty-two commits were nothing but that rewrite.
 * A counter the build writes into version control dirties the tree and conflicts with itself
 * across branches; a count of commits is stored nowhere and written by nobody, and the same
 * commit yields the same number twice, which is what reproducible means.
 *
 * Read through `providers.exec` and `providers.environmentVariable` rather than `Runtime.exec`
 * and `System.getenv`, so the configuration cache sees every read — an access around either raw
 * API is invisible to the cache, which would go on serving yesterday's number, or a foreign
 * one, after something that should have changed it. Only standard output is ever read for the
 * value itself; standard error is read only to quote git's own words back inside a refusal.
 *
 * The number only rises while the pushed `main` is never rewritten: a rebase or a force-push
 * changes the set of commits under the same branch name and can send it backwards. Nothing
 * here checks that; it is held by discipline outside this file.
 *
 * **When the history cannot be counted, the build fails — it never substitutes a number.**
 * The gate does not ask only "how many commits" — it asks whose, and refuses each of the
 * following, by name, rather than by a story:
 *  - `GIT_DIR` or `GIT_WORK_TREE` set in the environment, which would steer every git call
 *    below at whatever repository those name instead of this project's own directory — a git
 *    hook that runs Gradle, `git rebase --exec './gradlew test lint'`, or `git bisect run
 *    ./gradlew test` can set either one without a human choosing to, and this project's own
 *    practice needs all three of those. Refused before the first git call is made, since a pin
 *    further down cannot be trusted to make this moot — run `env -u GIT_DIR -u GIT_WORK_TREE
 *    ./gradlew ...` from inside one of them instead of building with either variable inherited.
 *  - `GIT_CONFIG_PARAMETERS` set in the environment — git itself sets this to carry a `-c`
 *    option down to a child process, and it outranks the `GIT_CONFIG_COUNT`/`GIT_CONFIG_KEY_0`/
 *    `GIT_CONFIG_VALUE_0` pins near the count below that force `core.commitGraph=false` against
 *    a stale or forged commit-graph cache — measured, an inherited `GIT_CONFIG_PARAMETERS` wins
 *    over those pinned pairs on the command line and silences exactly the defence this file
 *    claims for them. Refused at the same place and for the same reason as `GIT_DIR`/
 *    `GIT_WORK_TREE` above — run `env -u GIT_CONFIG_PARAMETERS ./gradlew ...` rather than from
 *    inside a `git -c ...` wrapper.
 *  - no repository at all: no `.git` anywhere above this directory, or sources without their
 *    history (a tarball, an archive unpacked without its `.git`). Caught by `git rev-parse
 *    --show-toplevel` itself failing, before this build ever tries to count anything, quoting
 *    git's own standard error (`fatal: not a git repository`) rather than guessing the cause.
 *  - that same `git rev-parse --show-toplevel` printing more than one line for this directory —
 *    trusted only as the single path this check expects, and refused rather than read past the
 *    first line if it ever answers otherwise.
 *  - this tree's own top level, once read, resolving to a different directory than this
 *    project's own root, compared by identity (device and inode, through `Files.isSameFile`)
 *    rather than by spelling — a spelling compare fails open on this same tree reached through
 *    another case of its own path. Every git call below already runs with `GIT_DIR` pinned to
 *    this project's own `.git` (set in the environment of that one process, not this build's
 *    own — the check above already refused a `GIT_DIR` this build itself inherited) and its
 *    working directory pinned to this project's own root, so nothing here ever lets git *walk
 *    up* from some other directory to find a `.git` — which is what actually rules out this tree
 *    sitting nested inside another repository's history (an archive unpacked into a checkout, a
 *    module vendored elsewhere): with no discovery to hijack, nesting has nothing left to change.
 *    The pinning is what closes that case, not this comparison. With `GIT_DIR` pinned and no
 *    `GIT_WORK_TREE` set, git always takes the pinned working directory as the top level too, so
 *    this comparison can only ever fire on one thing: a `core.worktree` inside that `.git`
 *    pointed away from this project's own directory.
 *  - `.git` correctly naming a repository that does not, in turn, know this directory as one of
 *    its own — the shape a `.git` rewritten from a real directory into a gitfile naming some
 *    unrelated, real repository takes. Every other check here passes on that repository's own
 *    history instead of this project's: it has its own valid top level (`repoRoot`, since
 *    `GIT_DIR` is pinned and no `GIT_WORK_TREE` is set), and its own shallow/replace/graft
 *    answers — measured, an otherwise-untouched checkout counted a ten-commit unrelated history
 *    in full, with `git rev-list --count HEAD` the only number that was ever wrong. Caught by
 *    asking that repository itself which directories it considers its own worktrees, through
 *    `git worktree list --porcelain`, rather than trusting the string join that built `gitDir`:
 *    this project's own root must appear, by identity, among the worktrees reported — true of an
 *    ordinary clone (its one worktree is its own root) and of this tree, a linked worktree (its
 *    main checkout's own `git worktree list` names it beside itself), false of a `.git`
 *    redirected at a repository that has never heard of this directory.
 *  - a replacement ref under `refs/replace` (`git replace --graft`) or a populated
 *    `info/grafts` file, either of which gives a commit a shorter parent chain than it really
 *    has and undercounts with no error of its own — measured, a graft on a 10-commit history
 *    read back as `1`. `GIT_NO_REPLACE_OBJECTS` on the count neutralises the first kind but the
 *    gate refuses outright on either being present, since something already needed the real
 *    parent hidden. `GIT_CONFIG_COUNT`/`GIT_CONFIG_KEY_0`/`GIT_CONFIG_VALUE_0` forcing
 *    `core.commitGraph=false` on the count guards the same undercount from a stale or forged
 *    commit-graph cache, which neither check above can see — the environment carries both
 *    instead of a `--no-replace-objects`/`-c` flag on the command line, so the count itself stays
 *    the plain `commandLine("git", "rev-list", "--count", "HEAD")` `AboutFactsTest` reads back to
 *    prove the number still comes from git and not from a literal.
 *  - a shallow clone, where `rev-list --count HEAD` exits `0` but counts only what was
 *    fetched — measured, a `--depth 5` clone answers `5`, and a CI checkout defaults to one too:
 *    `actions/checkout` fetches at `fetch-depth: 1` unless told otherwise, so a workflow needs
 *    `fetch-depth: 0` or a later `git fetch --unshallow` before this task runs. Caught not by
 *    that exit value but by requiring `is-shallow-repository`'s own answer to be exactly
 *    `"false"`; an empty answer (a failed call whose exit code went unchecked) or a pre-2.15 git
 *    echoing the flag back is neither `true` nor `false` and refuses the same way a real shallow
 *    clone does.
 *  - a repository with no commits yet (`git init` over sources, no `HEAD` to count): here, and
 *    only here, is `git rev-list --count HEAD` itself the call that exits non-zero, quoting
 *    git's own standard error the same way the missing-repository case above does.
 *  - anything other than plain digits on that command's standard output — a warning that
 *    reached standard output rather than standard error is refused by name, naming git and the
 *    build number, instead of reaching `.toInt()` unlabelled.
 *  - `git` missing from `PATH` entirely — a Gradle daemon raised outside a terminal, without a
 *    login shell's own `PATH`, cannot start any of the git calls above at all. Left unwrapped,
 *    Gradle's own message for that ("A problem occurred starting process 'command 'git''")
 *    reaches nobody: script evaluation aborts before `android { compileSdk = ... }` ever runs,
 *    and the follow-on error a person actually sees is the unrelated, misleading complaint that
 *    `:app` never set `compileSdk`. Named here instead, against the specific exception a missing
 *    executable throws.
 *
 * The environment-variable, config-override, redirected-`.git`, nested-tree and replace/graft
 * cases, and the shallow clone, would each hand the phone a plausible but wrong `versionCode` if
 * left unchecked — below the build it already runs, or above where this history actually stands
 * — and there is no safe number to put in their place instead of refusing.
 */
val buildNumber: Int = run {
    for (name in listOf("GIT_DIR", "GIT_WORK_TREE")) {
        val env = providers.environmentVariable(name)
        if (env.isPresent) {
            throw GradleException(
                "The build number is `git rev-list --count HEAD`, and $name=\"${env.get()}\" is " +
                    "set in the environment: it would steer every git call below at whatever " +
                    "repository that names instead of this project's own directory. A git hook, " +
                    "`git rebase --exec`, or `git bisect run` can set either one without a human " +
                    "choosing to — run `env -u GIT_DIR -u GIT_WORK_TREE ./gradlew ...` from " +
                    "inside one of those instead. Refusing rather than counting a history nobody " +
                    "chose to ship.",
            )
        }
    }

    val configParameters = providers.environmentVariable("GIT_CONFIG_PARAMETERS")
    if (configParameters.isPresent) {
        throw GradleException(
            "The build number is `git rev-list --count HEAD`, and GIT_CONFIG_PARAMETERS=" +
                "\"${configParameters.get()}\" is set in the environment: git itself uses it to " +
                "carry a `-c` option down to a child process, and it outranks the " +
                "GIT_CONFIG_COUNT/GIT_CONFIG_KEY_0/GIT_CONFIG_VALUE_0 pins below that force " +
                "core.commitGraph=false against a stale or forged commit-graph cache — measured, " +
                "an inherited GIT_CONFIG_PARAMETERS wins over those pinned pairs on the command " +
                "line and silences exactly the defence this file claims for them. Run " +
                "`env -u GIT_CONFIG_PARAMETERS ./gradlew ...` rather than from inside a " +
                "`git -c ...` wrapper. Refusing rather than counting under a config nobody here " +
                "chose.",
        )
    }

    val repoRoot = rootProject.layout.projectDirectory.asFile
    val gitDir = "${repoRoot.path}/.git"

    // Every call below runs with its own working directory and its own `GIT_DIR` pinned to this
    // tree's own root and its own `.git`, so a checkout nested inside another repository cannot
    // have git silently walk up and answer from the ancestor's instead. Pinning through the
    // process environment, rather than a `--git-dir`/`-C` argument, keeps every call's own
    // `commandLine` a plain, literal list of git's own words — which is what lets the final count
    // further down stay exactly `commandLine("git", "rev-list", "--count", "HEAD")`.
    // `isIgnoreExitValue = true` on every one because the exit code is checked by hand, against a
    // refusal that names which git call failed and why it matters.
    fun git(vararg args: String, noReplace: Boolean = false) = providers.exec {
        workingDir(repoRoot)
        environment("GIT_DIR", gitDir)
        // The `--no-replace-objects` flag, carried instead as `GIT_NO_REPLACE_OBJECTS` in the
        // environment (measured equivalent) so it never has to sit inside `commandLine` — the
        // count itself needs that list bare, for `AboutFactsTest` below.
        if (noReplace) environment("GIT_NO_REPLACE_OBJECTS", "1")
        commandLine(listOf("git") + args)
        isIgnoreExitValue = true
    }

    // `git` missing from `PATH` entirely — a Gradle daemon raised outside a terminal, without a
    // login shell's own `PATH` — fails to even start the process, which surfaces from Gradle as
    // `ProcessExecutionException` rather than a non-zero exit. Left uncaught, that exception
    // aborts script evaluation before `android { compileSdk = ... }` ever runs, and the error a
    // person actually sees becomes Gradle's own unrelated, misleading complaint that `:app`
    // never set `compileSdk` — naming the true cause here instead.
    fun exitValueOf(exec: ExecOutput, description: String): Int =
        try {
            exec.result.get().exitValue
        } catch (e: ProcessExecutionException) {
            throw GradleException(
                "The build number is `git rev-list --count HEAD`, and $description could not " +
                    "even be started ($e): is `git` on PATH? Refusing rather than leaving " +
                    "Gradle's own follow-on errors — such as a `compileSdk` this script never " +
                    "reached — to misname the cause.",
            )
        }

    fun runGit(vararg args: String, noReplace: Boolean = false, refusal: (String) -> String): String {
        val exec = git(*args, noReplace = noReplace)
        if (exitValueOf(exec, "`git ${args.joinToString(" ")}`") != 0) {
            throw GradleException(refusal(exec.standardError.asText.get().trim()))
        }
        return exec.standardOutput.asText.get().trim()
    }

    val toplevel = runGit("rev-parse", "--show-toplevel", noReplace = true) { err ->
        "The build number is `git rev-list --count HEAD`, and `git rev-parse --show-toplevel` " +
            "failed for $repoRoot: this is not a readable git checkout — no `.git` anywhere " +
            "above this directory, or sources without their history (a tarball, an archive " +
            "unpacked without it). git said: $err. Refusing rather than shipping a number for " +
            "a tree with no history to count."
    }
    if (toplevel.lines().size > 1) {
        throw GradleException(
            "The build number is `git rev-list --count HEAD`, and `git rev-parse " +
                "--show-toplevel` printed more than one line for $repoRoot. Refusing rather than " +
                "trusting output that is not the single path this check expects.",
        )
    }
    val toplevelFile = File(toplevel)
    val sameTree = toplevelFile.exists() &&
        Files.isSameFile(toplevelFile.toPath(), repoRoot.toPath())
    if (!sameTree) {
        throw GradleException(
            "The build number is `git rev-list --count HEAD`, and git's own top level for " +
                "$repoRoot is \"$toplevel\" — a different directory than this project's own " +
                "root, by device and inode. With GIT_DIR pinned to $gitDir and no GIT_WORK_TREE " +
                "set, the only thing left that can move this answer is a core.worktree inside " +
                "that .git pointed away from this project's own directory, which would count " +
                "that other tree's commits instead of this project's own. Refusing rather than " +
                "shipping a number for the wrong tree.",
        )
    }

    // `gitDir` above is a string join, not a fact about what `.git` actually is. A `.git`
    // rewritten from a real directory into a gitfile naming some unrelated, real repository
    // passes every check on either side of this one: that repository has its own valid top
    // level (`repoRoot`, since `GIT_DIR` is pinned above and no `GIT_WORK_TREE` is set) and its
    // own shallow/replace/graft answers, so `sameTree` above sees `repoRoot` against `repoRoot`
    // and stays quiet — measured, an otherwise-untouched checkout counted a ten-commit unrelated
    // history in full, `git rev-list --count HEAD` the only number that was ever wrong. Asking
    // that repository which directories it considers its own worktrees is what actually tells
    // the two apart: an ordinary clone's one worktree is its own root, and this tree's own main
    // checkout lists it beside itself, while a repository a hostile `.git` merely points at has
    // never heard of this directory at all.
    val worktreeList = runGit("worktree", "list", "--porcelain") { err ->
        "The build number is `git rev-list --count HEAD`, and `git worktree list --porcelain` " +
            "failed for $repoRoot. Refusing rather than counting a history whose own repository " +
            "this could not enumerate. git said: $err"
    }
    val knownWorktrees = worktreeList.lineSequence()
        .filter { it.startsWith("worktree ") }
        .map { File(it.removePrefix("worktree ")) }
        .toList()
    val knowsThisTree = knownWorktrees.any { it.exists() && Files.isSameFile(it.toPath(), repoRoot.toPath()) }
    if (!knowsThisTree) {
        throw GradleException(
            "The build number is `git rev-list --count HEAD`, and none of the worktrees `git " +
                "worktree list` reports for $gitDir is $repoRoot, by device and inode. This is " +
                "the shape a `.git` gitfile rewritten to point at an unrelated, real repository " +
                "takes — every other check here passes on that repository's own history instead " +
                "of this project's. Refusing rather than shipping a count for a repository this " +
                "directory is not actually a worktree of.",
        )
    }

    val replaceRefs = runGit("for-each-ref", "refs/replace") { err ->
        "The build number is `git rev-list --count HEAD`, and `git for-each-ref refs/replace` " +
            "failed for $repoRoot. Refusing rather than counting without knowing whether a " +
            "replacement ref shortens this history. git said: $err"
    }
    if (replaceRefs.isNotBlank()) {
        throw GradleException(
            "The build number is `git rev-list --count HEAD`, and $repoRoot has at least one " +
                "ref under refs/replace (`git replace --graft`), which can give a commit a " +
                "shorter parent chain than it really has. Refusing rather than counting a " +
                "history that may have been shortened this way.",
        )
    }
    // `git rev-parse --git-path info/grafts` — never a manual join of `gitDir` and the literal
    // string "info/grafts" — because git special-cases this exact path and resolves it through
    // `GIT_GRAFT_FILE` too, so a hostile `GIT_GRAFT_FILE` is read back by this same call and
    // refused below rather than silently bypassed by a join that only ever sees the real
    // repository's own path. This is also the *only* check standing against a graft:
    // `GIT_NO_REPLACE_OBJECTS` neutralises `refs/replace` above but not `info/grafts` — measured,
    // a graft that undercounts a 5-commit history to 1 does so identically with and without that
    // variable set. Weakening this block to a warning, or replacing `--git-path` with a path
    // join, drops the one thing between a graft and a silently wrong count.
    val graftsPath = runGit("rev-parse", "--git-path", "info/grafts") { err ->
        "The build number is `git rev-list --count HEAD`, and `git rev-parse --git-path " +
            "info/grafts` failed for $repoRoot. Refusing rather than counting without knowing " +
            "whether a graft shortens this history. git said: $err"
    }
    val graftsFile = File(graftsPath).let { if (it.isAbsolute) it else File(repoRoot, graftsPath) }
    if (graftsFile.exists() && graftsFile.length() > 0) {
        throw GradleException(
            "The build number is `git rev-list --count HEAD`, and $graftsFile exists and is not " +
                "empty. Refusing rather than counting a history a graft may have shortened.",
        )
    }

    val isShallow = runGit("rev-parse", "--is-shallow-repository", noReplace = true) { err ->
        "The build number is `git rev-list --count HEAD`, and `git rev-parse " +
            "--is-shallow-repository` failed for $repoRoot. Refusing rather than shipping a " +
            "number below whatever is already out. git said: $err"
    }
    if (isShallow != "false") {
        throw GradleException(
            "The build number is `git rev-list --count HEAD`, and `git rev-parse " +
                "--is-shallow-repository` did not answer exactly \"false\" for $repoRoot (it " +
                "said \"$isShallow\"). Refusing rather than trusting the count against a history " +
                "this could not confirm is complete — a shallow clone counts only what it " +
                "fetched, measured, a `--depth 5` clone answers `5`. A CI checkout is shallow by " +
                "default too — `actions/checkout` fetches at `fetch-depth: 1` unless told " +
                "otherwise — so set `fetch-depth: 0` there, or run `git fetch --unshallow` " +
                "before this task, rather than reaching this refusal on the first CI run.",
        )
    }

    // The count itself is a dedicated, literal `providers.exec` rather than a call through
    // `runGit`, so its `commandLine` stays exactly the bare words git itself takes — `git`,
    // `rev-list`, `--count`, `HEAD`, nothing else — which is the text `AboutFactsTest` reads
    // this file back for, to prove the number still comes from git and not from a literal. The
    // same neutralising pair `runGit` carries as `noReplace` is set here through the environment
    // too, plus `core.commitGraph=false` the same way, against a stale or forged commit-graph
    // cache neither the `refs/replace` nor the `info/grafts` check above can see.
    val rawCountExec = providers.exec {
        workingDir(repoRoot)
        environment("GIT_DIR", gitDir)
        environment("GIT_NO_REPLACE_OBJECTS", "1")
        environment("GIT_CONFIG_COUNT", "1")
        environment("GIT_CONFIG_KEY_0", "core.commitGraph")
        environment("GIT_CONFIG_VALUE_0", "false")
        commandLine("git", "rev-list", "--count", "HEAD")
        isIgnoreExitValue = true
    }
    if (exitValueOf(rawCountExec, "`git rev-list --count HEAD`") != 0) {
        throw GradleException(
            "The build number is `git rev-list --count HEAD`, and that command failed for " +
                "$repoRoot (${rawCountExec.standardError.asText.get().trim()}): the checkout " +
                "itself already passed `git rev-parse --show-toplevel` above, so the only cause " +
                "left here is a repository with no commits yet (`git init` over sources, with " +
                "no HEAD to count). The build refuses to substitute a number — a versionCode " +
                "below the installed one is refused by the phone, and uninstalling to get past " +
                "it erases the club's archive.",
        )
    }
    val rawCount = rawCountExec.standardOutput.asText.get().trim()
    if (!Regex("^[0-9]+$").matches(rawCount)) {
        throw GradleException(
            "The build number is `git rev-list --count HEAD`, and it printed \"$rawCount\" on " +
                "standard output, not a plain count of digits. Refusing rather than parsing " +
                "that into a versionCode.",
        )
    }
    rawCount.toInt()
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
