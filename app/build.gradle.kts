import java.security.MessageDigest

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
}

import java.nio.file.Files
import java.nio.file.LinkOption
import javax.inject.Inject
import org.gradle.api.configuration.BuildFeatures
import org.gradle.process.ExecOutput
import org.gradle.process.ProcessExecutionException

// CoreModules Updater Android 0.4.1. Pin the source for offline and standalone builds.
val updaterPin = "bed854cc0e6bab4b408be86fc3d79e141af643825a09989b91846da0b034bdcc"
val updaterSource = listOf("AndroidUpdatePolicy.kt", "AndroidApkCache.kt", "InstalledCandidate.kt", "AndroidCandidate.kt").joinToString("") { source ->
    providers.fileContents(layout.projectDirectory.file("src/main/kotlin/io/github/rstrlnkv/updater/$source")).asText.get()
}
require(MessageDigest.getInstance("SHA-256")
    .digest(updaterSource.replace("\r\n", "\n").toByteArray())
    .joinToString("") { "%02x".format(it) } == updaterPin) {
    "The vendored Android update policy does not match the reviewed pin."
}

// CoreModules Changelog Android 0.1.0. Match the reviewed reader even in standalone builds.
val changelogPin = "55ade2ffcbaeade397621bd9f98f06569754390934efdc30bb227c1a4ed75969"
val changelogSource = providers.fileContents(layout.projectDirectory.file("src/main/kotlin/io/github/rstrlnkv/changelog/ChangelogReader.kt")).asText.get()
require(MessageDigest.getInstance("SHA-256")
    .digest(changelogSource.replace("\r\n", "\n").toByteArray())
    .joinToString("") { "%02x".format(it) } == changelogPin) {
    "The vendored changelog reader does not match the reviewed pin."
}

abstract class ReleaseBuildFeatures @Inject constructor(val features: BuildFeatures)

/** Имя версии: редакция приложения, решение человека. Номер сборки считается, не хранится. */
val appVersion = "0.3.0"
require(Regex("""(?:0|[1-9][0-9]*)(?:\.(?:0|[1-9][0-9]*)){2}""").matches(appVersion)) {
    "appVersion must be MAJOR.MINOR.PATCH with no leading zeroes or suffix"
}

/**
 * **The build number is the number of commits in the history — `git rev-list --count HEAD`.**
 * It feeds `versionCode` and the APK filename.
 *
 * It used to live in a tracked file the packaging task rewrote in `doLast`, so every
 * `assembleDebug` dirtied the tree, and the rewrite alone filled commits (history in d8b21bd).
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
 *    below at whatever repository those name instead of this project's own directory — measured
 *    on git 2.54.0, a `pre-commit`/`post-checkout` hook, `git rebase --exec
 *    './gradlew test lint'` and `git bisect run ./gradlew test` do **not** export either one to
 *    what they run, so the practical source is a person's own shell (an earlier `GIT_DIR=... git
 *    ...` or `git -C <dir>` left exported) rather than git itself, and this project's own
 *    practice still needs all three callers named above to work. Refused before the first git
 *    call is made regardless of the source, since a pin further down cannot be trusted to make
 *    this moot — run `env -u GIT_DIR -u GIT_WORK_TREE ./gradlew ...` instead of building with
 *    either variable inherited.
 *  - `GIT_CONFIG_PARAMETERS` set in the environment — git itself sets this to carry a `-c`
 *    option down to a child process, and it outranks the `GIT_CONFIG_COUNT`/`GIT_CONFIG_KEY_0`/
 *    `GIT_CONFIG_VALUE_0` pins near the count below that force `core.commitGraph=false` against
 *    a stale or forged commit-graph cache — measured, an inherited `GIT_CONFIG_PARAMETERS` wins
 *    over those pinned pairs on the command line and silences exactly the defence this file
 *    claims for them. Refused at the same place and for the same reason as `GIT_DIR`/
 *    `GIT_WORK_TREE` above — run `env -u GIT_CONFIG_PARAMETERS ./gradlew ...` rather than from
 *    inside a `git -c ...` wrapper.
 *  - `.git`, at the exact path `GIT_DIR` is pinned to below, existing as a directory but empty —
 *    none of the state (`HEAD`, `refs`, `objects`) a checkout, worktree or submodule ever leaves
 *    it without. No `.git` at all (a tarball, or this tree nested in another repository's own
 *    working tree with none of its own) is caught earlier, by the identification below failing
 *    to even read that path. Caught here by `git rev-parse --show-toplevel` itself failing,
 *    quoting git's own standard error (`fatal: not a git repository`) rather than guessing the
 *    cause.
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
 *    unrelated, ordinary repository takes. Every other check here passes on that repository's
 *    own history instead of this project's: `git rev-parse --show-toplevel` above falls back to
 *    this build's own working directory whenever the repository at `GIT_DIR` sets no
 *    `core.worktree` of its own, and its shallow/replace/graft answers are its own, real ones —
 *    measured, an otherwise-untouched checkout counted a ten-commit unrelated history in full,
 *    with `git rev-list --count HEAD` the only number that was ever wrong. Caught not by asking
 *    `git worktree list --porcelain` — it prints the *main* worktree by stripping a trailing
 *    `/.git` off the common directory, so it prints the git directory itself rather than any
 *    worktree whenever that directory is not itself named `<root>/.git`, which is true of a
 *    submodule and, measured, of `git clone --separate-git-dir` too, and it would refuse both
 *    exactly like the attack it exists to catch — but by reading the gitfile directly. A linked
 *    worktree (this tree, or any `git worktree add`, from an ordinary or a `--bare` clone alike)
 *    is answered by the `gitdir` back-pointer file git writes inside the target directory, naming
 *    this exact `.git`; a submodule is answered by its own `core.worktree`, naming this project's
 *    own root — both measured present. `--separate-git-dir` writes neither, measured against both
 *    `git clone --separate-git-dir` and `git init --separate-git-dir` on an existing tree, so it
 *    is refused like the redirection it cannot be told from. An ordinary repository's git
 *    directory is named literally `.git`, but a name is no fact about contents — a copy of, or a
 *    symlink to, an alien `.git` under another name passes it as easily as a real one — so a
 *    gitfile whose target carries neither is refused either way, not as an accusation of attack
 *    but as a statement that this build cannot clear it. A target naming a `gitdir` back-pointer
 *    or a `core.worktree` elsewhere is refused outright, since it has already named its true
 *    home. A `.git` that is itself a symlink is refused too: it may lead to another history.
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
                    "repository that names instead of this project's own directory. Measured on " +
                    "git 2.54.0, a hook, `git rebase --exec`, or `git bisect run` does not export " +
                    "this itself — the practical source is a person's own shell keeping it " +
                    "exported from an earlier command — run `env -u GIT_DIR -u GIT_WORK_TREE " +
                    "./gradlew ...` instead. Refusing rather than counting a history nobody " +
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

    // The git-directory identification below is pure filesystem reading, with one exception (a
    // `git config --get core.worktree` call against a submodule's own repository), so it runs
    // here, before the first real git call over this project's own repository
    // (`rev-parse --show-toplevel` just below) — in every hostile shape this build could be
    // given, that call already fails first, with git's own "fatal: not a git repository", which
    // left three of the refusals below (an unreadable gitfile, a gitfile with no `gitdir:` line,
    // a target that is not a directory) unreachable no matter what was fed to this build. Read
    // and refused here instead, without ever starting git for a shape that already cannot be one.
    //
    // The question this answers is not "is $gitDir a directory" — `File.isDirectory` follows a
    // symlink transparently, so a `.git` that is itself a symlink to some other repository's
    // real `.git` directory answered `true` and skipped this entire block outright, counting
    // that other repository's history in full instead of refusing anything. `Files.isSymbolicLink`
    // looks at the entry itself and never at what it names, which is what a directory check taken
    // through it cannot be fooled into skipping.
    val gitFile = File(gitDir)
    val gitPath = gitFile.toPath()
    if (Files.isSymbolicLink(gitPath)) {
        throw GradleException(
            "The build number is `git rev-list --count HEAD`, and $gitDir is a symlink " +
                "(to \"${Files.readSymbolicLink(gitPath)}\"), not a real directory or a gitfile " +
                "git itself ever writes there — no ordinary checkout, linked worktree or " +
                "submodule makes `.git` itself a symlink, and following it would count whichever " +
                "repository sits at the far end instead of this project's own. Refusing rather " +
                "than resolving a link this build cannot tell apart from a hostile redirect.",
        )
    }
    if (!Files.isDirectory(gitPath, LinkOption.NOFOLLOW_LINKS)) {
        // Invisible under `org.gradle.configuration-cache=true`: Gradle's own MD5 hashing of
        // $gitDir fails first (measured, `chmod 000 $gitDir`) — reached only without that cache.
        val gitfileText = try {
            gitFile.readText()
        } catch (e: java.io.IOException) {
            throw GradleException(
                "The build number is `git rev-list --count HEAD`, and $gitDir could not be read " +
                    "as either a directory or a gitfile ($e). Refusing rather than counting a " +
                    "history behind a `.git` this build cannot even open.",
            )
        }
        val targetLine = gitfileText.lineSequence().firstOrNull { it.startsWith("gitdir:") }
            ?: throw GradleException(
                "The build number is `git rev-list --count HEAD`, and $gitDir is a file but its " +
                    "first line naming a `gitdir:` is missing — not the shape of a gitfile git " +
                    "itself writes. Refusing rather than counting a history behind a `.git` this " +
                    "build cannot make sense of.",
            )
        val targetRaw = targetLine.removePrefix("gitdir:").trim()
        val target = File(targetRaw).let { if (it.isAbsolute) it else File(repoRoot, targetRaw) }
        if (!target.isDirectory) {
            throw GradleException(
                "The build number is `git rev-list --count HEAD`, and $gitDir points at " +
                    "\"$target\", which is not a directory. Refusing rather than counting a " +
                    "history behind a gitfile this build cannot follow.",
            )
        }

        // The actual question — does the git directory this root reaches name this root as its
        // own worktree? — is answered positively, never by a name chosen for `target`, which
        // whoever writes a hostile gitfile also gets to pick. Not by `git worktree list
        // --porcelain` either: it prints the *main* worktree by stripping a trailing `/.git` off
        // the common directory, so whenever the git directory a root reaches is not itself named
        // `<root>/.git` — true of a submodule (`.git/modules/<name>`) and, measured, of
        // `git clone --separate-git-dir` too — it prints the git directory itself instead of any
        // worktree, and a legitimate tree of either shape then finds no entry naming its own root
        // and would be refused exactly like the attack this check exists to catch.
        //
        // A linked worktree (this tree, or any `git worktree add`, from an ordinary or a
        // `--bare` clone alike) is answered instead by the `gitdir` back-pointer file git itself
        // writes inside `target`, holding the absolute path of the worktree's own gitfile back —
        // forgeable only by someone who can already write inside `target` itself, measured
        // present and correct for a real one. A submodule is answered by its own `core.worktree`,
        // which git does write there, resolved and compared by identity rather than by string —
        // measured `../../../mafia`, relative. Renaming `target`, or reaching it through a
        // symlink, changes nothing about what either file says, since neither test reads its name.
        //
        // `--separate-git-dir`, measured against both a bare `git clone --separate-git-dir=<dir>`
        // and `git init --separate-git-dir=<dir>` over an existing tree on git 2.54.0, writes
        // **neither** a `gitdir` back-pointer nor a `core.worktree`. That is indistinguishable on
        // disk from a `.git` rewritten to redirect at some unrelated, ordinary repository — a
        // name test on `target` (an ordinary repository's own git directory is always literally
        // named `.git`) is not a fact about `target`'s contents and was exactly as easy for a
        // hostile gitfile to satisfy as to avoid: a copy of, or a symlink to, an alien `.git`
        // under any other name walked straight past it. There is no filesystem fact left to ask,
        // so both shapes are refused alike, honestly: the refusal below is not an accusation that
        // this is an attack, only a statement that this build cannot tell the two apart.
        val backPointer = File(target, "gitdir")
        if (backPointer.isFile) {
            val backTarget = File(backPointer.readText().trim())
            val namesThisGitfile = backTarget.exists() && Files.isSameFile(backTarget.toPath(), gitFile.toPath())
            if (!namesThisGitfile) {
                throw GradleException(
                    "The build number is `git rev-list --count HEAD`, and $gitDir is a gitfile " +
                        "pointing at \"$target\", a linked worktree's own private directory whose " +
                        "`gitdir` back-pointer names \"$backTarget\" — a different `.git` than " +
                        "this one. Refusing rather than shipping a count for a worktree directory " +
                        "this root is not actually the owner of.",
                )
            }
        } else {
            val worktreeExec = providers.exec {
                workingDir(repoRoot)
                environment("GIT_DIR", target.path)
                commandLine("git", "config", "--get", "core.worktree")
                isIgnoreExitValue = true
            }
            val configuredWorktree: File? = when (
                val code = exitValueOf(worktreeExec, "`git config --get core.worktree` for $target")
            ) {
                0 -> {
                    val raw = worktreeExec.standardOutput.asText.get().trim()
                    File(raw).let { if (it.isAbsolute) it else File(target, raw) }
                }
                1 -> null // core.worktree simply unset in that repository
                else -> throw GradleException(
                    "The build number is `git rev-list --count HEAD`, and `git config --get " +
                        "core.worktree` failed for $target (exit $code, " +
                        "${worktreeExec.standardError.asText.get().trim()}). Refusing rather " +
                        "than counting a history whose own repository this could not ask.",
                )
            }
            if (configuredWorktree == null) {
                throw GradleException(
                    "The build number is `git rev-list --count HEAD`, and $gitDir is a gitfile " +
                        "pointing at \"$target\", whose own directory carries no `gitdir` " +
                        "back-pointer and whose own repository sets no `core.worktree` either — " +
                        "measured on git 2.54.0, this is exactly the shape a legitimate " +
                        "`--separate-git-dir` checkout takes, and exactly the shape a `.git` " +
                        "rewritten to redirect at an unrelated repository takes too; nothing on " +
                        "disk, not even the name of \"$target\", tells the two apart. Refusing " +
                        "either way rather than trusting one over the other — this is not an " +
                        "accusation that $repoRoot is under attack, only a statement that this " +
                        "build cannot clear it. If this really is a `--separate-git-dir` " +
                        "checkout: clone it normally instead, or fold the git directory back by " +
                        "hand (measured: `rm $gitDir && mv \"$target\" $gitDir`) — not `git " +
                        "init` over \"$target\", which leaves this gitfile untouched.",
                )
            }
            val namedByCoreWorktree =
                configuredWorktree.exists() && Files.isSameFile(configuredWorktree.toPath(), repoRoot.toPath())
            if (!namedByCoreWorktree) {
                throw GradleException(
                    "The build number is `git rev-list --count HEAD`, and $gitDir is a gitfile " +
                        "pointing at \"$target\", whose own `core.worktree` names " +
                        "\"$configuredWorktree\" — a different directory than this project's own " +
                        "root. Refusing rather than shipping a count for a repository this " +
                        "directory is not actually the worktree of.",
                )
            }
            // `namedByCoreWorktree` true — a submodule whose own `core.worktree` resolves, by
            // device and inode, to this project's own root. Accepted.
        }
    }

    val toplevel = runGit("rev-parse", "--show-toplevel", noReplace = true) { err ->
        "The build number is `git rev-list --count HEAD`, and `git rev-parse --show-toplevel` " +
            "failed for $repoRoot with GIT_DIR pinned to $gitDir: that directory exists but " +
            "holds no working repository — empty, or otherwise missing state (`HEAD`, `refs`, " +
            "`objects`) a real checkout always leaves there; a missing `.git` altogether is " +
            "caught earlier still, by the identification above failing to even read $gitDir. " +
            "git said: $err. Refusing rather than shipping a number for a tree with no history " +
            "of its own to count."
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

    // `sameTree` alone would miss a `.git` rewritten into a gitfile that redirects to an
    // unrelated, ordinary repository setting no `core.worktree` of its own: with `GIT_DIR` pinned
    // and no `GIT_WORK_TREE` set, git falls back to the *current working directory* as the top
    // level in that case, `sameTree` sees `repoRoot` against `repoRoot` and stays quiet, and every
    // other check on that repository's own history (shallow, replace, graft) passes too, since it
    // is a perfectly real repository, just not this project's — measured, an otherwise-untouched
    // checkout counted a ten-commit unrelated history in full, `git rev-list --count HEAD` the
    // only number that was ever wrong. That shape is exactly what the git-directory
    // identification above already refused, before this call even ran.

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

// Distribution is independent of the Android build type. Topic branches
// and detached checkouts stay on DEV. Release admission checks the branch.
val distributionBranch = providers.exec {
    workingDir(rootProject.layout.projectDirectory)
    commandLine("git", "rev-parse", "--abbrev-ref", "HEAD")
}.standardOutput.asText.get().trim()
val distributionChannel = when (distributionBranch) {
    "stable" -> "STABLE"
    "beta" -> "BETA"
    else -> "DEV"
}

// The operator passes the current reservation for a distribution build.
// Run the ordinary Git checks even then. The publisher independently checks
// the reservation against the signed APK and live register before admission.
// ANDROID_BUILD_RESERVATION_V2
// This is an untrusted packaging projection. The issuer verifies the installed ID against the ledger.
var distributionIdentifier = ""
val packageBuildNumber = providers.environmentVariable("ANDROID_BUILD_RESERVATION").orNull?.let { record ->
    val parts = record.split(':')
    val source = providers.exec {
        workingDir(rootProject.layout.projectDirectory)
        commandLine("git", "rev-parse", "HEAD")
    }.standardOutput.asText.get().trim()
    require(distributionBranch == distributionChannel.lowercase() && Regex("[a-f0-9]{40}").matches(source))
    require(parts.size == 8 && parts.take(5) ==
        listOf("me.strlnkv.mafia", distributionChannel, appVersion, source, buildNumber.toString())) {
        "The reservation does not match this checkout."
    }
    require(Regex("bid1-[1-9][0-9]*-[A-Za-z0-9._-]+").matches(parts[5]) && parts[5].length <= 100)
    val code = parts[6].toIntOrNull()
    require(code != null && parts[6] == code.toString() && code in buildNumber..2_100_000_000) {
        "The reserved Android build number is invalid or below the Git count."
    }
    val suffix = if (distributionChannel == "STABLE") "" else "[a-z]+"
    require(Regex("(?:0|[1-9][0-9]*)(?:[0-9]{2}|M[1-9][0-9]{2,})[A-Z]+$code$suffix").matches(parts[7])) {
        "The build identifier must contain the reserved number and the correct channel suffix."
    }
    distributionIdentifier = parts[7]
    code
} ?: buildNumber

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
        // A distribution reservation can raise the Git floor. The release base stays explicit.
        versionCode = packageBuildNumber
        versionName = appVersion
        buildConfigField("String", "BUILD_IDENTIFIER", "\"$distributionIdentifier\"")
        manifestPlaceholders["distributionIdentifier"] = distributionIdentifier
        buildConfigField("String", "CHANNEL", "\"$distributionChannel\"")
        manifestPlaceholders["distributionChannel"] = distributionChannel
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

    val keystoreVariable = "CONSIGLIERE_RELEASE_KEYSTORE"
    val storePasswordVariable = "CONSIGLIERE_RELEASE_STORE_PASSWORD"
    val aliasVariable = "CONSIGLIERE_RELEASE_KEY_ALIAS"
    val keyPasswordVariable = "CONSIGLIERE_RELEASE_KEY_PASSWORD"
    val releaseVariables = listOf(keystoreVariable, storePasswordVariable, aliasVariable, keyPasswordVariable)

    // AGP takes signing credentials as DSL values. Do not read them into a cached configuration.
    val configurationCache = objects.newInstance<ReleaseBuildFeatures>().features.configurationCache.active.get()
    val injectedSigning = listOf(
        "store.file", "store.password", "store.type", "key.alias", "key.password",
    ).any { providers.gradleProperty("android.injected.signing.$it").isPresent }
    if (configurationCache && injectedSigning) {
        throw GradleException("Release signing requires Consigliere environment variables and --no-configuration-cache.")
    }
    val releaseInputs = if (configurationCache || injectedSigning) {
        emptyMap()
    } else {
        releaseVariables.associateWith { providers.environmentVariable(it).orNull.orEmpty() }
    }
    val missingReleaseInputs = releaseVariables.filter { releaseInputs[it].isNullOrBlank() }
    val releaseKeystore = releaseInputs[keystoreVariable]
        ?.takeIf { missingReleaseInputs.isEmpty() }
        ?.let(::File)
        ?.takeIf { it.isAbsolute }
        ?.let { runCatching { it.canonicalFile }.getOrNull() }
    val releaseSigningError = when {
        configurationCache -> "Release signing requires --no-configuration-cache."
        injectedSigning -> "Release signing requires Consigliere environment variables."
        missingReleaseInputs.isNotEmpty() -> "Missing release signing inputs: ${missingReleaseInputs.joinToString()}."
        releaseKeystore == null || !releaseKeystore.isFile || !releaseKeystore.canRead() ->
            "$keystoreVariable must name an absolute path to a readable keystore."
        generateSequence(releaseKeystore.parentFile) { it.parentFile }.any { File(it, ".git").exists() } ->
            "$keystoreVariable must be outside Git worktrees."
        releaseKeystore.name.equals("debug.keystore", ignoreCase = true) ||
            releaseKeystore == signingConfigs.getByName("debug").storeFile?.canonicalFile ->
            "$keystoreVariable must point to a dedicated release keystore."
        else -> null
    }
    val ownerReleaseSigning = if (releaseSigningError == null) {
        signingConfigs.create("release") {
            storeFile = releaseKeystore
            storePassword = releaseInputs.getValue(storePasswordVariable)
            keyAlias = releaseInputs.getValue(aliasVariable)
            keyPassword = releaseInputs.getValue(keyPasswordVariable)
        }
    } else {
        null
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = ownerReleaseSigning
        }
    }

    val requireReleaseSigning = tasks.register("requireReleaseSigning") {
        doLast {
            releaseSigningError?.let { throw GradleException(it) }
        }
    }
    // Check the producers too, so direct packaging tasks cannot bypass the release entry points.
    val releaseArtifactTasks = setOf(
        "assembleRelease", "bundleRelease", "validateSigningRelease",
        "packageRelease", "packageReleaseBundle", "signReleaseBundle", "collectReleaseApk",
    )
    tasks.configureEach {
        if (name in releaseArtifactTasks) {
            dependsOn(requireReleaseSigning)
        }
        if (name == "collectReleaseApk") {
            dependsOn("packageRelease")
        }
    }

    lint {
        // StringFormatCount is a Warning by default — it reaches the lint report but does not
        // fail `./gradlew test lint`, which is how a five-locale-key arity mismatch would
        // have gone unnoticed by the one check that sees both `values/` and `values-ru/` at
        // once. Raised to an error here, the same mismatch stops the build; the five
        // deliberate one-sided templates keep their own `tools:ignore="StringFormatCount"`
        // and are unaffected.
        error += "StringFormatCount"
    }
}

// Localized raw resources follow Android's own language selection, including per-app overrides.
abstract class ChangelogResources : DefaultTask() {
    @get:InputFile @get:PathSensitive(PathSensitivity.NONE) abstract val english: RegularFileProperty
    @get:InputFile @get:PathSensitive(PathSensitivity.NONE) abstract val russian: RegularFileProperty
    @get:OutputDirectory abstract val outDir: DirectoryProperty

    @TaskAction fun generate() {
        english.get().asFile.copyTo(outDir.file("raw/changelog.md").get().asFile, overwrite = true)
        russian.get().asFile.copyTo(outDir.file("raw-ru/changelog.md").get().asFile, overwrite = true)
    }
}

androidComponents {
    onVariants { variant ->
        val copy = tasks.register<ChangelogResources>("copyChangelog${variant.name.replaceFirstChar(Char::uppercase)}") {
            english.set(rootProject.layout.projectDirectory.file("CHANGELOG.md"))
            russian.set(rootProject.layout.projectDirectory.file("CHANGELOG.ru.md"))
        }
        variant.sources.res?.addGeneratedSourceDirectory(copy, ChangelogResources::outDir)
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
    // No compose ui-tooling: it declares an exported PreviewActivity with no permission and no
    // filter, which any installed app could use to invoke a composable inside this process, and
    // the app has no previews (`command grep -rn '@Preview' app/src` finds nothing).

    testImplementation(libs.kotlin.test)
    // AGP 9's built-in Kotlin does not run the Kotlin Gradle plugin's automatic test-framework
    // capability substitution that a separately applied `org.jetbrains.kotlin.jvm` (as in :engine)
    // gets for free. Without this, `kotlin.test.Test` resolves to no actual annotation at all —
    // found by actually compiling, not by reading the plan.
    testImplementation(libs.kotlin.test.junit5)
    testImplementation(libs.json)
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
    testImplementation(libs.coroutines.test)
}

tasks.withType<Test> {
    inputs.files(rootProject.files("CHANGELOG.md", "CHANGELOG.ru.md")).withPathSensitivity(PathSensitivity.RELATIVE)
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
    // The build files are inputs because the source checks read them off disk
    // (`CommentScannerTreeTest`, `AboutFactsTest`, `PackagingCacheTest`, `MenuGlyphTest`, which also reads
    // `gradle/libs.versions.toml`): an edit
    // to one would otherwise leave this task UP-TO-DATE and those checks green without having run.
    // `app/build-number.txt` is declared here on purpose while it does not exist:
    // `AboutFactsTest` asserts its absence, and without this line the file's appearance would
    // not move the key, leaving that assertion UP-TO-DATE and green over a file it never saw.
    inputs.files(
        rootProject.layout.projectDirectory.files(
            "engine/build.gradle.kts", "app/build.gradle.kts", "data/build.gradle.kts",
            "app/build-number.txt", "gradle/libs.versions.toml",
        ),
    ).withPropertyName("buildFiles")
    // The source manifests are read straight off disk by `IconTest`, `ManifestTest`,
    // `AppIdentityTest`, `OrphanStringTest` and `GreppableSourceTest`; only the merged manifest
    // above was declared, so an edit to a source manifest would have left this task UP-TO-DATE.
    inputs.files(
        "src/main/AndroidManifest.xml",
        "src/debug/AndroidManifest.xml",
        rootProject.layout.projectDirectory.file("data/src/main/AndroidManifest.xml"),
    ).withPropertyName("sourceManifests")
    // :engine's and :data's tests are not on :app's classpath, and `CommentScannerTreeTest` and
    // `GreppableSourceTest` read them off disk — without these two lines, an edit to an engine
    // test invalidates nothing here.
    inputs.dir(rootProject.layout.projectDirectory.dir("engine/src/test")).withPropertyName("engineTestSources")
    inputs.dir(rootProject.layout.projectDirectory.dir("data/src/test")).withPropertyName("dataTestSources")
    // `LiteralLanguageTest` reads both lower modules' own sources off disk
    // — the same gap the two lines above already closed for their test sources.
    inputs.dir(rootProject.layout.projectDirectory.dir("engine/src/main/kotlin")).withPropertyName("engineMainSources")
    inputs.dir(rootProject.layout.projectDirectory.dir("data/src/main/kotlin")).withPropertyName("dataMainSources")
    // `EveryMoveGoesThroughMoveTest` and its neighbours (`AppSourceTree`) read `:app`'s own
    // sources straight off disk, not through the compiled classpath — the same gap the
    // manifest and res/ lines above already closed for what those checks read.
    inputs.dir("src/main/kotlin").withPropertyName("appMainKotlinSources")
    inputs.dir("src/debug/kotlin").withPropertyName("appDebugKotlinSources")
    // `CommentScannerTreeTest` and `GreppableSourceTest` read `:app`'s own test sources straight
    // off disk too (`AppSourceTree.projectFiles()`) — an edit to a test's own
    // comment or KDoc does not change the compiled bytecode, so without this line the task
    // stayed UP-TO-DATE and green without having read the edit at all.
    inputs.dir("src/test/kotlin").withPropertyName("appTestKotlinSources")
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
    // `appVersion` and `packageBuildNumber` are script-level `val`s, and reading either one from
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
    val fileName = "consigliere-$appVersion-$packageBuildNumber-$variant.apk"
    val apkPattern = if (variant == "release") "app-release.apk" else "*.apk"
    val collect = tasks.register<Copy>("collect${variantCapitalized}Apk") {
        description = "Copies the built $variant APK into builds/, named so its version and build are readable off the file name."
        from(sourceDir) { include(apkPattern) }
        into(targetDir)
        rename { fileName }
        includeEmptyDirs = false
    }
    tasks.matching { it.name == "assemble$variantCapitalized" }
        .configureEach { finalizedBy(collect) }
}
