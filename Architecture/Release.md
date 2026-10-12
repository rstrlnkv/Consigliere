# Release

## The version and the build number

The version name is a person's decision and the build number is derived, not stored.
`val appVersion` sits at `app/build.gradle.kts:12`. The build number is
`git rev-list --count HEAD`, read through a dedicated `providers.exec` at configuration
time (`app/build.gradle.kts:479-488`). `app/build.gradle.kts:144-509` refuses every state of
the checkout in which that count would be a plausible but wrong number — each is named,
with its reason, in the doc comment of `buildNumber` (`app/build.gradle.kts:14-143`) — a
`.git` that is itself a symlink included — and
throws a `GradleException` naming the git call rather than falling back to `1`, because a
`versionCode` of `1` is either refused by a phone already holding a higher one or, worse,
accepted and mistaken for an old build. The scheme is Helm's own, applied here as the
first case of the owner's rule that where two projects solve one problem differently,
Helm's way is the default (`Helm/Scripts/package-app.sh:70` — outside this
tree). The number is monotonic only while the commits under the pushed `main` are never
rewritten; nothing in this build detects a rebase or a force-push, so that has to hold by
discipline. A rewrite can drop the number below what a phone already has installed, and
Android refuses a `versionCode` lower than the installed one, so the repair would be
uninstalling over the club's own archive. A number kept in a tracked file the build
rewrites dirties the tree on every build, which is the anti-pattern the commit count
replaces.

## Where a built APK lands

The assembled APK is copied into `builds/` at the project root under the name
`consigliere-<version>-<build>-<variant>.apk` — `app/build.gradle.kts:697` registers the
copy task, `:701` names the file, and `:704-705` binds it to `assemble*`. The directory is
ignored by git (`.gitignore:12`), because a build's APK is large enough that the history
should not carry one. The version and the build are readable off the name, while the path
under `app/build/outputs/apk/` is the same for every build of a variant and says neither.

## Which device an install reaches

Gradle's install tasks act on every device currently attached: with several plugged in
and no `ANDROID_SERIAL` in the environment, one `installDebug` reaches all of them at
once. The variable is Gradle's own and not a project setting —
`command grep -c ANDROID_SERIAL app/build.gradle.kts` prints `0`. A foreign branch has
landed on the owner's personal phone that way. The variant matters as much as the
device: the app he actually uses there is the debug one, and a release build put over it
replaces that app, whose data directory holds the club archive.

## Tags and the first release

The repository carries no git tags at all (`git tag | wc -l` prints `0`), so `val
appVersion` in `app/build.gradle.kts` is the only release number written down; the build
number is not written down anywhere, being counted afresh from `HEAD` at every
configuration. What a tag would look like is not decided here. A first release invents a scheme rather
than following one, and inventing it is the owner's decision and not a role's, so it is
agreed with him before the first release, by the order in
`CLAUDE.md § Shipping — what a person does, not a role`; the tag's shape, once decided, is
written in `ARCHITECTURE.md § Tags and the first release`.

## Signing

The release variant's `signingConfig` is `signingConfigs.getByName("debug")`
(`app/build.gradle.kts:554`) — there is no keystore in the tree and none in the history
(`find . -iname '*.jks' -o -iname '*.keystore' -o -iname 'keystore*'` excluding
`build/` and `.claude/`, and `git log --all --name-only` filtered on `.jks`/`.keystore`,
are both silent), so nothing secret has ever been committed. What the silence does not
establish is that no secret exists under another name. The app's identity is today the
machine's own `~/.android/debug.keystore`, a file that lives outside the repository and
outside its history, so any future update depends on it. Whether to make a release key
or keep the debug identity is the owner's decision.

## A commit that records a refusal

A commit whose message records the owner's decision is a record of a refusal. Reverting it
reinstates the code that was refused, with every defect it had; a decision that has changed
is new code written, not old code revived.

## Licences

There is no `LICENSE` file in the tree. The two font families are
under the SIL Open Font Licence, and its text for each sits in
`app/src/main/assets/licenses/` (`OFL-GolosText.txt`, `OFL-IBMPlexMono.txt`).
