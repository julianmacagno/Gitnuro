# Performance log

What was changed to make GitIA faster or lighter, and how much it changed, measured with `--bench` (see
[DEVELOPMENT.md](DEVELOPMENT.md#memory)).

## How it is measured

Linux, the launcher's JVM flags (`Installer.jvmFlags`), 3 groups of 3 real repositories (300 to 3,000 commits, 170 to
3,700 files). Each change is compared against the build just before it, alternating the two builds to spread the noise:

- **quick**: `--bench-quick=5`, 45 repository opens per run, 2 runs per build. The number is the median open time
  (from opening the tab to the first commits of the log on screen).
- **full**: `--bench --bench-limit=3`, 2 runs per build: open, commit and diff latency (median of the group medians),
  scroll FPS, peak and final RSS, CPU seconds.

Single runs vary a lot (the same build gave 262 and 325 ms for one group), so only differences that hold across runs are
reported.

## 1. The log no longer waits for `git status`

**Problem.** Building the log read the working tree status first, only to know whether there are uncommitted changes
(then the current branch takes the first lane, under the "Uncommitted changes" row). The status walks every file of the
working tree: up to 200 ms in a 3,700-file repository, while the graph of 2,000 commits takes under 30 ms. The changes
panel was reading the same status at the same time, so every refresh read it twice.

**Change.** The log uses the last status read (`RepositoryDataRepository.hasUncommittedChanges`) and remembers which one
it used (`GraphCommits.hasUncommittedChanges`). When a newer status changes the answer, `RefreshDataUseCase` rebuilds the
log. Reading the branches, tags, remotes and stashes in parallel was tried too and gave nothing measurable (they take
0 to 27 ms together), so it was dropped.

| | before | after |
| --- | ---: | ---: |
| open, quick (median of 2 × 45) | 182 ms | **143 ms** |
| open, full (median of 6 group medians) | 160 ms | **109 ms** |
| commit / diff | 2 / 3 ms | 2 / 4 ms |
| FPS, peak RSS, CPU | 23.7, 812 MB, 72 s | 24.0, 810 MB, 73 s |

## 2. One update check for the whole app

**Problem.** `UpdatesRepository.hasUpdatesFlow` was a cold flow, and two view models of every tab turned it into a
`StateFlow`, so each tab ran its own loop: one HTTPS request (TLS handshake included, which showed up in the JFR CPU
profile) per tab and view model every 5 minutes, plus one each time a tab opened. 20 open tabs meant ~40 requests every
5 minutes. A failed request (offline) also threw inside the tab's view model.

**Change.** The flow is shared once for the whole app (`stateIn(..., SharingStarted.Lazily, null)`) and a network error
is logged instead of thrown.

| | before | after |
| --- | ---: | ---: |
| update checks, quick run (45 opens) | 91 | **1** |
| update checks, full run (9 repositories) | 19 | **1** |
| open, quick (median of 2 × 45) | 144 ms | 139 ms |
| CPU, quick run | 30.4 s | 29.4 s |

## 3. The file watcher reuses the tab's status

**Problem.** When a tab opens, `ObserveRepositoryToRefreshUseCase` read a full `git status` of its own, only to know which
folders are ignored and must not be watched. That is a third scan of the whole working tree on every open, next to the
changes panel's.

**Change.** It waits for the status the tab reads when it opens (`RepositoryDataRepository.status`), which already has
the ignored files. New folders found later are still checked with a status limited to them.

The open time does not change (that scan ran on another thread), the CPU does:

| | before | after |
| --- | ---: | ---: |
| CPU, quick run (45 opens) | 28.7 s | **27.6 s** |
| CPU, full run | 69.1 s | 68.5 s |
| open, quick (median of 2 × 45) | 144 ms | 142 ms |

## 4. Saving a file no longer rebuilds the log

**Problem.** Any change in the working tree (saving a file in the editor) refreshed the status, the repository state and
the whole log: branches, tags, remotes, stashes and the graph of 2,000 commits, though no commit or ref changed. The log
only depended on it to know whether there are uncommitted changes.

**Change.** Working tree changes refresh the status and the repository state; since change 1, the log is rebuilt only
when the new status changes whether there are uncommitted changes. Changes inside `.git` (commits, refs, the index) still
refresh everything.

Measured by editing a tracked file of a 3,700-file repository 30 times, every 1.6 s, with the tab open (process CPU
during the edits, 2 runs each):

| | before | after |
| --- | ---: | ---: |
| CPU for 30 edits | 5.51 / 5.59 s | **4.56 / 4.59 s** |
| CPU per edit | ~185 ms | **~153 ms** |

## 5. A commit's diff is not reloaded when the working tree changes

**Problem.** The open diff was reloaded on every status refresh (`RepositoryOpenViewModel.diffRefreshTrigger`), whatever
it showed. A commit's diff never changes, but it was formatted again (submodules read included) into new objects, the
diff pane recomposed and, with the software renderer, the whole window was repainted: in an async-profiler CPU profile of
the edits below, 55 % of the CPU was Skia filling the window (`rect_memset32`, `blit_row_color32`), against 29 % for the
status itself.

**Change.** The status refresh only reloads the diff of uncommitted changes.

Same scenario as change 4 (30 edits of a tracked file, with a commit's diff open, as the benchmark leaves it):

| | before | after |
| --- | ---: | ---: |
| CPU for 30 edits | 4.55 / 4.56 s | **1.60 / 1.61 s** |
| CPU per edit | ~152 ms | **~53 ms** |

## 6. Fewer full-window backgrounds painted on every frame

**Problem.** On Linux the window is drawn by Skia's software renderer, which repaints the whole window on every frame,
so every background is a memory fill of its whole area (the benchmark window is 5504 × 2166, 12 million pixels). An
async-profiler CPU profile of the benchmark showed 58 % of the UI thread in drawing the frame, three quarters of it in
`rect_memset32`, filling rectangles. The log area was filled five times with the same color: the window's clear, the
app's root `Box`, the `AppTabs` column, the log's column, and every commit row (whose background also hid the graph
lines that overflow their column).

**Change.** The root `Box` and the `AppTabs` column no longer paint a background (the tab bar paints its own, 48 px
high), and the commit rows don't either: the graph is clipped to its column instead. Checked with `--bench-shots`: the
screenshots of both builds are identical except for the antialiasing of the graph's clipped edge (a clip instead of an
opaque rectangle painted over it) and the hover of the real mouse pointer.

| | before | after |
| --- | ---: | ---: |
| scroll FPS (mean of 18 tabs, 2 full runs) | 24.1 | **29.6** |
| CPU, full run | 68.8 s | 64.8 s |
| open / commit / diff | 156 / 2 / 3 ms | 127 / 2 / 2 ms |

## 7. A rewritten index refreshes only the status

**Problem.** Any change inside `.git` refreshed everything: branches, tags, remotes, stashes, submodules and the log.
The most frequent one doesn't touch commits or refs: other tools rewrite `.git/index` all the time (a `git status` in a
terminal refreshes the files' stat data, IDEs do it to keep their own view current).

**Change.** When the only changes in `.git` are `index` or `index.lock`, the watcher refreshes the status and the
repository state, like for working tree changes. Anything else in `.git` (refs, `HEAD`, `MERGE_HEAD`...) still refreshes
everything.

Measured by touching a tracked file and running `git status` in a terminal 30 times, every 1.6 s, with the tab open:

| | before | after |
| --- | ---: | ---: |
| CPU for 30 `git status` | 2.61 / 2.60 s | **1.54 / 1.53 s** |
| CPU per `git status` | ~87 ms | **~51 ms** |

## 8. The tab no longer paints a background that AppTab covers

**Problem.** Re-profiling after section 6: each open tab's `TabContent` filled the whole tab with the background color,
and `AppTab`, inside it, filled the same area again with the surface color, so the first fill never showed.

**Change.** `TabContent` doesn't paint a background. Checked with `--bench-shots`: the window is identical, except for
the tab bar, which caught a different number of tabs already open when the screenshot was taken.

What's left can't be removed from the app: skiko clears the whole window twice per frame (once in the picture it
records, with the AWT component's background, which `ComposeWindow.background` doesn't reach, and once in the
surface). Setting the color of the first clear to surface would make `AppTab`'s fill unnecessary too, but needs
finding skiko's `SkiaLayer` in the AWT tree, so it was left out.

| | before | after |
| --- | ---: | ---: |
| scroll FPS (mean of 27 tabs, 3 full runs) | 29.5 | **31.9** |
| CPU, full run | 65.7 s | 63.6 s |
| open / commit / diff | 106 / 2 / 2 ms | 93 / 2 / 2 ms |

## Discarded

- **Incremental status** (reading only the changed paths and merging them into the previous status, like Fork does):
  after section 5 the status is 0.1 % of the CPU of a full benchmark run, and merging would have to handle events
  dropped while an operation runs, renames split across events, `.gitignore` edits, submodules and concurrent refreshes.
- **Reading the log in parallel**: the reads take 0–27 ms; no measurable difference.
- **detekt** (Kotlin static analysis, as the PMD alternative), with its performance rules: 3 `SpreadOperator` on
  cold paths and 1 `ExplicitGarbageCollectionCall` in the benchmark; nothing worth changing.
