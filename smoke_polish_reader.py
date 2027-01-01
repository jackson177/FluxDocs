"""Responsive-reader visual regression checks; call verify_reader_polish(globals())."""
import re
import time
from reader_smoke import make_reader_pdf

ACTIONS=("Search","OCR / Text","Note","Highlight","Sign","Undo")
FOOTER=("Previous page","Next page","Zoom out","Zoom in")

def _bounds(node):
    return tuple(map(int,re.findall(r"\d+",node.get("bounds",""))))

def _visible(nodes,labels,width,height):
    result=[]
    for label in labels:
        found=[n for n in nodes if label in (n.get("text","").strip(),n.get("content-desc","").strip())]
        assert found,("reader control not simultaneously visible",label)
        x,y,r,b=_bounds(found[0])
        assert 0<=x<r<=width and 0<=y<b<=height,("reader control clipped",label,(x,y,r,b))
        result.append((label,(x,y,r,b)))
    return result

def _row_groups(items):
    groups=[]
    for label,(x,y,r,b) in sorted(items,key=lambda item:(sum(item[1][1::2])/2,item[1][0])):
        mid=(y+b)/2
        if not groups or abs(mid-groups[-1][0])>22:
            groups.append((mid,[(label,(x,y,r,b))]))
        else:
            groups[-1][1].append((label,(x,y,r,b)))
    for _,row in groups:
        ordered=sorted(row,key=lambda item:item[1][0])
        assert all(a[1][2]<=b[1][0] for a,b in zip(ordered,ordered[1:])),("overlapping actions",ordered)
    return [len(row) for _,row in groups]

def verify_reader_polish(h):
    adb,shell,find,tap,tap_tab,shot,open_picker,nodes=(
        h[k] for k in ("adb","shell","find","tap","tap_tab","shot","open_picker","nodes"))
    old_scale=shell("settings","get","system","font_scale").decode().strip()
    wm=shell("wm","size").decode()
    old_size=re.search(r"Override size:\s*(\d+x\d+)",wm)
    try:
        # 810px / 2.25 density = 360dp. No scrolling the pill toolbar.
        shell("wm","size","810x1800")
        shell("settings","put","system","font_scale","1.0")
        time.sleep(1.5)
        make_reader_pdf("ReaderPolish.pdf")
        adb("push","ReaderPolish.pdf","/sdcard/Download/ReaderPolish.pdf")
        tap_tab("Home");tap("Import document");open_picker("ReaderPolish.pdf")
        find("PDF page 1",45)
        current=nodes()
        normal=_visible(current,ACTIONS,810,1800)
        assert _row_groups(normal)==[3,3],("expected 3 equally visible tools per row",normal)
        _visible(current,FOOTER,810,1800)
        shot("reader-compact")
        tap("Reader menu")
        find("Search text");find("Bookmarks and notes");find("Export annotated PDF")
        shot("reader-expressive-menu")
        tap("Bookmarks and notes");find("Close")
        shot("reader-expressive-bookmarks")
        tap("Close")
        tap("Note");find("Page note")
        shot("reader-expressive-note")
        tap("Cancel");find("PDF page 1",45)
        # Larger system typography should naturally flow into 2 weighted columns,
        # while actual reading content and all footer controls remain reachable.
        shell("settings","put","system","font_scale","1.65")
        time.sleep(2)
        find("PDF page 1",45)
        current=nodes()
        large=_visible(current,ACTIONS,810,1800)
        assert _row_groups(large)==[2,2,2],("large-font reader actions failed to reflow",large)
        _visible(current,FOOTER,810,1800)
        page=find("PDF page 1")
        x,y,r,b=_bounds(page)
        assert b-y>220,("reader viewport collapsed",(x,y,r,b))
        shot("reader-large-font")
        tap("Back")
        print("Reader actions: six visible at 360dp (3×2), all six at 1.65 font scale (2×3), footer visible and expressive overlays opened.")
    finally:
        if old_scale in ("null","",None):
            shell("settings","delete","system","font_scale")
        else:
            shell("settings","put","system","font_scale",old_scale)
        if old_size:
            shell("wm","size",old_size.group(1))
        else:
            shell("wm","size","reset")
        time.sleep(1.5)
