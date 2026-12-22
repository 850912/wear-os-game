# Third-party notices

## CN Wear Overlay

Wear OS compatibility layer for Chinese smartwatch devices (Xiaomi, OPPO, HUAWEI): provides Wear Compose rotary haptics fallback, stubs missing Google Wear SDK classes (`WearHapticFeedbackConstants`, `AmbientComponentState`) to prevent `ClassNotFoundException` / `NoClassDefFoundError` crashes, and guards `dynamic_color_theme_enabled` `SecurityException`.

- Project: CN Wear Overlay (`cc.star0.wear.lib:cnwearoverlay` 1.3.1)
- Author: Star-ZER0
- Source: https://github.com/Star-ZER0/cnwearoverlay
- License: Apache License 2.0 (with LLVM Exceptions), https://www.apache.org/licenses/LICENSE-2.0

## chesslib

International chess rules use `chesslib` 1.3.4 by Ben-Hur Carlos Vieira Langoni Junior.

- Source: https://github.com/bhlangonijr/chesslib
- License: Apache License 2.0, https://www.apache.org/licenses/LICENSE-2.0
- The dependency includes its upstream license and notices. No upstream source is modified.

## AndroidX / Jetpack & Wear Compose

Uses Google AndroidX / Jetpack libraries (`androidx.wear.compose:compose-material3`, `compose-foundation`, `compose-material-core`, `androidx.activity:activity-compose`, `androidx.wear:wear-remote-interactions`, `androidx.profileinstaller:profileinstaller`).

- Source: https://developer.android.com/jetpack/androidx
- License: Apache License 2.0, https://www.apache.org/licenses/LICENSE-2.0

## 2048

The Wear OS 2048 renderer intentionally ports the visual palette, score presentation, tile movement timing, appear animation and merge-pop behavior of the original **2048** project while keeping the game engine/rendering native for Wear OS performance.

- Project: 2048
- Author: Gabriele Cirulli and contributors
- Source: https://github.com/gabrielecirulli/2048
- License: MIT License

### Upstream license

The MIT License (MIT)

Copyright (c) 2014 Gabriele Cirulli

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in
all copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN
THE SOFTWARE.

## JUnit 4 (Unit Tests)

Unit tests use `junit:junit:4.13.2`.

- Source: https://junit.org/junit4/
- License: Eclipse Public License 1.0 (EPL-1.0), https://www.eclipse.org/legal/epl-v10.html
