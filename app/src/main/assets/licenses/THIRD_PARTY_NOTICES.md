# Third-party notices and licensing scope

## PhiView source license

The original application source code written for PhiView is licensed under
**GNU Affero General Public License v3.0 only (AGPL-3.0-only)**. The complete
license text is in [`LICENSE`](LICENSE) and is also copied to
[`LICENSES/AGPL-3.0.txt`](LICENSES/AGPL-3.0.txt).

The PhiView license does **not** automatically relicense third-party libraries,
fonts, datasets, artwork, audio, or other bundled resources. Keep each item's
copyright and license notices with that item.

## Third-party software and fonts

| Component | Use | License | Notice/source |
| --- | --- | --- | --- |
| AndroidX, Jetpack Compose, Material3 | Android UI/runtime | Apache-2.0 | Google LLC; <https://developer.android.com/jetpack> |
| Kotlin standard library, kotlinx.coroutines | Language/runtime | Apache-2.0 | JetBrains; <https://kotlinlang.org/> |
| Miuix | UI components | Apache-2.0 | Yukonga; <https://github.com/Yukonga/miuix> |
| Kyant Backdrop and Shapes | Backdrop sampling and shapes | Apache-2.0 | kyant0; <https://github.com/Kyant0/AndroidLiquidGlass> |
| ZXing Core | QR generation | Apache-2.0 | ZXing authors; <https://github.com/zxing/zxing> |
| Guava ListenableFuture | AndroidX transitive compatibility dependency | Apache-2.0 | Google LLC; <https://github.com/google/guava> |
| Saira | Bundled font | SIL OFL-1.1 | Omnibus-Type; copyright/license notice is in `app/src/main/res/raw/saira_ofl.txt` |
| JUnit 4 | Unit tests only; not a runtime dependency | EPL-1.0 | JUnit contributors; <https://junit.org/junit4/> |

Copies of Apache-2.0, EPL-1.0, and OFL-1.1 are in [`LICENSES/`](LICENSES/).
The Android package also carries these texts under
`app/src/main/assets/licenses/`. Dependency versions are pinned in
`app/build.gradle.kts`; re-check transitive dependencies when that file changes.

## Upstream GPL-3.0 references and data

The following projects identify themselves as GPL-3.0; this repository
acknowledges them as implementation references and/or data sources:

| Project | Referenced area | Upstream |
| --- | --- | --- |
| Catrong/phi-plugin | Save parsing, chart tags, and song data references | <https://github.com/Catrong/phi-plugin> |
| 7aGiven/PhigrosLibrary | Save format and parser reference | <https://github.com/7aGiven/PhigrosLibrary> |
| 7aGiven/Phigros_Resource | Official chart JSON used by the online chart-preview feature | <https://github.com/7aGiven/Phigros_Resource> |
| lchzh3473/sim-phi | Judge-line movement/rotation and chart-position algorithm reference | <https://github.com/lchzh3473/sim-phi> |

The GPL-3.0 license text is included in `LICENSES/GPL-3.0.txt` and in the
Android assets. This notice records upstream declarations; it is not a
file-by-file provenance audit. If code or data is copied or adapted from an
upstream project, preserve its original copyright/license notices and satisfy
the terms that apply to that material. GPL-3.0 and AGPL-3.0 have a compatible
combination path, but that does not remove either license's obligations. An
upstream repository's GPL declaration also does not by itself prove that
third-party Phigros artwork, audio, or game-extracted data in that repository
was cleared by its original rightsholders for redistribution.

## Game assets and other content that is not covered by AGPL

This repository and its Android package currently contain or use Phigros/game
content, including official-looking note/rank artwork, hit sounds and effect
frames, avatars, song/chart metadata, and remotely loaded jacket art. Some
cover-image repositories used as mirrors do not declare a clear redistribution
license. These files are **not made open source by the PhiView AGPL license**,
and this repository does not claim that its acknowledgement is permission to
copy or redistribute them.

Relevant locations include:

- `app/src/main/res/drawable-nodpi/note_*.png` and `rank_*.png`
- `app/src/main/res/raw/hit_*.wav`, `chart_meta.json`, `chart_notes.json`,
  `songinfo.tsv`, and `spinfo.json`
- `app/src/main/assets/avatars/` and `app/src/main/assets/hitfx/`
- Runtime jacket sources listed in `app/src/main/java/com/phigros/query/data/CoverRepository.kt`

Pigeon Games' **2026 third-party project guidelines** state that, absent
authorization, third-party tools must not bundle, repackage, or distribute
protected Phigros game resources, artwork, audio, UI artwork, and similar
content; music and jacket art may also belong to separate rightsholders:
<https://www.bilibili.com/opus/1243010548197490696> (published 2026-09-01).
Before distributing a source archive or APK containing these assets, obtain and
document the necessary written permissions, or remove/replace the affected
content with assets that have an appropriate redistribution license.

This notice is an attribution and scope record, **not legal advice, a warranty,
or a grant of rights**. The project is unofficial and has no affiliation with
Pigeon Games or TapTap.
