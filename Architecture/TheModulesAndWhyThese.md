# The modules, and why these

`settings.gradle.kts` names the modules, and their weight is counted rather than
written down:

```bash
command grep -n include settings.gradle.kts
for m in engine data app; do
  echo "$m $(find $m/src/main -name '*.kt' -not -path '*/build/*' | wc -l) files, \
$(find $m/src/main -name '*.kt' -not -path '*/build/*' -exec cat {} + | wc -l) lines"
done
```

## The engine knows no Android

`:engine` holds the rules and nothing of Android. `engine/build.gradle.kts` applies only
`kotlin.jvm` and `kotlin.serialization`, so Android is not on its classpath at all:
`command grep -rn 'import android' engine/src/main/kotlin/ | wc -l` prints `0`.

That boundary is two checks rather than a preference, and both sit in
`engine/src/test/kotlin/me/strlnkv/mafia/engine/PurityTest.kt`. The first walks
`engine/src/main/kotlin` and collects any file whose line begins `import android`. The
second reads `engine/build.gradle.kts` and fails on the substring `android` in any case;
its own comment explains why the second is the load-bearing one — with Android absent
from the classpath an import would not compile, so the hole that matters is the
dependency that would make such imports resolve again.

Being free of Android, `:engine` is the one module that could move to another platform
whole, so a rule of the game left in `:app` is a rule that does not travel — which is why
the engine, and not the screen, names the reason a vote ended (`VoteResolver.afterRaiseAll`).

## Who may call the rules

The reverse boundary is written down as a list of names.
`app/src/test/kotlin/me/strlnkv/mafia/app/ArchitectureTest.kt` names four rule types —
`NightResolver`, `VoteResolver`, `WinChecker`, `NightPlanner` — and the finite set of
`:app` files allowed to reach them, each with the reason it is on the list. The list is
finite and lives in that test and not in memory, so that a new caller is a decision
somebody signed with its reason rather than an accident:

```bash
command grep -oE '"me/strlnkv/mafia/app/[^"]+\.kt" to' app/src/test/kotlin/me/strlnkv/mafia/app/ArchitectureTest.kt
```

`NightBoard.kt` is on that list as the board's own prediction: it calls `NightResolver.resolve`
(`app/src/main/kotlin/me/strlnkv/mafia/app/night/NightBoard.kt:215`) to show what the
engine would compute if the night ended now, with the same resolver that ends it — a
second calculation on the board would be a second telling of the night's rules, diverging
from the first exactly the day those rules change.

## The dependency graph is not the import graph

`:app` declares one project
dependency, `implementation(project(":data"))` at `app/build.gradle.kts:574`, and
imports the engine types this command counts:

```bash
command grep -rhoE 'import me\.strlnkv\.mafia\.engine\.[A-Za-z0-9_.]+' \
  app/src/main/kotlin/ | sort -u | wc -l
```

They resolve because `:data` exports the engine onward: `api(project(":engine"))` at
`data/build.gradle.kts:37`. The engine is therefore on `:app`'s compile classpath by
`:data`'s choice and not by `:app`'s own declaration, which is why the rule types are
reachable from any file in `:app` and why `ArchitectureTest` — a list of names, not the
build file — is what holds that line.

`:data` carries no Compose: `command grep -rn 'androidx.compose' data/src/main/ | wc -l`
prints `0`.

## What crosses the boundary is repositories and values, not the database

What `:app`
actually imports from `me.strlnkv.mafia.data` is the command that names it, not a
document's guess:

```bash
command grep -rhoE 'import me\.strlnkv\.mafia\.data\.[A-Za-z0-9_.]+' app/src/main/kotlin/ \
  | sort -u
```

What crosses is repositories, the plain data the screens hold, and values such as `Gender`
and the `MAX_*`/`MIN_*` constants — never a DAO, the Room database or the DataStore object. `DataImport` fits none of these:
it is the reading half of the export/import pair, and the Settings screen names its
nested `DataImport.RowKind` and `DataImport.ImportProblem` to word the import report,
so the type itself is imported (`DataExporter` is only ever reached through the
`MafiaData.export` field and is never named). The call goes through the
`MafiaData.import` field, as `data.import.fromJson(text)` at
`app/src/main/kotlin/me/strlnkv/mafia/app/settings/SettingsActivity.kt:312`. `Room`'s own types —
`MafiaDatabase`, the DAOs, the `@Entity` classes — stay `internal` to `:data`, closed to
`:app` by the compiler rather than by convention:

```bash
command grep -rn '^internal ' data/src/main/kotlin/me/strlnkv/mafia/data/*.kt | wc -l
```

so a screen cannot import them even by qualified name. The check that holds this line is
`app/src/test/kotlin/me/strlnkv/mafia/app/ArchitectureTest.kt`'s `screens talk to
repositories, not to the database`, which fails a screen file that imports
`androidx.room` directly.
