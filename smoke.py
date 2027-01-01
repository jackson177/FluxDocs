import os, pathlib, subprocess as sp, xml.etree.ElementTree as ET, re, time, zipfile, zlib, struct
p=pathlib.Path("screens");p.mkdir(exist_ok=True)
def adb(*a):return sp.check_output(["adb",*map(str,a)],timeout=60)
def shell(*a):return adb("shell",*a)
def nodes():
    shell("uiautomator","dump","/sdcard/ui.xml")
    return list(ET.fromstring(adb("exec-out","cat","/sdcard/ui.xml")).iter())
def find(label,timeout=30):
    end=time.monotonic()+timeout;ns=[]
    while time.monotonic()<end:
        ns=nodes()
        for n in ns:
            if label in [n.get("text","").strip(),n.get("content-desc","").strip()] or n.get("content-desc","").startswith(label+","):return n
        time.sleep(.4)
    raise AssertionError((label,[(n.get("text"),n.get("content-desc")) for n in ns if n.get("text") or n.get("content-desc")]))
def tap(label,timeout=30):
    n=find(label,timeout);x,y,a,b=map(int,re.findall(r'\d+',n.get("bounds")));shell("input","tap",(x+a)//2,(y+b)//2);time.sleep(.65)
def tap_tab(label):
    # Home also has a Scan action. Select the actual bottom tab.
    candidates=[n for n in nodes() if label in [n.get("text","").strip(),n.get("content-desc","").strip()]]
    assert candidates,label
    n=max(candidates,key=lambda n:int(re.findall(r'\d+',n.get("bounds"))[1]))
    x,y,a,b=map(int,re.findall(r'\d+',n.get("bounds")));shell("input","tap",(x+a)//2,(y+b)//2);time.sleep(.7)
def shot(name):(p/(name+".png")).write_bytes(adb("exec-out","screencap","-p"))
def launch():shell("am","start","-W","-n","com.flux.docs.preview/com.flux.docs.MainActivity");time.sleep(1.5)
def text(s):shell("input","text",s.replace(" ","%s"));time.sleep(.4)
def back():shell("input","keyevent",4);time.sleep(.6)
def make_pdf(path):
    content=b"BT /F1 26 Tf 50 700 Td (Flux document test) Tj 0 -45 Td (Searchable sample invoice) Tj ET"
    objs=[b"<< /Type /Catalog /Pages 2 0 R >>",b"<< /Type /Pages /Kids [3 0 R] /Count 1 >>",b"<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Resources << /Font << /F1 4 0 R >> >> /Contents 5 0 R >>",b"<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>",b"<< /Length "+str(len(content)).encode()+b" >>\nstream\n"+content+b"\nendstream"]
    b=b"%PDF-1.4\n"; offsets=[0]
    for i,o in enumerate(objs,1):offsets.append(len(b));b+=f"{i} 0 obj\n".encode()+o+b"\nendobj\n"
    pos=len(b);b+=f"xref\n0 {len(offsets)}\n0000000000 65535 f \n".encode()+b"".join(f"{o:010d} 00000 n \n".encode()for o in offsets[1:])+f"trailer\n<< /Size {len(offsets)} /Root 1 0 R >>\nstartxref\n{pos}\n%%EOF\n".encode()
    pathlib.Path(path).write_bytes(b)
def make_epub(path):
    with zipfile.ZipFile(path,"w")as z:
        z.writestr("mimetype","application/epub+zip")
        z.writestr("META-INF/container.xml",'<container xmlns="urn:oasis:names:tc:opendocument:xmlns:container"><rootfiles><rootfile full-path="OPS/book.opf" media-type="application/oebps-package+xml"/></rootfiles></container>')
        z.writestr("OPS/book.opf",'<package xmlns="http://www.idpf.org/2007/opf" version="2.0"><manifest><item id="c1" href="one.xhtml" media-type="application/xhtml+xml"/><item id="c2" href="two.xhtml" media-type="application/xhtml+xml"/></manifest><spine><itemref idref="c1"/><itemref idref="c2"/></spine></package>')
        z.writestr("OPS/one.xhtml","<html><body><h1>First chapter</h1><p>Flux EPUB reader test.</p></body></html>")
        z.writestr("OPS/two.xhtml","<html><body><h1>Second chapter</h1><p>Find the word sapphire.</p></body></html>")
def make_photo(path):
    w,h=600,800
    def chunk(t,v):return struct.pack("!I",len(v))+t+v+struct.pack("!I",zlib.crc32(t+v)&0xffffffff)
    rows=[]
    for y in range(h):
        row=bytearray([0])
        for x in range(w):
            inside=60<x<540 and 100<y<720
            val=245 if inside else 45
            if inside and 150<x<450 and 220<y<600 and y%50<8:val=60
            row+=bytes([val,val,val])
        rows.append(row)
    pathlib.Path(path).write_bytes(b"\x89PNG\r\n\x1a\n"+chunk(b"IHDR",struct.pack("!2I5B",w,h,8,2,0,0,0))+chunk(b"IDAT",zlib.compress(b"".join(rows)))+chunk(b"IEND",b""))
def open_picker(name,photo=False):
    # Select from Downloads in the standard Android document provider.
    try:tap(name,5)
    except AssertionError:
        try:tap("Show roots",4)
        except AssertionError:
            try:tap("Open from",4)
            except AssertionError:shell("input","tap",45,87)
        tap("Downloads");tap(name)
    if photo:
        try:tap("Open",5)
        except AssertionError:pass
try:
    shell("wm","size","900x2000");shell("wm","density","360");shell("cmd","uimode","night","yes")
    adb("install","FluxDocs-1.1.1-debug.apk")
    make_pdf("FluxSample.pdf");make_epub("FluxBook.epub");make_photo("FluxPhoto.png")
    for n in ("FluxSample.pdf","FluxBook.epub","FluxPhoto.png"):adb("push",n,"/sdcard/Download/"+n)
    launch();tap("Not now");find("flux docs");shot("home-empty")
    tap("Library");find("Search documents");shot("library-empty")
    tap_tab("Scan");find("Smart scan");shot("scan");tap("Menu");find("Preferences");shot("menu")
    tap("Preferences");tap("Light");shot("light");tap("Dark");shot("dark");tap("OLED");shot("oled");tap("System");tap("Back")
    tap("Home");tap("Import document");open_picker("FluxSample.pdf");find("PDF page 1",45);shot("pdf-reader")
    tap("Bookmark page");tap("OCR / Text");find("Extracted text",90);shot("ocr")
    tap("Close");tap("Note");tap("Note");text("Sample-note");back();tap("Save")
    tap("Reader menu");tap("Bookmarks and notes");find("Bookmark · 1");shot("bookmarks");tap("Close")
    tap("Highlight")
    page_node=find("PDF page 1");x,y,r,b=map(int,re.findall(r'\d+',page_node.get("bounds")))
    shell("input","swipe",x+(r-x)//5,y+(b-y)//3,x+3*(r-x)//4,y+(b-y)//3,600)
    tap("Highlight");shot("highlight")
    tap("Back");tap("Import document");open_picker("FluxBook.epub");find("First chapter",45);shot("epub-reader");tap("Next page");find("Second chapter");tap("Back")
    tap_tab("Scan");tap("Import photos");open_picker("FluxPhoto.png",True);find("Scan preview",45);shot("scan-preview")
    tap("Auto crop");tap("Apply crop");tap("B&W");shot("scan-filter");tap("Save PDF");tap("Save");find("PDF page 1",45);shot("scanned-pdf");tap("Back")
    tap("Library");shot("library")
    shell("am","force-stop","com.flux.docs.preview");launch();tap("Library");find("FluxSample");find("FluxBook");shot("retained")
    import json
    index=json.loads(shell("run-as","com.flux.docs.preview","cat","files/documents/index.json"))
    sample=next(d for d in index if d["title"]=="FluxSample")
    assert 0 in sample.get("bookmarks",[]),sample
    assert any(m["kind"]=="note" for m in sample.get("marks",[])),sample
    assert any(m["kind"]=="highlight" for m in sample.get("marks",[])),sample
    assert "Flux document test" in sample.get("extracted",{}).get("0",""),sample
    # Grant the optional, OS-managed permission as a test user would, then verify
    # automatic discovery at resume with no copies and original files unchanged.
    make_pdf("DeviceOnly.pdf");make_epub("DeviceBook.epub")
    shell("mkdir","-p","/sdcard/Documents/FluxTest")
    adb("push","DeviceOnly.pdf","/sdcard/Documents/FluxTest/DeviceOnly.pdf")
    adb("push","DeviceBook.epub","/sdcard/Download/DeviceBook.epub")
    shell("appops","set","--uid","com.flux.docs.preview","MANAGE_EXTERNAL_STORAGE","allow")
    shell("am","force-stop","com.flux.docs.preview");launch();tap_tab("Library");find("DeviceOnly",45);find("DeviceBook",45);shot("device-library")
    tap("DeviceOnly");find("PDF page 1",45);tap("Bookmark page");shot("device-reader");tap("Back")
    index=json.loads(shell("run-as","com.flux.docs.preview","cat","files/documents/index.json"))
    external=next(d for d in index if d["title"]=="DeviceOnly")
    assert external["externalPath"].endswith("/Documents/FluxTest/DeviceOnly.pdf"),external
    assert 0 in external.get("bookmarks",[]),external
    private=shell("run-as","com.flux.docs.preview","ls","files/documents").decode()
    assert external["id"]+".pdf" not in private,private
    assert len([d for d in index if d.get("externalPath")==external["externalPath"]])==1
    make_pdf("NewDevice.pdf");adb("push","NewDevice.pdf","/sdcard/Documents/FluxTest/NewDevice.pdf")
    tap("Refresh device library");find("NewDevice",45)
    index=json.loads(shell("run-as","com.flux.docs.preview","cat","files/documents/index.json"))
    assert 0 in next(d for d in index if d["title"]=="DeviceOnly").get("bookmarks",[])
    assert b"%PDF" in adb("exec-out","cat","/sdcard/Documents/FluxTest/DeviceOnly.pdf")
    shot("device-refresh")
    tap("All files");find("Folders");shot("folder-roots")
    tap("Device storage");tap("Documents");tap("FluxTest");find("DeviceOnly");find("NewDevice");shot("folder-browse")
    tap("Newest");tap("Name A–Z");find("Name A–Z")
    tap("Folders")
    shot("library-sort")
    from smoke_polish_home import verify_home_polish
    verify_home_polish(globals())
    from smoke_toolkit import verify_pdf_toolkit
    verify_pdf_toolkit(tap,tap_tab,find,shell,adb,shot,back,nodes,text)
    import reader_smoke
    reader_smoke.run(globals())
    from smoke_polish_reader import verify_reader_polish
    verify_reader_polish(globals())
    from smoke_scanner import verify_pro_scanner
    verify_pro_scanner(tap,tap_tab,find,shell,adb,shot,back,open_picker)
    print("Document import, PDF and EPUB paging, bookmark/note, scan crop/filter, PDF generation, permission-based device discovery and non-copying refresh verified.")
finally:
    shot("final");(p/"crashes.txt").write_bytes(adb("logcat","-b","crash","-d"))
