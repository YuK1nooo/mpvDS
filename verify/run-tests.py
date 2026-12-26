#!/usr/bin/env python3
"""Portable regression entry for mpvDS.

Compiles and runs the pure-Kotlin DuoPolicyTest using the Kotlin compiler that
ships inside the Gradle distribution, then runs the static checks.

Requirements:
  * JDK 17+ (JAVA_HOME/bin/java, or java on PATH)
  * A Gradle distribution with lib/kotlin-compiler-embeddable*.jar and
    lib/kotlin-stdlib-*.jar plus lib/kotlinx-coroutines-core-jvm-*.jar. Locate order:
      - --gradle-home <dir> or GRADLE_HOME (contains lib/)
      - GRADLE_USER_HOME/wrapper/dists/gradle-*/**/gradle-*/lib
      - GRADLE_HOME env var
  * Python 3.10+ (this script)

Usage:
  python verify/run-tests.py [--gradle-home PATH] [--java PATH]
"""
from __future__ import annotations

import argparse
import glob
import os
import shutil
import subprocess
import sys
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
SOURCES = [
    ROOT / "app/src/main/java/app/gyrolet/mpvrx/ui/player/MusicLid.kt",
    ROOT / "app/src/main/java/app/gyrolet/mpvrx/utils/permission/StorageRoutes.kt",
    ROOT / "app/src/main/java/app/gyrolet/mpvrx/ui/player/DuoPolicy.kt",
    ROOT / "app/src/main/java/app/gyrolet/mpvrx/ui/player/DuoInput.kt",
    ROOT / "app/src/main/java/app/gyrolet/mpvrx/ui/player/DuoViewport.kt",
    ROOT / "app/src/main/java/app/gyrolet/mpvrx/ui/browser/filesystem/DirectoryLoadSequence.kt",
    ROOT / "verify/DuoPolicyTest.kt",
]
MAIN_CLASS = "app.gyrolet.mpvrx.ui.player.DuoPolicyTestKt"


def find_java(override: str | None) -> str:
    if override:
        return override
    java_home = os.environ.get("JAVA_HOME")
    if java_home:
        candidate = Path(java_home) / "bin" / ("java.exe" if os.name == "nt" else "java")
        if candidate.exists():
            return str(candidate)
    found = shutil.which("java")
    if not found:
        sys.exit("java not found; set JAVA_HOME or pass --java")
    return found


def find_kotlin_lib(gradle_home: str | None) -> Path:
    candidates: list[Path] = []
    if gradle_home:
        candidates.append(Path(gradle_home))
    if os.environ.get("GRADLE_HOME"):
        candidates.append(Path(os.environ["GRADLE_HOME"]))
    gradle_user_home = Path(os.environ.get("GRADLE_USER_HOME", Path.home() / ".gradle"))
    dists = gradle_user_home / "wrapper" / "dists"
    if dists.exists():
        for pattern in ("gradle-*/**/gradle-*/lib", "gradle-*/**/lib"):
            candidates.extend(Path(p) for p in glob.glob(str(dists / pattern), recursive=True))
    for path in candidates:
        lib = path / "lib" if (path / "lib").is_dir() else path
        if not lib.is_dir():
            continue
        if glob.glob(str(lib / "kotlin-compiler-embeddable*.jar")) or list(lib.glob("kotlin-compiler-embeddable*.jar")):
            return lib
    sys.exit(
        "Kotlin compiler jars not found. Download the Gradle distribution first "
        "(e.g. run ./gradlew --version) or pass --gradle-home <gradle dir containing lib/>."
    )


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--java")
    parser.add_argument("--gradle-home")
    args = parser.parse_args()

    java = find_java(args.java)
    lib = find_kotlin_lib(args.gradle_home)
    stdlib = sorted(lib.glob("kotlin-stdlib-*.jar"))
    if not stdlib:
        sys.exit(f"kotlin-stdlib jar not found in {lib}")
    coroutines = sorted(lib.glob("kotlinx-coroutines-core-jvm-*.jar"))
    if not coroutines:
        sys.exit(f"kotlinx-coroutines-core-jvm jar not found in {lib}")
    classpath = os.pathsep.join(map(str, (stdlib[0], coroutines[0])))
    missing = [str(s) for s in SOURCES if not s.exists()]
    if missing:
        sys.exit("missing test sources:\n  " + "\n  ".join(missing))

    out_dir = Path(tempfile.mkdtemp(prefix="mpvrx-duo-tests-"))
    jar = out_dir / "duo-tests.jar"
    compile_cmd = [
        java, "-cp", str(lib / "*"),
        "org.jetbrains.kotlin.cli.jvm.K2JVMCompiler",
        "-no-stdlib", "-no-reflect",
        "-classpath", classpath,
        *[str(s) for s in SOURCES],
        "-d", str(jar),
    ]
    print("Compiling DuoPolicyTest with", lib)
    result = subprocess.run(compile_cmd)
    if result.returncode != 0:
        return result.returncode
    run_result = subprocess.run([java, "-cp", f"{jar}{os.pathsep}{classpath}", MAIN_CLASS])
    if run_result.returncode != 0:
        return run_result.returncode

    # Static wiring checks for the v0.2.17 lid-audio work: pure counters are not enough.
    wiring = {
        "app/src/main/java/app/gyrolet/mpvrx/ui/player/controls/AudioPlayerControls.kt": [
            "LidAudioPowerPerf.onProgressUpdate(LidAudioWindowKind.UPPER)",
            "DuoMusicBridge.upperVisualizerRequested",
            "rememberAudioVisualizerFeatures(isPlaying, volumeScale, visualizerConsumersVisible)",
            "enabled = isPlaying && visualizerActive,",
            "LidAudioPowerPerf.onVolumeInitialSync()",
            "LidAudioPowerPerf.onVolumeEvent()",
            "b.publishArtwork(albumArtBitmap, duoTrackKey, duoTrackSeq)",
            "waveSheetOpen = isSheetOpen || !windowRenderVisible",
        ],
        "app/src/main/java/app/gyrolet/mpvrx/ui/player/controls/DuoConsole.kt": [
            "LidAudioPowerPerf.onVolumePoll()",
            "LidAudioPowerPerf.onVolumeInitialSync()",
            "LidAudioPowerPerf.onProgressUpdate(LidAudioWindowKind.LOWER)",
        ],
        "app/src/main/java/app/gyrolet/mpvrx/ui/player/DuoMusicBridge.kt": [
            "shouldRequestDuoUpperVisualizer(",
            "if (!matches(expectedTrackId, expectedSeq)) return",
            "artworkTrackId = expectedTrackId",
        ],
        "app/src/main/java/app/gyrolet/mpvrx/ui/player/controls/DuoMusicUpperScreen.kt": [
            "DuoMusicBridge.upperVisualizerRequested &&",
            "isPlaying = isPlaying",
        ],
        "app/src/main/java/app/gyrolet/mpvrx/ui/player/visualizer/BlobComposable.kt": [
            "rememberLidAudioVisualizerPhase(isPlaying, isSheetOpen)",
            "GLSurfaceView.RENDERMODE_CONTINUOUSLY",
            "GLSurfaceView.RENDERMODE_WHEN_DIRTY",
            "LidAudioPowerPerf.onDecayFrame()",
        ],
        "app/src/main/java/app/gyrolet/mpvrx/ui/player/visualizer/VisualizerTextureView.kt": [
            "LidAudioPowerPerf.onGlFrame()",
            "isWindowRenderVisible(this) && renderMode == GLSurfaceView.RENDERMODE_CONTINUOUSLY",
        ],
        "app/src/main/java/app/gyrolet/mpvrx/ui/player/visualizer/CuboidComposable.kt": [
            "rememberLidAudioVisualizerPhase(isPlaying, isSheetOpen)",
            "LidAudioPowerPerf.onFrame()",
        ],
        "app/src/main/java/app/gyrolet/mpvrx/ui/player/visualizer/OneUiWaveVisualizer.kt": [
            "rememberLidAudioVisualizerPhase(isPlaying, isSheetOpen)",
            "LidAudioPowerPerf.onFrame()",
        ],
        "app/src/main/java/app/gyrolet/mpvrx/ui/player/MediaPlaybackService.kt": [
            "LidAudioPowerPerf.onWakeLockAcquired(LidAudioWakeLockKind.EXTERNAL_DISPLAY",
            "LidAudioPowerPerf.onWakeLockReleased(LidAudioWakeLockKind.EXTERNAL_DISPLAY",
            "LidAudioPowerPerf.onWakeLockAcquired(LidAudioWakeLockKind.BACKGROUND_PLAYBACK",
            "LidAudioPowerPerf.onWakeLockReleased(LidAudioWakeLockKind.BACKGROUND_PLAYBACK",
        ],
        "app/src/main/java/app/gyrolet/mpvrx/ui/player/LidAudioVisibility.kt": [
            "LidAudioPowerPerf.onWindowVisibility(",
            "LidAudioPowerPerf.onWindowRemoved(token, SystemClock.uptimeMillis())",
            "onUpdate?.invoke()",
        ],
    }
    missing: list[str] = []
    for rel, snippets in wiring.items():
        text = (ROOT / rel).read_text(encoding="utf8")
        for snippet in snippets:
            if snippet not in text:
                missing.append(f"{rel}: missing {snippet!r}")
    lower_update = "onUpdate = { LidAudioPowerPerf.onProgressUpdate(LidAudioWindowKind.LOWER) }"
    for rel, expected in (
        ("app/src/main/java/app/gyrolet/mpvrx/ui/player/controls/AudioPlayerControls.kt", 4),
        ("app/src/main/java/app/gyrolet/mpvrx/ui/player/controls/DuoConsole.kt", 3),
    ):
        text = (ROOT / rel).read_text(encoding="utf8")
        marker = ".precisePosition.collectAsStateRenderVisible("
        starts = []
        at = text.find(marker)
        while at >= 0:
            starts.append(at)
            at = text.find(marker, at + 1)
        if len(starts) != expected:
            missing.append(f"{rel}: expected {expected} precisePosition collectors, found {len(starts)}")
        for start in starts:
            if lower_update not in text[start : start + 400]:
                missing.append(f"{rel}: precisePosition collector at offset {start} lacks LOWER onUpdate")
    if missing:
        print("FAIL: v0.2.17 lid-audio wiring checks:")
        for item in missing:
            print("  " + item)
        return 1
    print("PASS: v0.2.17 lid-audio real call-site wiring (7 progress collectors, capture, GL, counters, wake locks)")

    env = dict(os.environ)
    env.setdefault("PYTHONUTF8", "1")
    for check in ("verify/architecture.py", "verify/DuoDialogCheck.py"):
        print(f"\n== {check} ==")
        rc = subprocess.run([sys.executable, str(ROOT / "verify" / Path(check).name)], env=env).returncode
        if rc != 0:
            return rc

    if not os.environ.get("KEEP_TEST_OUTPUT"):
        shutil.rmtree(out_dir, ignore_errors=True)
    print("\nPASS: DuoPolicyTest + architecture.py + DuoDialogCheck.py")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
