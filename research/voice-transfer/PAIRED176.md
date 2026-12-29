# Build 176 · paired consonant and pronoun probes

Private, local evaluation of [build 176](PRIVATE176.md). No speech recordings, voice parameters or personal APK in Git. Stable release unchanged.

The Android [role and startup run](https://github.com/namelessamnesia/apphub/actions/runs/52424044354) passed all four cases using neutral fixtures. The desktop run below used the actual six banks from the signed private APK. Reassembled APK SHA-256 `5e24f0f9ce4fa888b8e5d534db09cad5497ee4cb3cad0ae0da60860b2baa8ec7`, 905456385 bytes, 57 nonempty backgrounds, six slots. CRC and ED model+bank checksum passed. A local browser join with size and hash verification produced the same file in desktop Chromium. No physical ARM playback.

## Matched signals

Run in private scratch. Follow [ED](ED.md) for dependencies. Use the trusted APK's Silero ru.ptl and ru.json and its ED graph, profiles and slot0 through slot5. The desktop source here uses the [ed_calibration.py](ed_calibration.py) letter controls and manually marked stress, not the app's normalizer. Keep the original source for each actor, regardless of target slot. Add these prompts in order after index 7.

```python
new += [
    "т+ы усл+ышал, к+ак скрипн+ул зам+ок и пог+ас св+ет?",
    "он откр+ыл окн+о и присл+ушался.",
    "+он откр+ыл окн+о и присл+ушался.",
    "когд+а стих д+ождь, л+ена нашл+а на крыльц+е м+окрый ш+арф и пов+есила ег+о суш+иться на ш+ест.",
    "когд+а на пл+ощади проб+ило д+евять, он останов+ился у витр+ины, пров+ерил карм+аны и т+олько тогд+а п+онял, что ост+авил св+ой бил+ет на скамь+е у вх+ода в п+арк.",
    "+" + new[4],
]
```

For each index 3–12 and slot use the exact same mono 22050 Hz x for both branches. Repeat [ed_long_check.py](ed_long_check.py) inference with that index and the corresponding bank. Preserve its shaped, resampled and length-matched float y. Run the app's Kotlin EdEndings.restore(x, y.copyOf()) on a copy to get z. Index 13 is a separate follow-up to 4. The post-filter alone never changes sample count. Use [measure.py](measure.py) compare and tail, [recog.py](recog.py) Vosk small RU 0.22, and its word-level edit distance on x/y/z. Reuse an ASR result for byte-identical signals. Input to ASR is scaled and clipped by recog.py. Check final playback gain separately.

For an isolated expressive utterance, pass y and z through the original JVM functions ProfileAudio.balance, NarratorPacing.edges, NarratorPacing.apply (style 1, slot pause), ProfileAudio.normalize then wave. Check mono PCM16, peak and length again. This includes pause padding. Source rendering, interpolation and block overlap here are desktop approximations. No claim that these WAVs are bit-identical to phone output.

## Results

Six slots × ten conditions, 612 word instances. Two source actors reused across slots, including a matched stress contrast, so samples are not independent. The full table pools screening and follow-up prompts. See per-prompt results below.

|Branch|Median F0 residual, semitones|Median voicing disagreement|Median final high-band deviation, dB|Vosk word edits|Wrong last words|
|---|---:|---:|---:|---:|---:|
|Silero x|0|0|0|55|0|
|E+D y|0.773|7.20%|2.991|61|0|
|E+D with EdEndings z|0.773|7.20%|2.780|60|0|

On «Где твой плащ?» the last 120 ms high-band deviation moved from median 4.344 to 1.626 dB, toward the source on all six. Before and after in the final WAV all six retained the expected words under Vosk. On «снег» the median stayed 2.706 dB, with five identical waveforms. Across all conditions the deviation shrank in 27, grew in 28 and was unchanged in 5, counting even tiny changes. No evidence for general elimination of swallowed consonants. One word edit difference is inconclusive.

Four raw converted signals exceeded unity before passage gain. All 120 final WAVs passed the peak check at 0.921. The median pitch result did not improve. Pacing and edge handling can change the final padded length even at identical converter sample counts. The largest change was +104.76 ms on the «шест» prompt. Inspect the last-active-frame threshold and quiet release before changing the pacing algorithm. All six long prompts crossed the 6 s block boundary, ending in «парк». Vosk confused «он остановился» in the middle. On «когда стих дождь» there were 19 edits across 90 words, including merged «шарф и». ASR can make these errors on the source itself.

### Pronoun onset

A separate Silero input was required to test stress. With «он открыл окно и прислушался» versus «+он открыл окно и прислушался» the z branch gave 9 versus 0 word edits over 30 words. In the separate final WAV recognition, the expected first two words went from 0/6 to 6/6. With «он открыл блокнот и прочитал вслух последнюю строчку» (4 vs 13), z went from 16 to 2 edits over 48 words. The most persistent ambiguity was «блокнот и» vs «блокноты». The median high-band deviation on that second pair increased from 1.92 to 2.09 dB and the median F0 residual from 0.747 to 0.758 semitones. These are different source waveforms. Do not infer a universal gain or force every pronoun to carry stress. Seek listening feedback on the neutral paired prompts before changing the reading defaults. Independent human naturalness and speaker likeness have not been tested.

## Candidate for review

For an isolated text trial only, apply the following diff to ReadingContext.kt in a temporary directory. Compile with the test below and run the resulting jar. The 13 positive and negative cases passed twice (idempotence), plus a locked entry. The existing initial «я» rule is unchanged. In production the affected source actor, emphasis and book context may differ. Check contrastive stress by ear before enabling this in the app. The following code is not active in the installed 176 build.

```diff
--- a/nocturne-books/src/main/java/app/nocturne/books/ReadingContext.kt
+++ b/nocturne-books/src/main/java/app/nocturne/books/ReadingContext.kt
@@ -85,6 +85,10 @@
                     else -> w
                 }
                 // Isolated initial «я» often collapses into the next vowel in Silero.
+                // Trial limited to the tested onset. No contrastive stress after a comma.
+                "он" -> if ((previous==null || previous in listOf(".","!","?","…")) &&
+                    next=="открыл" && text.substring(m.range.last+1,words[i].range.first).isBlank())
+                    "+он" else w
                 "я" -> if(previous==null || previous in listOf(".","!","?","…",":")) "+я" else w
                 "города" -> when(previous) {
                     "из","около","вокруг","возле","центре","центр","окраине","краю","этого","старого","родного","нашего","жители","жителей","мэр","улицы","пределами" -> "г+орода"
```

```kotlin
package app.nocturne.books
fun main() {
 val cases=listOf(
 "он открыл окно." to "+он открыл окно.",
 "он откр+ыл блокнот." to "+он откр+ыл блокнот.",
 "тихо! он открыл дверь." to "тихо! +он открыл дверь.",
 "тут он открыл дверь." to "тут он открыл дверь.",
 "он открылся." to "он открылся.",
 "он — открыл?" to "он — открыл?",
 "он, открыл?" to "он, открыл?",
 "он остановился." to "он остановился.",
 "она открыла окно." to "она открыла окно.",
 "+он открыл окно." to "+он открыл окно.",
 "стоит ли там, у окна, ждать до утра?" to "ст+оит ли там, у окна, ждать до утра?",
 "стоит ли у двери охранник?" to "сто+ит ли у двери охранник?",
 "стоит ли он рядом? пора ждать." to "сто+ит ли он рядом? пора ждать.")
 for((input,expected) in cases) {
  val actual=ReadingContext.apply(input)
  check(actual==expected) {actual}
  check(ReadingContext.apply(actual)==actual)
 }
 check(ReadingContext.apply("он открыл",setOf("он"))=="он открыл")
 println("passed ${cases.size} cases twice plus locked override")
}
```
