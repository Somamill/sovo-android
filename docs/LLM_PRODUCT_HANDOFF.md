# LLM product handoff — sovo-android

Read `README.md`, the repository's current `AGENTS.md` if present, project context, existing product/design flow and [PRODUCT_ENGINE_ROADMAP.md](PRODUCT_ENGINE_ROADMAP.md). These are implementation instructions for a future coding agent, not a claim that any proposed feature exists. Re-read the actual GitHub branch and open issues, PR diffs, current Store/release and test evidence before coding. The roadmap is a January 2, 2027 snapshot, not a frozen release branch.

## Execution contract

1. Inventory the exact default branch SHA, active owner worktree, release lane, and open PR heads. Use a fresh isolated checkout/worktree and scope one reviewable slice with tests. Do not checkout, overwrite or sign concurrently with the owner's active work. Observe the existing approved background signing workflow; never fetch credentials, modify keychain ACL, bypass security prompts or disable sandboxing.
2. Inspect existing implementations and their tests first. For each roadmap item, label implemented, draft, partially implemented, blocked, or proposed, then link evidence. Integrate relevant reviewed stacks once; avoid parallel competing PRs.
3. Establish an executable failing regression or observable baseline; implement the smallest sustainable engine contract, UI and recovery surface; repeat test before/after with reproducible fixtures. Respect local data, stable identity, migrations, reversible changes, cancellation, offline errors, privacy. Use no private user photos/books; synthetic fixtures or known rights-cleared material only.
4. Read applicable dot-brand-kit release and platform requirements and local design rules. Run local scoped tests, formatter/type checks, source checks, accessibility and actual native UI where possible. Use Impeccable/Hallmark for rendered UI, appropriate native simulator/device QA, and serial shared simulator usage; source/host/browser pass never equals hardware or release pass. Do not create/erase shared simulators. Record exact results and failures, not estimates. New UI must not add clutter or manipulative engagement.
5. Maintain current free path, explicit feature availability, localization and system/per-app fallback (EN/DE/JA and project-defined languages, language/placeholder/RTL/native long text verification). Keep existing private data and separate provider accounts local. Preserve bundle identifiers, versions and platform contracts; bump version only if needed for an approved release. No Actions/automatic release enablement, no Store, advertising or payment changes in this handoff. Update appropriate README, changelog and PROJECT_CONTEXT with actual behavior if implementation later changes behavior.
6. Push an isolated draft on the personal Somamill GitHub only; verify exact commit tree, changed files, and remote head; document reproducer and tests. Report remaining gates. Never mark tasks complete from mock, screenshot or unsigned archive alone. A future release request still requires verified build/signature/Store readiness and exact authorization.

## First implementation sequence

1. Inspect #30 stack and reconcile relevant #24/#22 separately, preserve existing releases and #26–29 isolated commerce candidates. 2. Run native SAF, MediaPlayer and BOOX acceptance rather than duplicating host tests. 3. Design stable local identity and folder relink, with explicit conflict review; add filters and diagnostics. 4. Agree portable progress/schema with sovo Apple/Desktop before expanding optional notes/stats. 5. Assess official provider/Android Auto only after local function proven.

## Tool and verification entry points

Use README project-pinned JDK17, Android SDK36/build tools36 and `./build.sh`; source under src/dev/sovo/player. Run relevant Java tests in `tests/` for ChapterOrder, Mp4Chapters, PortableProgress, SkipTarget, SpeechProfile and #30 integration harness; actual Android install/launch/logcat/media-session checks on authorized device with existing signing key only. Test bundled source with synthetic DRM-free fixtures; real BOOX and Android 8/9 suffices only where installed and verified. No APK attachment, signing or release on this docs task.

## Required output

Return a table: slice, source/PR SHA, before/after observed result, test commands and results, unsupported devices/platforms, release blockers. Include sample output and local QA artifact location only when safe, with no private media, credentials or account information. Use the linked current issues/PRs rather than creating duplicate work. Continue next independent slice only after documenting the prior result and preserving owner edits.

## Code candidate: scalable portable progress timeline (2027-01-02)

- [sovo-android #32](https://github.com/Somamill/sovo-android/pull/32), head `972f3323dc7c79eeb630ea5dcefd0e21c4384fa8`, main `356f5db0`. Refines ANDSOVO-05: binary search over cumulative endpoints instead of linear track scans when locating portable positions/bookmarks. Internal boundaries still select the next track; final boundary stays at final track end; input clamping unchanged.
- Actual Java source-file runner JDK21 with SDK36 type definitions and minimal bookmark fixture: 50,007 exact cases on 100,000 synthetic tracks, same checksum 2499800005; 483ms baseline→10ms candidate (illustrative host measurement, no physical performance claim). Existing JSON suite and Android native import/seek/device playback remain gate.
- Reconcile with #30 integrated widget/playback and current main, run `PortableProgressTest` on the project's supported host/Android SDK and actual portable import with multiple editions; no APK delivery, CI, or store ad/billing activation.

## Competitor video workflow pass 2 (2027-01-02)

See [VIDEO_RESEARCH_PASS_2.md](VIDEO_RESEARCH_PASS_2.md): five fresh video references with creator chapter metadata, two companion walkthroughs, separately inspected screenshots, original interface/reliability proposals and acceptance cases using existing task IDs. No claim of fresh playback/transcript observation where inaccessible, no source or release change.
