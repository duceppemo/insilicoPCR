# Third-party notices

The portable releases of insilicoPCR bundle the programs and libraries below. Each is distributed under
its own license, whose text is in `third_party/` (or, for the Java runtime, in `runtime/*/jdk/legal/`).
insilicoPCR itself is under the GNU General Public License, version 3 or later (`LICENSE`); releases up to 1.x
were under the MIT License.

Its melting-temperature code (`ca.canada.inspection.thermo`) is a Java port of Primer3's `thal.c`
(Primer3 2.6.1, https://github.com/primer3-org/primer3), copyright (c) 1996-2022 Whitehead Institute
for Biomedical Research, Steve Rozen, Andreas Untergasser, Helen Skaletsky, Triinu Koressaar, Maido Remm and
others, under the GNU General Public License version 2 or (at your option) any later version. The ported files
keep that notice. Primer3's thermodynamic parameter tables (`src/primer3_config/`, same copyright and license)
are bundled unchanged in `src/main/resources/thermo/primer3_config/`.

| Component | Version | Used for | License | Text | Source |
|---|---|---|---|---|---|
| BBTools (BBDuk, BBMerge, Tadpole) | 40.06 | baiting, merging and assembling reads (FASTQ input) | BSD-style license of the Lawrence Berkeley National Laboratory | `third_party/BBTools/license.txt` | https://sourceforge.net/projects/bbmap/ |
| OpenJFX (JavaFX base, controls, graphics) | 27.0.1 | the application's window and the synthetic gel | GNU General Public License version 2, with the Classpath Exception; third-party components of javafx.graphics under their own licenses | `third_party/OpenJFX/` (`LICENSE`, `ASSEMBLY_EXCEPTION`, `ADDITIONAL_LICENSE_INFO`, `javafx.graphics/*.md`) | https://github.com/openjdk/jfx27u/tree/27.0.1-ga |
| Eclipse Temurin JDK (OpenJDK) | 25 (LTS) | the Java runtime the launchers use | GNU General Public License version 2, with the Classpath Exception; third-party components under their own licenses | `runtime/linux/jdk/legal/`, `runtime/windows/jdk/legal/` | https://adoptium.net/ |
| Apache Commons CLI | 1.8.0 | the command line | Apache License 2.0 | `META-INF/LICENSE.txt` and `NOTICE.txt` inside `lib/commons-cli-1.8.0.jar` | https://commons.apache.org/proper/commons-cli/ |

The Classpath Exception lets insilicoPCR, under its own license, be linked with OpenJFX and the OpenJDK
class libraries. The source of each component is at the address given.
