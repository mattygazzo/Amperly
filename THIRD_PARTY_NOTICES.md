# Third-party notices

Amperly itself is released under the [MIT License](LICENSE). The Android app (APK) bundles the following open-source libraries, all distributed under the **Apache License, Version 2.0** (full text in [`licenses/APACHE-2.0.txt`](licenses/APACHE-2.0.txt), also viewable in the app under *Settings → About → Open-source licenses*).

| Library | Copyright holder | License |
|---|---|---|
| AndroidX: Activity, Annotation, Arch Core, Collection, Compose (Runtime, UI, Foundation, Animation, Material, Material 3, Material Icons Extended), Core, Lifecycle, Room, SQLite, Security Crypto, Startup, Tracing, WorkManager and their transitive AndroidX modules | The Android Open Source Project | Apache-2.0 |
| OkHttp, Okio | Square, Inc. | Apache-2.0 |
| Kotlin standard library, kotlinx.coroutines, kotlinx.serialization, JetBrains annotations | JetBrains s.r.o. and Kotlin contributors | Apache-2.0 |
| Google Tink (via AndroidX Security Crypto) | Google LLC | Apache-2.0 |
| Gson, Guava ListenableFuture (transitive) | Google LLC | Apache-2.0 |

The material icons used in the UI come from the AndroidX Material Icons library (Apache-2.0). The launcher, notification and widget icons were drawn for this project.

The authoritative list of bundled libraries is the `releaseRuntimeClasspath` of the `app` module (`./gradlew :app:dependencies --configuration releaseRuntimeClasspath`), which is also submitted to GitHub's dependency graph on every push.

## Knowledge sources

API endpoints and request formats were learned from the open-source [renault-api](https://github.com/hacf-fr/renault-api) project (MIT License, © its contributors). No source code from that project is included; Amperly is an independent Kotlin implementation.

The Gigya and Kamereon API keys in `RenaultClient.kt` are the public client identifiers embedded in Renault's official app, as also published by renault-api. They are not secrets and do not grant access to any account.
