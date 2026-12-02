# Third-party licenses

This project is © 2026 Phan Kim Phụng, all rights reserved (see [LICENSE](LICENSE)). That license covers only the
project's own code. The third-party components below keep their own copyright and license; they are **not** covered
by the project's LICENSE. This list is a good-faith summary and may not name every transitive dependency; run
`./gradlew app:dependencies` (Android) or `npm ls` (web) for the exact tree.

| Component | License | Copyright holder |
|---|---|---|
| AndroidX (activity-compose, core-ktx), Jetpack Compose (ui, foundation, material3, material-icons-extended) | Apache-2.0 | The Android Open Source Project / Google |
| kotlinx-coroutines-android 1.8.1, Kotlin standard library | Apache-2.0 | JetBrains s.r.o. |
| MapLibre Native for Android 11.8.0 | BSD-2-Clause (see below) | MapLibre contributors; portions Mapbox |
| Gradle Wrapper (gradlew, gradle-wrapper.jar) | Apache-2.0 | Gradle, Inc. |

Apache-2.0: full text in [LICENSES/Apache-2.0.txt](LICENSES/Apache-2.0.txt). Licensed under the Apache License, Version 2.0; you may not use these files except in compliance with the License. Software is distributed on an "AS IS" BASIS, without warranties or conditions of any kind.

## BSD-2-Clause (MapLibre Native)

```
BSD 2-Clause License

Copyright (c) MapLibre contributors. Portions Copyright (c) Mapbox. Refer to the upstream project LICENSE for the exact notice.

Redistribution and use in source and binary forms, with or without modification, are permitted provided that the
following conditions are met:

1. Redistributions of source code must retain the above copyright notice, this list of conditions and the following
   disclaimer.
2. Redistributions in binary form must reproduce the above copyright notice, this list of conditions and the following
   disclaimer in the documentation and/or other materials provided with the distribution.

THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS" AND ANY EXPRESS OR IMPLIED WARRANTIES,
INCLUDING, BUT NOT LIMITED TO, THE IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE
DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT HOLDER OR CONTRIBUTORS BE LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL,
SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR
SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND ON ANY THEORY OF LIABILITY,
WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE OF
THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
```

## External services (not bundled)

The app calls the services below over the network. No code or data from them is bundled; use is subject to each
provider's own terms, and API keys are supplied by the user where required.

- Map data © OpenStreetMap contributors (ODbL, https://www.openstreetmap.org/copyright); OSM raster tiles, Nominatim, Overpass; OSRM routing
- Map tiles © MapTiler (https://www.maptiler.com/copyright/); Goong (tiles, routing, geocoding)
- Open-Meteo (weather)
- Google Gemini / Google Maps, OpenRouter, NVIDIA API (optional, user-supplied keys)
- ipwho.is, ipapi.co (approximate location)
