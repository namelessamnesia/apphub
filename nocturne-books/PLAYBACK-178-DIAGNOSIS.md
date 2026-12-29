# Nocturne 178 family speech stall — diagnosis and candidate fix (2026-12-29)

## Report and reproducible evidence

User reports latest app waits more than five minutes for Чонишвили, both book playback and voice preview. Public release 178 is Silero/Piper + family timbre transfer (E+D), not direct Chatterbox. Investigate exact published APK before making assumptions.

- [Exact 178 run 52614370949](https://github.com/namelessamnesia/apphub/actions/runs/52614370949): verified published SHA `f0208fc0d066c3ca7152b47cc7c8dd4932a95abd83847d35b5597373cdba5f28`; actual picker selected voice15, ED=true/matches. x86 emulator loaded arm64-v8a through native translation. First playback in 232.388s; only period 0 observed by 300s. Direct short synthesis 47.172s and valid 55,526-byte WAV. This reproduces poor frontend behavior, not a physical phone benchmark.
- [Native diagnostic 52617482740](https://github.com/namelessamnesia/apphub/actions/runs/52617482740): same 178 assets, native x86_64, first playback 39.724s, then long buffer gap; preview 17.389s; direct 9.163s. First ED asset copy 12.204s and model open 3.278s, then both Silero forward and ED inference contribute heavily.
- [Prior mode control 52619995213](https://github.com/namelessamnesia/apphub/actions/runs/52619995213): explicitly turn E+D off, keep narrator 15 (not hidden switch). First 26.892s, preview 13.635s, direct 6.729s. Still pauses at second fragment. Existing UI action "Вернуть прежнее звучание" may help, but is not a complete fix.
- [CPU graph comparison 52619864198](https://github.com/namelessamnesia/apphub/actions/runs/52619864198): ED graph 421,291,049 bytes. BASIC3 0.555s/1.571s, EXTENDED2 0.429s/1.223s, identical waveform length and cosine approximately 1, relative L2 ~2.7e-5 on two fixed neutral synthetic inputs. Full dynamic Q8 reduced model to 192,121,287 bytes but waveform cosine .705–.776; only modest additional speed, do not use it as a release replacement without quality validation.
- [Native optimization 52624868105](https://github.com/namelessamnesia/apphub/actions/runs/52624868105): two inference threads, ED EXTENDED optimization, unchanged weights. Actual book first 32.521s; 3 periods, max post-start stall 16.641s. Warm render throughput after the first two fragments was faster than audio duration. Root sequence: 6s initial watermark began before the slower second render, then the 30s recovery watermark prolonged the underrun.
- [Preview cancel 52624729974](https://github.com/namelessamnesia/apphub/actions/runs/52624729974): same busy voice tap now cancels rather than requeues; interruptible synthesis and observable cancel control. Verified UI cancellation/restart and no ghost playback. A cancelled native call may finish a current operation before it notices interruption.

## Candidate

Commit `691ee2fe828a097846d435be844db3e41b60a92d`: same E+D and Silero weights, ED graph optimization and two threads; family narrator pre-buffer 12s initial/8s recovery (ordinary voices unchanged), explicit cancellation with interruption checks before transfer and no error/fallback for cancelled work.

[Native gate 52628057284](https://github.com/namelessamnesia/apphub/actions/runs/52628057284) passed:
- Choni15 actual ED path, first playback 38.320s, ten periods 0–9, next chapter reached, 0ms observed stall and 15 ED calls.
- Voice preview cancel/restart played in 6.539s (warm installed assets).
- Very short family book played in 2.897s: below 12s watermark, no deadlock.

This is meaningful improvement in the tested scenario. No battery, thermal, physical Moto G84, or all-six claim from this single diagnostic.

## Release gate

`delivery/nocturne-181-playback` builds a signed full 181 APK based on 178, versionName 0.21.1; verify **all** asset CRCs/sizes (including 57 backgrounds and six profiles) identical, support arm64/armv7 and native x86_64 for QA. Verify update from published 178 and retained data on Android 14/15. On API35 require all six voices actual chapter progression, previews, no hidden ED fallback; also 1.5x Choni, explicit chapter prepare and short/cancel tests. Publish only after all gates pass; exact downloaded release checksum and cmp. No direct Chatterbox HD in this release: that separate experimental path remains too slow and unapproved.

## Final gate status (2026-12-29 UTC)

**Release held, not published.** Exact candidate SHA-256 `850ef0561ef9f219c49b41c1b2875e4190413aa429f2aa7b622de3658f59f763`; same signed application bytes in both runs, 217 identical nonempty asset CRC/size entries against 178 including six E+D profiles and 57 backgrounds. Signature retained; installation over 178 and a persistence sentinel passed on both emulators. The test-harness fix did not alter app bytes.

- [First gate 52631355138](https://github.com/namelessamnesia/apphub/actions/runs/52631355138): all six API35 actual book tests passed; Choni at 1.5x started 14.236s, no stall. API34 Choni started 38.537s, no stall. Preview harness failed before synthesis due to requesting the display name before profiles initialized. Publish correctly skipped.
- [Corrected gate 52634200793](https://github.com/namelessamnesia/apphub/actions/runs/52634200793), commit `ac4f846dd8d16d4b2dc4399b2b966d3eb2e23542`.
  - [Android 15 job](https://github.com/namelessamnesia/apphub/actions/runs/52634200793/job/162883018012): 16/16 scenarios passed, all six true family voices read through the next chapter and actual UI previews succeeded, Choni 1.5x first 14.229s, max stall 0, explicit chapter prepare 3.843s (short fixture), cancellation/restart 5.859s, tiny book 2.881s, no unexpected ED fallback.
  - [Android 14 job](https://github.com/namelessamnesia/apphub/actions/runs/52634200793/job/162883017971): Choni actual book started 56.559s, reached next chapter (15 ED calls) but stalled 17.706s; required maximum is 2s, so **failed**. Preview started 9.515s; cancel/restart 7.643s and short book 3.957s passed. First ED asset extraction 13.297s, initial native ED inference 5.517/10.729s, second segment 16.069s for 6.060s speech, later render sped up. Variable compute load exposes a real remaining throughput/buffering risk, not a harness issue. The fixed 12s prebuffer cannot guarantee no interruption when synthesis runs slower than real time.
  - Publish skipped as intended, no new release. Do not distribute this candidate as verified or confuse it with direct Chatterbox.

Next technical direction: a production-grade throughput-aware pre-render/reserve with visible completed fragments/time and user-controlled cancellation, explicit choice to wait for prepared audio on slow devices, and a faster model that retains the approved voice quality. Measure real sustained RTF with long/chapter/roles and thermal tests on physical ARM64 Android before promising uninterrupted instant listening; preserve 60s startup and 2s stall goals for standard real-time mode. Do not silently change voice, speed, model, or weaken failed gate. Existing manual older voice mode/chapter prepare may help but are not full fixes. A physical-device log is still needed to determine performance on Moto G84; no user-device measurement or fully verified new APK exists.
