#!/bin/bash
set -euo pipefail

# The Gradle twin of Helm's Scripts/test.sh: `./gradlew test lint` (CLAUDE.md's one gate)
# takes minutes because it is 1800+ checks across three modules; this runs one filter
# through the three real test tasks and reads the log the way CLAUDE.md's Commands
# section requires everywhere else — exit status on its own line, never through a
# pipeline, and every count re-checked rather than trusted.
#
# Usage: ./test.sh [--module :engine|:data|:app]... <pattern> [<pattern>...] [-- <gradle args>...]
#
# This is not a second gate. It exists so a filtered run costs seconds instead of
# minutes while a change is in progress; the tree still has exactly one gate, and it is
# `./gradlew test lint`, never `test` alone (the reason is on the first line of
# CLAUDE.md's Commands section: android.* is a JVM stub, so a call absent at minSdk 26
# is invisible here by construction — that is how Activity.getDisplay() reached the
# tree). Calling this with no pattern at all would make it a weaker second gate, so it
# is refused instead.
#
# --tests binds positionally to the task path that precedes it (measured on this
# Gradle: `:engine:test --tests A :app:testDebugUnitTest --tests B` filters each task
# independently), so every task in the run gets its own `--tests "$PATTERN"` rather
# than one trailing flag that would leave the later modules unfiltered — i.e. running
# their whole suite.
#
# failOnNoMatchingTests is evaluated per task and defaults on, so a filter that matches
# in one module and not another still fails the whole build (measured: PurityTest
# matches only :engine, and the build still reports "2 failures" for the two modules
# where nothing matched). That is why a clean "PASS but two modules did not carry this
# test" and "REFUSE, this pattern names nothing at all" read identically in Gradle's own
# exit code and have to be told apart by comparing three counts against the task count
# (see the decision table below the run).
#
# Gradle itself also ORs repeated --tests on one task and only fails if the whole set is
# empty (measured: `--tests A --tests NoSuchTestAtAll` on one task exits 0 with zero
# warnings even though the second alternative matched nothing) — the half-matching trap
# Helm's script guards against with its own regex re-check. One pattern per Gradle
# invocation sidesteps that silently: there is only ever one alternative per task, so
# Gradle's own failOnNoMatchingTests already answers for it and nothing here needs to
# re-parse a filter in a second matcher.
#
# `matched-in` in the verdict line is evidence, not a guess: a module is only named
# there once the log gives a positive fact — a task finished without failing (which,
# with failOnNoMatchingTests on, means something matched), or a task failed with
# Gradle's own "There were failing tests" (which only prints once a test actually ran).
# A module is named "no-match" evidence — silently omitted — only on Gradle's own "No
# tests found for given includes:". Anything else (no per-task "> Task" line at all,
# because e.g. --quiet suppresses it; or a task failing for a reason that is neither of
# the two strings above, e.g. Gradle's own filter compiler crashing before a test could
# run) is reported as `unknown`, its own state, distinct from both a module list and
# `none` — because a filtered green run and a true no-match run must never print the
# same token, and a module that merely wasn't checkable is not a module that matched.
#
# Everything after `--` is handed to gradlew verbatim, unexamined, with none of the
# authority checks above applied to it: a caller who can write `-- --init-script X` can
# already write `./gradlew --init-script X` directly, so this is not a new door, but an
# init script runs arbitrary code at Gradle's configuration time, before the build can
# even fail, and `-I` is the short form of the same flag. A pattern is never handed to
# Gradle this way — see --tests=$P below — because Gradle parses a value starting with
# `-` as the next option rather than as an argument to the one before it.

usage_line() {
  echo "Usage: ./test.sh [--module :engine|:data|:app]... <pattern> [<pattern>...] [-- <gradle args>...]" >&2
  echo "Everything after -- goes to gradlew verbatim; -I/--init-script there runs arbitrary code at configuration time." >&2
}

is_uint() {
  case "$1" in
    ''|*[!0-9]*) return 1 ;;
    *) return 0 ;;
  esac
}

is_grep_status_ok() {
  case "$1" in
    0|1) return 0 ;;
    *) return 1 ;;
  esac
}

# The tree root is the script's own directory, not the caller's working directory and
# not a git query — each of the four copies under .claude/worktrees/ has its own
# local.properties, and this must always drive the worktree it lives in.
SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
ROOT="$SCRIPT_DIR"

# --- argument parsing --------------------------------------------------------------
# A pattern may itself contain spaces (test names here are backtick-quoted sentences),
# so everything is kept in arrays and expanded quoted; nothing is ever read through $*.
SELECTED_MODULES=()
PATTERNS=()
EXTRA=()

while [ $# -gt 0 ]; do
  case "$1" in
    --module)
      shift
      if [ $# -eq 0 ]; then
        echo "!! --module needs a value: one of :engine :data :app" >&2
        usage_line
        exit 3
      fi
      case "$1" in
        :engine|:data|:app)
          SELECTED_MODULES+=("$1")
          ;;
        *)
          echo "!! --module names a module this runner does not know: $1 (known: :engine :data :app)" >&2
          usage_line
          exit 3
          ;;
      esac
      shift
      ;;
    --)
      shift
      EXTRA=("$@")
      break
      ;;
    -*)
      echo "!! unrecognized option before --: $1 (a pattern never starts with '-'; put runner flags before it and gradle flags after --)" >&2
      usage_line
      exit 3
      ;;
    *)
      PATTERNS+=("$1")
      shift
      ;;
  esac
done

if [ "${#PATTERNS[@]}" -eq 0 ]; then
  echo "!! at least one pattern is required — this runner keeps the tree's one gate," \
       "it does not offer an argument-less \"run everything\" of its own" >&2
  echo "./gradlew test lint"
  exit 3
fi

# --- the hard task list, the only list in this script -------------------------------
# testReleaseUnitTest exists in neither :app nor :data (checked via `:app:tasks --all`
# and `:data:tasks --all`); `test` in :app/:data is AGP's lifecycle task and refuses
# --tests outright ("Unknown command-line option '--tests'", measured).
ALL_MODULES=(":engine" ":app" ":data")
ALL_TASKS=(":engine:test" ":app:testDebugUnitTest" ":data:testDebugUnitTest")

ACTIVE_MODULES=()
ACTIVE_TASKS=()
for i in 0 1 2; do
  MODULE="${ALL_MODULES[$i]}"
  if [ "${#SELECTED_MODULES[@]}" -eq 0 ]; then
    KEEP=1
  else
    KEEP=0
    for M in "${SELECTED_MODULES[@]}"; do
      if [ "$M" = "$MODULE" ]; then
        KEEP=1
        break
      fi
    done
  fi
  if [ "$KEEP" -eq 1 ]; then
    ACTIVE_MODULES+=("$MODULE")
    ACTIVE_TASKS+=("${ALL_TASKS[$i]}")
  fi
done
TASK_COUNT="${#ACTIVE_TASKS[@]}"

# --- canary: settings.gradle.kts must still name exactly these three modules --------
# Read by name — the only tree file this script reads at all — so the
# .claude/worktrees/ and build/ exclusion problem that a `find`/`grep -r` from the root
# would run into never arises. A silent module addition would otherwise make a filtered
# run skip it without a word: the classic "a check that found no sources is green on
# everything".
SETTINGS_FILE="$ROOT/settings.gradle.kts"
set +e
INCLUDE_LINES="$(command grep -n '^include(' "$SETTINGS_FILE")"
INCLUDE_STATUS=$?
set -e
if ! is_grep_status_ok "$INCLUDE_STATUS" || [ -z "$INCLUDE_LINES" ]; then
  echo "!! settings.gradle.kts names a module this runner does not know; a filtered run would silently skip it" >&2
  exit 3
fi
# The bracket class used to stop at the first character outside [A-Za-z0-9_-], so a
# module named with any other character (a dot, say) fell through the extraction
# unseen and the line-count below would still read three lines and stay quiet; the
# capture is any run of non-quote characters after the leading colon instead, so a
# name in any spelling is read, and read wrong (differing from KNOWN_MODULES) is what
# trips the exit below rather than never being read at all.
set +e
FOUND_MODULES="$(printf '%s\n' "$INCLUDE_LINES" | command grep -oE '"(:[^"]+)"' | tr -d '"' | sort -u)"
FOUND_STATUS=$?
set -e
if ! is_grep_status_ok "$FOUND_STATUS"; then
  echo "!! settings.gradle.kts names a module this runner does not know; a filtered run would silently skip it" >&2
  exit 3
fi
KNOWN_MODULES="$(printf '%s\n' ':app' ':data' ':engine' | sort -u)"
if [ "$FOUND_MODULES" != "$KNOWN_MODULES" ]; then
  echo "!! settings.gradle.kts names a module this runner does not know; a filtered run would silently skip it" >&2
  exit 3
fi

# --- second pre-check: a fresh worktree without local.properties dies before the
# first line of code, and that has to be this script's own reason rather than an
# opaque Gradle failure two screens later. ---
if [ ! -f "$ROOT/local.properties" ]; then
  echo "!! no local.properties under $ROOT — Gradle stops before the first line of code without it" >&2
  exit 3
fi

# --- log setup ------------------------------------------------------------------
# The default path is never inside the tree: macOS's mktemp only substitutes a
# trailing run of X's, so the .log suffix is appended by a rename once mktemp has
# reserved a unique name under $TMPDIR, exactly as Helm's script does it. A caller
# who overrides the path with MAFIA_TEST_LOG can name anywhere at all, and this
# script truncates ($LOG below) and then overwrites (with Gradle's own output)
# whatever it finds there, so that path is refused rather than trusted the moment it
# already holds a byte — the check below is a content check, not a location check,
# because a location check (e.g. "refuse under $ROOT") does not reach a target
# outside the tree, and everything worth protecting here — local.properties,
# ~/.gradle/gradle.properties, an APK under builds/, .git/HEAD — is outside it.
if [ -n "${MAFIA_TEST_LOG:-}" ]; then
  LOG="$MAFIA_TEST_LOG"
else
  if ! RAW="$(mktemp "${TMPDIR:-/tmp}/mafia-test.XXXXXX")"; then
    echo "!! mktemp failed to reserve a log path under ${TMPDIR:-/tmp} — refusing before gradle runs" >&2
    exit 3
  fi
  LOG="${RAW}.log"
  mv "$RAW" "$LOG"
fi
if [ -d "$LOG" ]; then
  echo "!! $LOG is a directory — MAFIA_TEST_LOG must name a file; point it at a file path instead (a new one, or an existing empty one)" >&2
  exit 3
fi
if [ -s "$LOG" ]; then
  echo "!! $LOG already has content — this runner truncates its log rather than risk mixing runs; delete it, empty it, or unset MAFIA_TEST_LOG so a fresh path is picked for you" >&2
  exit 3
fi
# A log path spelled with a leading `-` is read as an option by grep/sed when passed as
# a bare argument; every read below hands the log to a command through this prefixed
# form while messages keep naming $LOG, the spelling the caller gave.
LOG_SAFE="$LOG"
case "$LOG_SAFE" in
  -*) LOG_SAFE="./$LOG_SAFE" ;;
esac

if ! { : > "$LOG"; } 2>/dev/null; then
  echo "!! cannot write the log at $LOG — refusing before gradle runs" >&2
  exit 3
fi

echo "$LOG"

# --- the run: one gradle invocation per pattern -------------------------------------
OVERALL_EXIT=0
LAST_STATUS=0
MATCHED=()
for _ in "${ACTIVE_MODULES[@]}"; do MATCHED+=(0); done
# UNKNOWN[$i] marks a task for which this run never produced positive evidence either
# way — no per-task "> Task" line to read (e.g. --quiet suppresses it) and no failure
# whose block names a cause this script recognises. It only matters for a task that
# MATCHED never turns to 1: matched, once true, is the stronger and final word on that
# task, exactly as before.
UNKNOWN=()
for _ in "${ACTIVE_MODULES[@]}"; do UNKNOWN+=(0); done
DISCLOSURE=""
# RUN_COUNT and NOT_MATCHED_PATTERNS carry the truth the verdict line reports at the
# end: how many of the given patterns actually ran a gradle invocation, and which of
# them, having run, named nothing anywhere. A FAIL still stops the loop — a red is a
# red, and running the rest would cascade past it — but a REFUSE (no match) does not:
# a typo in the first of three hand-typed patterns must not hide a real failure in the
# second or third, so a no-match pattern is recorded and the loop moves on.
RUN_COUNT=0
NOT_MATCHED_PATTERNS=()

for P in "${PATTERNS[@]}"; do
  set +e
  SEG_START=$(command grep -c '' "$LOG_SAFE")
  SEG_START_STATUS=$?
  set -e
  case "$SEG_START_STATUS" in
    0) ;;
    1) SEG_START=0 ;;
    *)
      echo "!! cannot read the log at $LOG before running pattern '$P' — refusing" >&2
      exit 3
      ;;
  esac

  CMD=("$ROOT/gradlew" -p "$ROOT" --continue)
  for T in "${ACTIVE_TASKS[@]}"; do
    # --tests=$P, one argv element, one word — not `--tests "$P"` as two elements: Gradle
    # binds a value beginning with `-` to the *next* option rather than to --tests, so a
    # pattern spelled as a Gradle flag (e.g. an --init-script) would run as one instead of
    # being filtered as text. The parser above already refuses a pattern starting with
    # `-` (T4's case), so this is belt and suspenders against argv splitting, not the only
    # guard.
    CMD+=("$T" "--tests=$P")
  done
  if [ "${#EXTRA[@]}" -gt 0 ]; then
    CMD+=("${EXTRA[@]}")
  fi

  set +e
  "${CMD[@]}" >> "$LOG" 2>&1
  STATUS=$?
  set -e
  LAST_STATUS=$STATUS

  set +e
  SEG_END=$(command grep -c '' "$LOG_SAFE")
  SEG_END_STATUS=$?
  set -e
  if ! is_grep_status_ok "$SEG_END_STATUS" || ! is_uint "$SEG_END"; then
    echo "!! cannot read the log at $LOG after gradle ran for pattern '$P' (exit $STATUS)" >&2
    exit 3
  fi
  if [ "$SEG_END" -le "$SEG_START" ]; then
    echo "!! the log at $LOG gained no lines after gradle ran for pattern '$P' (exit $STATUS) — a real run always leaves output behind, so an empty read is never evidence of a clean one" >&2
    exit 3
  fi
  SEG_FIRST=$((SEG_START + 1))
  SEG_LAST=$SEG_END

  # Each count is its own grep, its own $? read on its own line, and its output is
  # re-checked as a plain integer before anything is compared against it — a grep that
  # could not open or read the log must fail this run closed rather than be folded into
  # "zero matches", which would read as a clean pass over a log nobody actually saw.
  set +e
  WENT_WRONG=$(sed -n "${SEG_FIRST},${SEG_LAST}p" "$LOG_SAFE" | command grep -c '^\* What went wrong:')
  WENT_WRONG_STATUS=$?
  set -e
  set +e
  FAILED_TASKS=$(sed -n "${SEG_FIRST},${SEG_LAST}p" "$LOG_SAFE" | command grep -c '^Execution failed for task')
  FAILED_TASKS_STATUS=$?
  set -e
  set +e
  NO_MATCH=$(sed -n "${SEG_FIRST},${SEG_LAST}p" "$LOG_SAFE" | command grep -c 'No tests found for given includes:')
  NO_MATCH_STATUS=$?
  set -e

  if ! is_grep_status_ok "$WENT_WRONG_STATUS" || ! is_uint "$WENT_WRONG" \
     || ! is_grep_status_ok "$FAILED_TASKS_STATUS" || ! is_uint "$FAILED_TASKS" \
     || ! is_grep_status_ok "$NO_MATCH_STATUS" || ! is_uint "$NO_MATCH"; then
    echo "!! cannot read the log at $LOG for pattern '$P' (a count's exit status was neither 0 nor 1, or its output was not a plain integer) — refusing to judge a run from a log this script cannot read" >&2
    exit 3
  fi

  # Per-task state, for the disclosure printed at the end. This never feeds the
  # pass/fail decision above — only the three counts do — it only tells a reader what
  # the cache actually let run, and it feeds MATCHED/UNKNOWN, which the verdict's own
  # `matched-in` field reads after the loop.
  #
  # A task's failure block is checked first, by its own "Execution failed for task
  # '<task>'" header, independently of whether a "> Task <path>" line exists for it —
  # that header is part of Gradle's error report and prints under --quiet same as
  # without it, while "> Task" is task-execution logging that --quiet suppresses. Only
  # once no failure is on record for a task does its "> Task" line get read at all, so a
  # quiet run that truly failed is never read as merely quiet.
  #
  # The header is matched on the quoted task name alone, with nothing required right
  # after it: measured over 24 real failures, the plugin credit before the period —
  # "Execution failed for task ':engine:test' (registered by plugin
  # 'org.gradle.jvm-test-suite')." — appears on failures whose cause is not test-related
  # (a stack overflow compiling a pattern, a Kotlin compile error) and on none of the
  # test-related ones ("No tests found for given includes", "There were failing
  # tests"). The credit is not a fixed part of the header; it comes and goes with the
  # cause, which this loop cannot know before reading the block — so an anchor requiring
  # an immediate "'." right after the task name would match every test-related failure
  # and miss every other one, reopening the very finding this loop exists to close.
  BLOCK="    pattern '$P':"$'\n'
  for i in $(seq 0 $((TASK_COUNT - 1))); do
    TASK="${ACTIVE_TASKS[$i]}"
    set +e
    FAIL_BLOCK=$(sed -n "${SEG_FIRST},${SEG_LAST}p" "$LOG_SAFE" | command grep -A3 "^Execution failed for task '${TASK}'")
    FAIL_BLOCK_STATUS=$?
    set -e
    if ! is_grep_status_ok "$FAIL_BLOCK_STATUS"; then
      echo "!! cannot read the log at $LOG for pattern '$P' while checking $TASK for a failure" >&2
      exit 3
    fi

    if [ -n "$FAIL_BLOCK" ]; then
      case "$FAIL_BLOCK" in
        *"No tests found for given includes"*)
          # Gradle's own words for "the filter named nothing here": not a match, and
          # not unknown either — this is the one case this script can state as a fact.
          STATE="no-match"
          ANNOT=" — the filter names nothing in this module"
          ;;
        *"There were failing tests"*)
          # Gradle only prints this once a test actually ran and lost. That is
          # "matched", the same word the verdict uses for a task that passed.
          STATE="failed"
          ANNOT=""
          MATCHED[$i]=1
          ;;
        *)
          # The task failed for some other reason — a compile error, a crash in
          # Gradle's own filter compiler on a pathological pattern, anything not
          # covered by the two Gradle strings above. Absence of "no tests found" is
          # not proof of a match: it is exactly the mistake this script used to make.
          STATE="failed (cause not test-related)"
          ANNOT=" — cannot tell whether this matched"
          UNKNOWN[$i]=1
          ;;
      esac
    else
      set +e
      TASK_LINE=$(sed -n "${SEG_FIRST},${SEG_LAST}p" "$LOG_SAFE" | command grep -E "^> Task ${TASK}( |\$)" | tail -n1)
      set -e
      TAIL_WORD=$(printf '%s' "${TASK_LINE#"> Task $TASK"}" | awk '{print $1}')
      if [ -z "$TASK_LINE" ]; then
        # No failure and no "> Task" line: most likely a quiet gradle arg suppressed
        # task-execution logging over a task that quietly succeeded, but this script
        # has no line left to read that says so.
        STATE="unknown"
        ANNOT=" — no per-task line in this log (a gradle arg such as --quiet suppresses it); cannot tell whether this matched"
        UNKNOWN[$i]=1
      elif [ -z "$TAIL_WORD" ]; then
        STATE="executed"
        ANNOT=""
        MATCHED[$i]=1
      else
        STATE="$TAIL_WORD"
        ANNOT=" — no test executed now"
        MATCHED[$i]=1
      fi
    fi
    BLOCK="${BLOCK}$(printf '      %-26s%s%s' "$TASK" "$STATE" "$ANNOT")"$'\n'
  done
  set +e
  ACTIONABLE_LINE=$(sed -n "${SEG_FIRST},${SEG_LAST}p" "$LOG_SAFE" | command grep -E '^[0-9]+ actionable tasks?:' | tail -n1)
  ACTIONABLE_STATUS=$?
  set -e
  if ! is_grep_status_ok "$ACTIONABLE_STATUS"; then
    echo "!! cannot read the log at $LOG for pattern '$P' while looking for the actionable-tasks line" >&2
    exit 3
  fi
  if [ -z "$ACTIONABLE_LINE" ]; then
    ACTIONABLE_LINE="(no \"N actionable tasks\" line found in the log for this pattern)"
  fi
  BLOCK="${BLOCK}    Gradle's own count, quoted: ${ACTIONABLE_LINE}"$'\n'
  BLOCK="${BLOCK}    FROM-CACHE and UP-TO-DATE mean the result was restored, not produced."$'\n'
  DISCLOSURE="${DISCLOSURE}${BLOCK}"

  # --- the decision, straight off the table established by experiment -------------
  if [ "$STATUS" -eq 0 ] && [ "$WENT_WRONG" -eq 0 ]; then
    PATTERN_EXIT=0
  elif [ "$WENT_WRONG" -eq "$FAILED_TASKS" ] && [ "$FAILED_TASKS" -eq "$NO_MATCH" ] && [ "$NO_MATCH" -eq "$TASK_COUNT" ]; then
    echo "!! pattern '$P' matched no test in any of: ${ACTIVE_TASKS[*]}" >&2
    PATTERN_EXIT=2
  elif [ "$WENT_WRONG" -eq "$FAILED_TASKS" ] && [ "$FAILED_TASKS" -eq "$NO_MATCH" ] && [ "$NO_MATCH" -lt "$TASK_COUNT" ]; then
    PATTERN_EXIT=0
  else
    echo "!! pattern '$P': the run failed and it is not a clean no-match — see the FAILURE block below" >&2
    echo "$(sed -n "${SEG_FIRST},${SEG_LAST}p" "$LOG_SAFE" | sed -n '/^FAILURE:/,/^BUILD FAILED/p')"
    PATTERN_EXIT=1
  fi

  RUN_COUNT=$((RUN_COUNT + 1))
  if [ "$PATTERN_EXIT" -eq 1 ]; then
    OVERALL_EXIT=1
    break
  elif [ "$PATTERN_EXIT" -eq 2 ]; then
    NOT_MATCHED_PATTERNS+=("$P")
    OVERALL_EXIT=2
  fi
done

# matched-in reports what the log actually proved, not what it merely failed to
# disprove: a module joins the list only once MATCHED[$i] holds positive evidence
# (see the loop above), a module that was never resolved either way joins the separate
# "unknown" list instead, and "none" is printed only once every task in this run was
# positively read as a no-match — the same distinction R1/R2 were closed on.
MATCHED_IN=""
UNKNOWN_IN=""
for i in $(seq 0 $((TASK_COUNT - 1))); do
  if [ "${MATCHED[$i]}" -eq 1 ]; then
    if [ -z "$MATCHED_IN" ]; then
      MATCHED_IN="${ACTIVE_MODULES[$i]}"
    else
      MATCHED_IN="${MATCHED_IN},${ACTIVE_MODULES[$i]}"
    fi
  elif [ "${UNKNOWN[$i]}" -eq 1 ]; then
    if [ -z "$UNKNOWN_IN" ]; then
      UNKNOWN_IN="${ACTIVE_MODULES[$i]}"
    else
      UNKNOWN_IN="${UNKNOWN_IN},${ACTIVE_MODULES[$i]}"
    fi
  fi
done
if [ -z "$MATCHED_IN" ] && [ -z "$UNKNOWN_IN" ]; then
  MATCHED_IN="none"
elif [ -z "$MATCHED_IN" ]; then
  MATCHED_IN="unknown=${UNKNOWN_IN}"
elif [ -n "$UNKNOWN_IN" ]; then
  MATCHED_IN="${MATCHED_IN}  unknown-in=${UNKNOWN_IN}"
fi

echo "==> not the gate. This was a filtered unit-test run. The gate is \`./gradlew test lint\`"
echo "    and never \`test\` alone: these tests run on a JVM where android.* is a stub, so a"
echo "    call that does not exist at minSdk 26 is invisible to them by construction."
echo "==> what did not run. The build cache and up-to-date checks are on"
echo "    (gradle.properties:19, org.gradle.caching=true). Per task, this run:"
printf '%s' "$DISCLOSURE"

# A pattern may itself contain spaces (see the argument-parsing note above), so a list
# of them is never joined with a bare "${ARR[*]}" — that reads several patterns as one,
# three or four the moment any of them has a space in it. Each is quoted on its own,
# exactly as a single pattern already is elsewhere in this script's own messages.
quoted_list() {
  local out="" x
  for x in "$@"; do
    if [ -z "$out" ]; then out="'$x'"; else out="$out '$x'"; fi
  done
  printf '%s' "$out"
}

# A FAIL breaks the loop early, so RUN_COUNT can be less than the number of patterns
# given; name what a break left untried rather than let the verdict's plain count of
# PATTERNS imply every one of them ran.
if [ "$RUN_COUNT" -lt "${#PATTERNS[@]}" ]; then
  SKIPPED=("${PATTERNS[@]:$RUN_COUNT}")
  echo "==> not run (stopped after a failing pattern): $(quoted_list "${SKIPPED[@]}")"
fi
if [ "${#NOT_MATCHED_PATTERNS[@]}" -gt 0 ]; then
  echo "==> matched nowhere: $(quoted_list "${NOT_MATCHED_PATTERNS[@]}")"
fi

case "$OVERALL_EXIT" in
  0) VERDICT="PASS" ;;
  1) VERDICT="FAIL" ;;
  2) VERDICT="REFUSE" ;;
  *) VERDICT="FAIL" ;;
esac
EXTRA_NOTE=""
if [ "${#EXTRA[@]}" -gt 0 ]; then
  EXTRA_NOTE="  extra-gradle-args-passed-through=${EXTRA[*]}"
fi
echo "==> $VERDICT (runner exit=$OVERALL_EXIT, gradle exit=$LAST_STATUS)  patterns=$RUN_COUNT/${#PATTERNS[@]}  matched-in=$MATCHED_IN  log=$LOG$EXTRA_NOTE"
exit "$OVERALL_EXIT"
