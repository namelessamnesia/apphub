# Android build 173 • 9154cfe

[APK job](https://github.com/namelessamnesia/apphub/actions/runs/52393699685) verified 57 backgrounds, three bundled family profiles, package app.nocturne.debug, signature matching build 172, 547002476 bytes. SHA-256 4131a4925ffecbd52fe06e2bd77db01489b08cfe1a08a5b3ba0bdac2d8295d02. No stable release replaced.

The baseline QA replay 52362509865 reproduced a paused old media ID for 120 s after the second item was imported even with a deterministic fixture. The old sequence ran a reading-only handoff before deferring the listening request to a recomposition. The fix captures intent in the initiating coroutine and opens the new queue directly while resumed. This tests the sequence as a unit, without isolating which internal callback failed.

[Android API 34 emulator](https://github.com/namelessamnesia/apphub/actions/runs/52393699733) passed the paused-book transition for both a synthetic QA-only local fixture and live Flibusta /b/249311/fb2/opds URL. The actual player was playing the matching media ID. This does not guarantee live search availability. Five-slot extension was installed, reloaded and rendered through FamilyProfiles and Speech using two neutral test additions. This does not test the system document picker, private user files or iOS. Continuous dialogue covered all eight first-chapter periods, the next chapter, reserve hits, role toggle and seek. Full vs soft rendered duration drift 9 ms.

## Private desktop listening probes

Use the same local APK assets and Python dependencies as REGISTER-TRIAL.md, plus Vosk and vosk-model-small-ru-0.22 in the working folder. Set PYTHONPATH to include nocturne-books for metrics.py. Run contour.py and dialogue.py privately. Do not commit audio. Manual stress, simplified controls and full-utterance conversion are desktop approximations.

All four renders share one source waveform of 190457 samples at 22050 Hz. Median absolute pitch discrepancy in semitones vs source / median residual after subtracting the register shift / voicing disagreement / level envelope correlation / cosine to bundled target:

* Source 0 / 0 / 0 / 1 / .576
* Full 1.559 / .464 / .066 / .963 / .848
* Soft 1.134 / .411 / .066 / .970 / .769
* Relative contour restoration with PSOLA and transient selection 1.549 / .099 / .051 / .950 / .783

The experimental path better tracks relative pitch but loses envelope correlation and does not fix all recognition errors. It stays out of the APK. Vosk recovered the last word свет across variants. On WAV it rendered я as и after conversion, but a separate MP3 decode also did so on source. This is inconclusive. No human evaluation of the new probes. Dialogue uses four fixed-RMS utterances with 290, 390 and 340 ms inserted gaps. Encoded segment levels within 0.1 dB. This montage is separate from the Android sequential player regression.
