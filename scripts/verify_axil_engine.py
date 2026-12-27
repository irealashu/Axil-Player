"""Verifies both Android ELF64 .so binaries (arm64-v8a + x86_64) and optionally
executes native Axil functional tests (Windows or Linux x86_64)."""
import os
import struct
import subprocess
import sys
import tempfile


def resolve_axil_src():
    env_root = os.environ.get("AXIL_ROOT")
    candidates = []
    if env_root:
        candidates.append(os.path.join(env_root, "axil-lang", "src"))
        candidates.append(os.path.join(env_root, "src"))
    candidates.extend([
        os.path.join(".axil-compiler", "axil-lang", "src"),
        r"C:\Users\ASHUTOSH SINGH\GitHub\irealashu\Axil\axil-lang\src",
    ])
    for c in candidates:
        if os.path.exists(os.path.join(c, "targets.py")):
            return c
    raise FileNotFoundError("Could not locate Axil src/targets.py. Set AXIL_ROOT.")


AXIL_SRC_DIR = resolve_axil_src()
AXILC_PY = os.path.join(AXIL_SRC_DIR, "axilc.py")
sys.path.insert(0, AXIL_SRC_DIR)
import targets  # noqa: E402

EXPECTED_FUNCS = [
    "classifyResolutionTier",
    "computeFrameBudgetUs",
    "computeAvSyncDecision",
    "computePlaybackHealthScore",
    "estimateBandwidthKbps",
    "selectDecoderMode",
    "computeSeekTargetMs",
    "computeAdaptiveSeekStepMs",
    "computeGestureLevel",
    "adjustSubtitlePtsMs",
    "computeEqBandMillibel",
    "computeHdrToneMapNits",
    "sniffContainerMagic",
    "hashMediaKey",
    "computeBitrateKbps",
    "computeScrubProgressPermille",
    "computeDisplayRefreshHz",
    "computeCacheWindowMs",
    "computeThumbnailDims",
]

# 1. Validate both 16KB-aligned Android .so ELF64 libraries
for abi, arch in (("arm64-v8a", "arm64"), ("x86_64", "x86_64")):
    so_path = os.path.join("app", "src", "main", "jniLibs", abi, "libaxil_video_engine.so")
    assert os.path.exists(so_path), f"Missing {so_path}"
    with open(so_path, "rb") as f:
        data = f.read()
    info = targets.validate_android_elf_so(data, arch=arch)
    assert info["page_align"] == 0x4000, f"{abi} not 16KB aligned!"
    e_shentsize, e_shnum, e_shstrndx = struct.unpack_from("<HHH", data, 58)
    assert e_shentsize == 64 and e_shnum == 7 and e_shstrndx == 6, (
        f"{abi} expected Stage 10 7-section Bionic ELF64, got shentsize={e_shentsize} shnum={e_shnum} shstrndx={e_shstrndx}"
    )
    if arch == "arm64":
        # Verify Stage 10 ARM64 x19/x20 register allocator save instruction
        assert struct.pack("<I", 0xA9BF53F3) in data, "arm64 missing x19/x20 regalloc frame!"
    exports = info["exports"]
    for fn in EXPECTED_FUNCS:
        jni_sym = f"Java_com_axil_vlcplayer_nativebridge_AxilVideoEngine_{fn}"
        assert fn in exports, f"{abi} missing C export {fn}"
        assert jni_sym in exports, f"{abi} missing JNI export {jni_sym}"
    print(f"[PASS] {abi}: {len(data)} bytes, 16KB aligned (0x4000), 7 Bionic sections, {len(EXPECTED_FUNCS)}/{len(EXPECTED_FUNCS)} JNI exports verified")

if "--elf-only" in sys.argv:
    sys.exit(0)

# 2. Functional execution test on host OS
with open(os.path.join("src", "main.axil"), "r", encoding="utf-8") as f:
    engine_src = f.read()

test_driver = engine_src + """
-> classifyResolutionTier(7680, 4320) | $
-> classifyResolutionTier(3840, 2160) | $
-> computeFrameBudgetUs(6000, 0) | $
-> computeFrameBudgetUs(6000, 1) | $
-> computeAvSyncDecision(100000, 100000, 16666, 2000) | $
-> selectDecoderMode(5, 1, 1, 1) | $
-> computeSeekTargetMs(5000, 60000, -10000) | $
-> computeEqBandMillibel(0, 1, 0) | $
-> sniffContainerMagic(0x1A, 0x45, 0xDF, 0xA3, 0, 0) | $
-> computeScrubProgressPermille(30000, 60000) | $
-> computeDisplayRefreshHz(6000, 120) | $
-> computeCacheWindowMs(5, 0, 80000) | $
"""

expected = ["5", "4", "16666", "15832", "0", "0", "0", "450", "1", "500", "120", "500"]
host_target = "windows-x86_64-native" if sys.platform == "win32" else "linux-x86_64"

with tempfile.TemporaryDirectory() as td:
    drv = os.path.join(td, "driver.axil")
    exe = os.path.join(td, "driver.exe" if sys.platform == "win32" else "driver")
    with open(drv, "w", encoding="utf-8") as f:
        f.write(test_driver)
    c = subprocess.run(
        [sys.executable, AXILC_PY, drv, "-o", exe, "--target", host_target, "-O2"],
        capture_output=True, text=True, timeout=30,
    )
    assert c.returncode == 0, f"Compile failed:\n{c.stderr}\n{c.stdout}"
    if sys.platform != "win32":
        os.chmod(exe, 0o755)
    r = subprocess.run([exe], capture_output=True, text=True, timeout=15)
    assert r.returncode == 0, f"Run failed: {r.returncode}\n{r.stderr}"
    got = [line.strip() for line in r.stdout.strip().splitlines() if line.strip()]
    assert got == expected, f"Mismatch!\nExpected: {expected}\nGot:      {got}"
    print(f"[PASS] Functional execution test ({host_target}): {len(expected)}/{len(expected)} assertions matched!")
