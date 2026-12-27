"""Builds dual-ABI Axil Android JNI .so libraries and appends a minimal ELF64
section header table ([0] SHT_NULL, [1] .shstrtab, [2] .dynstr, [3] .dynamic)
so Android 15/16 bionic linker loads libaxil_video_engine.so natively."""
import os
import struct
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
if res.returncode != 0:
    sys.exit(res.returncode)

SHSTRTAB = b"\x00.shstrtab\x00.dynstr\x00.dynamic\x00"
OFF_SHSTRTAB = 1
OFF_DYNSTR = SHSTRTAB.index(b".dynstr")
OFF_DYNAMIC = SHSTRTAB.index(b".dynamic")

for abi in ("arm64-v8a", "x86_64"):
    so_path = os.path.join("app", "src", "main", "jniLibs", abi, "libaxil_video_engine.so")
    with open(so_path, "rb") as f:
        data = bytearray(f.read())

    e_phoff = struct.unpack_from("<Q", data, 32)[0]
    e_phentsize, e_phnum = struct.unpack_from("<HH", data, 54)
    dyn_off = dyn_vaddr = dyn_size = 0
    for idx in range(e_phnum):
        ph = e_phoff + idx * e_phentsize
        p_type, p_flags, p_offset, p_vaddr, p_paddr, p_filesz, p_memsz, p_align = struct.unpack_from("<IIQQQQQQ", data, ph)
        if p_type == 2:  # PT_DYNAMIC
            dyn_off, dyn_vaddr, dyn_size = p_offset, p_vaddr, p_filesz
            break
    assert dyn_size > 0, f"PT_DYNAMIC not found in {so_path}"

    strtab_addr = strtab_sz = 0
    for pos in range(dyn_off, dyn_off + dyn_size, 16):
        d_tag, d_val = struct.unpack_from("<QQ", data, pos)
        if d_tag == 0:
            break
        elif d_tag == 5:
            strtab_addr = d_val
        elif d_tag == 10:
            strtab_sz = d_val

    while len(data) % 8 != 0:
        data.append(0)
    shstr_off = len(data)
    data.extend(SHSTRTAB)
    while len(data) % 8 != 0:
        data.append(0)

    shoff = len(data)
    sh0 = b"\x00" * 64
    sh1 = struct.pack("<IIQQQQIIQQ", OFF_SHSTRTAB, 3, 0, 0, shstr_off, len(SHSTRTAB), 0, 0, 1, 0)
    sh2 = struct.pack("<IIQQQQIIQQ", OFF_DYNSTR, 3, 2, strtab_addr, strtab_addr, strtab_sz, 0, 0, 1, 0)
    sh3 = struct.pack("<IIQQQQIIQQ", OFF_DYNAMIC, 6, 3, dyn_vaddr, dyn_off, dyn_size, 2, 0, 8, 16)
    data.extend(sh0)
    data.extend(sh1)
    data.extend(sh2)
    data.extend(sh3)

    struct.pack_into("<Q", data, 40, shoff)
    struct.pack_into("<H", data, 58, 64)
    struct.pack_into("<H", data, 60, 4)
    struct.pack_into("<H", data, 62, 1)

    with open(so_path, "wb") as f:
        f.write(data)
    print(f"[PATCHED] {so_path}: e_shoff=0x{shoff:x}, e_shnum=4 (.shstrtab, .dynstr, .dynamic)")
