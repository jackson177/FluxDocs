"""Real Android UI toolkit test, invoked from smoke.py after storage discovery."""
import json
import pathlib
import re
import subprocess
import tempfile
import time
import zlib

from reader_smoke import make_reader_pdf


def make_compression_pdf(path):
    """Generated scan-like RGB image plus real selectable PDF text."""
    width, height = 1200, 1600
    # Light paper, printed lines and a colored seal-like swatch. Level zero
    # produces a valid but unoptimized Flate image for deterministic testing.
    rows = bytearray()
    for y in range(height):
        for x in range(width):
            if 120 < x < 1080 and 210 < y < 1280 and y % 90 < 8:
                rows.extend((35, 47, 61))
            elif 850 < x < 1010 and 1300 < y < 1460:
                rows.extend((32, 95, 162))
            else:
                grain = (x * 3 + y * 5) % 8
                rows.extend((240 + grain, 241 + grain, 238 + grain))
    image = zlib.compress(rows, 0)
    content = b"BT /F1 24 Tf 45 800 Td (Toolkit compression text) Tj ET q 510 0 0 680 42 85 cm /Im1 Do Q"
    objs = [b"<< /Type /Catalog /Pages 2 0 R >>",
            b"<< /Type /Pages /Kids [3 0 R] /Count 1 >>",
            b"<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Resources << /XObject << /Im1 4 0 R >> /Font << /F1 5 0 R >> >> /Contents 6 0 R >>",
            f"<< /Type /XObject /Subtype /Image /Width {width} /Height {height} /ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /FlateDecode /Length {len(image)} >>\nstream\n".encode() + image + b"\nendstream",
            b"<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>",
            f"<< /Length {len(content)} >>\nstream\n".encode() + content + b"\nendstream"]
    out = bytearray(b"%PDF-1.4\n")
    offsets = []
    for i, obj in enumerate(objs, 1):
        offsets.append(len(out))
        out.extend(f"{i} 0 obj\n".encode() + obj + b"\nendobj\n")
    xref = len(out)
    out.extend(f"xref\n0 {len(offsets)+1}\n0000000000 65535 f \n".encode())
    out.extend(b"".join(f"{o:010d} 00000 n \n".encode() for o in offsets))
    out.extend(f"trailer\n<< /Size {len(offsets)+1} /Root 1 0 R >>\nstartxref\n{xref}\n%%EOF\n".encode())
    pathlib.Path(path).write_bytes(out)


def verify_pdf_toolkit(tap, tap_tab, find, shell, adb, shot, back, nodes, text):
    pkg = "com.flux.docs.preview"
    source_paths = ["/sdcard/Documents/FluxTest/DeviceOnly.pdf", "/sdcard/Documents/FluxTest/NewDevice.pdf"]
    source_bytes = [adb("exec-out", "cat", x) for x in source_paths]

    def scroll_find(label):
        # Lazy lists retain scroll state when the operation is switched.
        for direction in (1, -1, 1):
            for _ in range(5):
                try:
                    return find(label, 2)
                except AssertionError:
                    shell("input", "swipe", 420, 1400 if direction > 0 else 650,
                          420, 650 if direction > 0 else 1400, 450)
        return find(label, 5)

    def click_visible(label):
        scroll_find(label)
        tap(label)

    def get_index():
        return json.loads(shell("run-as", pkg, "cat", "files/documents/index.json"))

    def verify_file(title, pages, rotations=None, page_order=None, expected_text="Flux document test", max_bytes=None):
        entry = next(d for d in get_index() if d["title"] == title and not d.get("externalPath"))
        data = adb("exec-out", "run-as", pkg, "cat", "files/documents/" + entry["id"] + ".pdf")
        assert data.startswith(b"%PDF"), entry
        if max_bytes is not None:
            assert len(data) <= max_bytes, (len(data), max_bytes)
        with tempfile.TemporaryDirectory() as tmp:
            path = pathlib.Path(tmp) / "result.pdf"
            path.write_bytes(data)
            info = subprocess.check_output(["pdfinfo", "-f", "1", "-l", str(pages), str(path)], text=True)
            assert re.search(r"^Pages:\s+" + str(pages) + r"$", info, re.M), info
            extracted = subprocess.check_output(["pdftotext", str(path), "-"], text=True)
            if page_order is not None:
                actual = [int(x) for x in re.findall(r"Flux Reader Page (\d+)", extracted)]
                assert actual == page_order, (actual, page_order, extracted)
                per_page = [p.strip() for p in extracted.split("\f") if p.strip()]
                assert per_page == ["Flux Reader Page " + str(i) for i in page_order], per_page
            else:
                assert extracted.count(expected_text) == pages, extracted
            if rotations:
                vals = [int(v) for v in re.findall(r"^Page\s+\d+ rot:\s*(\d+)", info, re.M)]
                assert vals == rotations, info
        return entry

    tap_tab("Home")
    click_visible("PDF toolkit")
    find("Make PDFs work for you")
    shot("pdf-toolkit")
    click_visible("Merge")
    click_visible("Select PDF NewDevice")
    click_visible("Select PDF DeviceOnly")
    shot("pdf-merge")
    tap("Create merged PDF")
    find("PDFs ready", 90)
    merged = verify_file("Merged PDF", 2)
    assert not merged.get("externalPath"), merged
    tap("Done")
    back()  # return to toolkit operation list
    click_visible("Rotate")
    click_visible("Select PDF Merged PDF")
    tap("Create rotated PDF")
    find("PDFs ready", 90)
    rotated = verify_file("Merged PDF rotate", 2, [90, 90])
    assert rotated["id"] != merged["id"]
    tap("Done")
    back()
    back()
    for path, before in zip(source_paths, source_bytes):
        assert before == adb("exec-out", "cat", path), path
    # Add a distinct four-page vector PDF and an image-heavy, text-bearing PDF only
    # after the original two-source merge/rotate test, so its selection stays stable.
    fixture_paths = ["/sdcard/Documents/FluxTest/ToolkitOrder.pdf", "/sdcard/Documents/FluxTest/ToolkitCompress.pdf"]
    with tempfile.TemporaryDirectory() as tmp:
        order_file = pathlib.Path(tmp) / "ToolkitOrder.pdf"
        compress_file = pathlib.Path(tmp) / "ToolkitCompress.pdf"
        make_reader_pdf(order_file)
        make_compression_pdf(compress_file)
        for file, dest in zip((order_file, compress_file), fixture_paths):
            adb("push", str(file), dest)
        fixture_bytes = [order_file.read_bytes(), compress_file.read_bytes()]

    tap_tab("Library")
    click_visible("Refresh device library")
    deadline = time.monotonic() + 45
    while time.monotonic() < deadline:
        found = {d.get("externalPath") for d in get_index() if d.get("available", True)}
        if all(any(f and f.endswith(p.removeprefix("/sdcard")) for f in found) for p in fixture_paths):
            break
        time.sleep(1)
    else:
        raise AssertionError(("Toolkit fixtures not indexed", found))

    def start_tool(op, source_name, page_count, action):
        tap_tab("Home")
        click_visible("PDF toolkit")
        click_visible(op)
        click_visible("Search PDFs")
        text(source_name + " ")  # Trailing IME whitespace must not hide matching documents.
        back()  # Hide keyboard, leaving the filtered list and controls.
        click_visible("Select PDF " + source_name)
        # Assert selection, page load and derived output title before tapping the action.
        scroll_find(f"{page_count} pages")
        scroll_find(source_name + " " + op.lower())
        deadline = time.monotonic() + 30
        while time.monotonic() < deadline:
            node = find(action, 5)
            if node.get("enabled") == "true":
                break
            time.sleep(0.5)
        else:
            raise AssertionError(("PDF action not enabled after selection", op, source_name))

    def finish_single():
        tap("Done")  # Dismiss result, keeping toolkit open.
        back()       # Toolkit operation list.
        back()       # Home.

    start_tool("Split", "ToolkitOrder", 4, "Create PDFs")
    tap("Create PDFs")
    find("PDFs ready", 90)
    for n in range(1, 5):
        verify_file(f"ToolkitOrder split {n}", 1, page_order=[n])
    tap("Done")      # Multi-result confirm exits toolkit to home.

    start_tool("Extract", "ToolkitOrder", 4, "Create extracted PDF")
    click_visible("Pages or ranges")
    shell("input", "keyevent", 123, 67, 67, 67)  # Move to end and replace the default 'all'.
    text("4,2")
    back()
    tap("Create extracted PDF")
    find("PDFs ready", 90)
    verify_file("ToolkitOrder extract", 2, page_order=[4, 2])
    finish_single()

    start_tool("Reorder", "ToolkitOrder", 4, "Create reordered PDF")
    click_visible("Reverse order")
    tap("Create reordered PDF")
    find("PDFs ready", 90)
    verify_file("ToolkitOrder reorder", 4, page_order=[4, 3, 2, 1])
    finish_single()

    start_tool("Compress", "ToolkitCompress", 1, "Create compressed PDF")
    click_visible("Small file")
    shot("pdf-compress")
    tap("Create compressed PDF")
    find("PDFs ready", 90)
    verify_file("ToolkitCompress compress", 1, expected_text="Toolkit compression text",
                max_bytes=len(fixture_bytes[1]) // 2)
    finish_single()

    for path, before in zip(fixture_paths, fixture_bytes):
        assert before == adb("exec-out", "cat", path), path
    print("All six PDF toolkit operations verified: merge, rotate, split, extract, reorder, compress. Independent PDF page counts/order, selectable text, smaller image PDF and unchanged original bytes passed.")
