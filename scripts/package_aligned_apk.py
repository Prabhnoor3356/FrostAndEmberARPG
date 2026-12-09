#!/usr/bin/env python3
"""
Generates a 96x96 pixel-art Frost & Ember launcher icon (ic_launcher.png)
and provides an aligned APK repacker ensuring resources.arsc is 4-byte aligned
and native .so files are 16384-byte aligned (compatible with Android 11-15+ 4KB/16KB pages).
"""
import os
import struct
import sys
import zipfile
import zlib


def write_png(path, width, height, rgba_rows):
    def chunk(tag, data):
        return struct.pack(">I", len(data)) + tag + data + struct.pack(">I", zlib.crc32(tag + data) & 0xFFFFFFFF)

    raw = bytearray()
    for row in rgba_rows:
        raw.append(0)
        raw.extend(row)

    ihdr = struct.pack(">IIBBBBB", width, height, 8, 6, 0, 0, 0)
    png = bytearray(b"\x89PNG\r\n\x1a\n")
    png.extend(chunk(b"IHDR", ihdr))
    png.extend(chunk(b"IDAT", zlib.compress(bytes(raw), 9)))
    png.extend(chunk(b"IEND", b""))
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "wb") as f:
        f.write(png)


def generate_icon(out_path):
    size = 96
    rows = []
    cx = cy = size / 2.0
    for y in range(size):
        row = bytearray()
        for x in range(size):
            dx = x - cx
            dy = y - cy
            dist = (dx * dx + dy * dy) ** 0.5
            # Dark obsidian rounded badge + frost cyan / ember orange split crystal
            if max(abs(dx), abs(dy)) > 43:
                r, g, b, a = 0, 0, 0, 0
            elif max(abs(dx), abs(dy)) > 40:
                r, g, b, a = 56, 189, 248, 255
            elif abs(dx) + abs(dy) < 26:
                if dx < -2:
                    r, g, b, a = 56, 189, 248, 255
                elif dx > 2:
                    r, g, b, a = 249, 115, 22, 255
                else:
                    r, g, b, a = 250, 204, 21, 255
            elif dist < 34:
                r, g, b, a = 15, 23, 42, 255
            else:
                r, g, b, a = 30, 41, 59, 255
            row.extend((r, g, b, a))
        rows.append(row)
    write_png(out_path, size, size, rows)


def align_and_build_apk(res_apk_path, dex_path, lib_dir, out_apk_path, resource_jars=()):
    """
    Repacks aapt2 resource APK + classes.dex + dependency classpath resources + native .so libraries:
    - resources.arsc: STORED, 4-byte aligned
    - lib/**/*.so: STORED, 16384-byte aligned
    - non-.class resources from libGDX jars (e.g., lsans-15.fnt/png, GLSL shaders): DEFLATED
    """
    entries = []
    seen_names = set()
    with zipfile.ZipFile(res_apk_path, "r") as zin:
        for info in zin.infolist():
            data = zin.read(info.filename)
            align = 4 if info.filename == "resources.arsc" else 0
            store = info.filename == "resources.arsc" or info.filename.endswith(".png")
            entries.append((info.filename, data, store, align))
            seen_names.add(info.filename)

    with open(dex_path, "rb") as f:
        entries.append(("classes.dex", f.read(), False, 0))
        seen_names.add("classes.dex")

    for jar_path in resource_jars:
        if not os.path.isfile(jar_path):
            continue
        with zipfile.ZipFile(jar_path, "r") as zjar:
            for info in zjar.infolist():
                fn = info.filename
                if fn.endswith("/") or fn.endswith(".class") or fn.endswith(".gwt.xml"):
                    continue
                if fn.startswith("META-INF/"):
                    continue
                if fn in seen_names:
                    continue
                seen_names.add(fn)
                entries.append((fn, zjar.read(fn), False, 0))

    if os.path.isdir(lib_dir):
        for root, _, files in sorted(os.walk(lib_dir)):
            for fn in sorted(files):
                if fn.endswith(".so"):
                    full = os.path.join(root, fn)
                    rel = os.path.relpath(full, os.path.dirname(lib_dir)).replace("\\", "/")
                    with open(full, "rb") as f:
                        entries.append((rel, f.read(), True, 16384))

    # Write ZIP manually so extra field aligns stored data offset to exact alignment
    offset = 0
    central_dir = bytearray()
    out_buf = bytearray()

    for name, data, store, align in entries:
        name_b = name.encode("utf-8")
        crc = zlib.crc32(data) & 0xFFFFFFFF
        if store:
            method = 0
            comp = data
        else:
            method = 8
            co = zlib.compressobj(9, zlib.DEFLATED, -15)
            comp = co.compress(data) + co.flush()

        extra = b""
        if align > 0:
            data_start = offset + 30 + len(name_b)
            rem = data_start % align
            if rem != 0:
                pad = align - rem
                if pad < 4:
                    pad += align
                # Standard ZIP extra block header (tag 0xFFFF, len = pad - 4)
                extra = struct.pack("<HH", 0xFFFF, pad - 4) + (b"\x00" * (pad - 4))

        lfh = struct.pack(
            "<IHHHHHIIIHH",
            0x04034B50, 20, 0, method, 0, 0, crc, len(comp), len(data), len(name_b), len(extra)
        )
        out_buf.extend(lfh)
        out_buf.extend(name_b)
        out_buf.extend(extra)
        out_buf.extend(comp)

        cdh = struct.pack(
            "<IHHHHHHIIIHHHHHII",
            0x02014B50, 20, 20, 0, method, 0, 0, crc, len(comp), len(data),
            len(name_b), 0, 0, 0, 0, 0, offset
        )
        central_dir.extend(cdh)
        central_dir.extend(name_b)

        offset = len(out_buf)

    cd_offset = len(out_buf)
    out_buf.extend(central_dir)
    eocd = struct.pack(
        "<IHHHHIIH",
        0x06054B50, 0, 0, len(entries), len(entries), len(central_dir), cd_offset, 0
    )
    out_buf.extend(eocd)

    with open(out_apk_path, "wb") as f:
        f.write(out_buf)


if __name__ == "__main__":
    cmd = sys.argv[1]
    if cmd == "icon":
        generate_icon(sys.argv[2])
    elif cmd == "pack":
        align_and_build_apk(sys.argv[2], sys.argv[3], sys.argv[4], sys.argv[5], sys.argv[6:])
