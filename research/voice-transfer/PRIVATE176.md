# Build 176 · all-in-one private variant

App code: [40d69dd](https://github.com/namelessamnesia/apphub/commit/40d69dd380f7fbd4d8ae4cc46ce40b153d301ca6). Public build [52424044304](https://github.com/namelessamnesia/apphub/actions/runs/52424044304), Android neutral-fixture check [52424044354](https://github.com/namelessamnesia/apphub/actions/runs/52424044354). The public APK does not contain the private E+D model/profile bundle.

The separate private build was compiled locally from the same app source with the six-profile E+D assets, validated asset checksum, and the already-present signing key. Gradle unit-test and assembly tasks passed using JDK 21, Gradle 8.9, Android SDK 35; 66 unit tests, zero failures. Three previously uncached AndroidX dependency JARs were downloaded from Google's official Maven repository and verified against the cached module SHA-256 metadata. Local repository settings only resolved those dependencies. Not a change to the production build logic.

APK validation: version code 176, app.nocturne.debug, ARM64 and ARMv7; certificate matches 175. 57 nonempty background files, six embedded E+D entries, complete E+D asset checksum verified; ZIP CRC passed. APK size 905,456,385 bytes. E+D runs on ARM64. Earlier voices remain available on the existing path. The private APK can be installed without importing a separate .ned. Preserve the private bundle and signing key; do not publish the private APK, reference recordings, retrieval banks, or profile vectors.

The local file exceeded Library's per-file limit, so it was delivered privately in two binary parts. The concatenation was verified against the original SHA-256. On Windows use the binary copy command in the folder containing both parts and install the resulting single APK. This is a delivery split, not a split-APK install.

No physical Android playback of the private combined APK performed. The separate emulator run uses synthetic stand-ins, not the private profiles. The experimental ending correction is narrow and not evidence of human-like speech, and E+D performance on a real phone remains open. Keep the legacy speech mode available and stable release unchanged.
