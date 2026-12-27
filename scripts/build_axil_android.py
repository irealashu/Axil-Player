"""Builds dual-ABI Axil Android JNI .so libraries using Axil Stage 10+.
Axil Stage 10 natively emits 16 KB-aligned ELF64 .so binaries with all 7 Bionic
section headers (.hash, .dynsym, .dynstr, .text, .dynamic, .shstrtab) and ARM64
x19-x25 register allocation — zero post-patching required."""
import os
import subprocess
import sys


def resolve_axilpkg():
    env_root = os.environ.get("AXIL_ROOT")
    candidates = []
    if env_root:
        candidates.append(os.path.join(env_root, "axil-lang", "tools", "axilpkg.py"))
        candidates.append(os.path.join(env_root, "tools", "axilpkg.py"))
    candidates.extend([
        os.path.join(".axil-compiler", "axil-lang", "tools", "axilpkg.py"),
        r"C:\Users\ASHUTOSH SINGH\GitHub\irealashu\Axil\axil-lang\tools\axilpkg.py",
    ])
    for c in candidates:
        if os.path.exists(c):
            return c
    raise FileNotFoundError(
        "Could not locate axilpkg.py. Set AXIL_ROOT to your irealashu/Axil checkout."
    )


AXILPKG_PY = resolve_axilpkg()
res = subprocess.run([sys.executable, AXILPKG_PY, "build-android", "."], check=False)
sys.exit(res.returncode)
