"""Normal-UI Office smoke test; works with either signed or debug APKs.
No WebView debugging, private files, UNO injection or debug-only access.
Use synthetic documents and export through Android's document picker.
"""
import os
import pathlib
import re
import subprocess as sp
import time
import xml.etree.ElementTree as ET
from docx import Document
from openpyxl import Workbook,load_workbook
from openpyxl.chart import BarChart,Reference
from pptx import Presentation
from pptx.util import Inches

RELEASE=os.environ.get("OFFICE_RELEASE")=="1"
PKG="com.flux.docs"+("" if RELEASE else ".preview")
ADDON="com.flux.docs.office"+("" if RELEASE else ".preview")
BASE_APK="FluxDocs-1.2.0.apk" if RELEASE else "app/build/outputs/apk/debug/app-debug.apk"
ADDON_APK="FluxDocs-Office-1.2.0-arm64-v8a.apk" if RELEASE else "office-addon/build/outputs/apk/debug/office-addon-debug.apk"
screens=pathlib.Path("office-ui-screens");screens.mkdir(exist_ok=True)
def adb(*a):return sp.check_output(["adb",*map(str,a)],timeout=120)
def shell(*a):return adb("shell",*a)
def nodes():
    shell("uiautomator","dump","/sdcard/office-ui.xml")
    return list(ET.fromstring(adb("exec-out","cat","/sdcard/office-ui.xml")).iter())
def find(label,timeout=45):
    deadline=time.monotonic()+timeout
    last=[]
    while time.monotonic()<deadline:
        last=nodes()
        for n in last:
            if label in (n.get("text","").strip(),n.get("content-desc","").strip()) or n.get("content-desc","").startswith(label+","):
                return n
        time.sleep(.3)
    raise AssertionError((label,[(n.get("text"),n.get("content-desc")) for n in last if n.get("text") or n.get("content-desc")]))
def tap(label,timeout=45):
    n=find(label,timeout)
    a,b,c,d=map(int,re.findall(r"\d+",n.get("bounds")))
    shell("input","tap",(a+c)//2,(b+d)//2);time.sleep(.75)
def shot(name):
    (screens/(name+".png")).write_bytes(adb("exec-out","screencap","-p"))
def start_base():
    shell("am","start","-W","-n",PKG+"/com.flux.docs.MainActivity")
    time.sleep(1.5)

def make_fixtures():
    d=Document()
    d.add_heading("Flux Word Test",level=1)
    d.add_paragraph("Editable native paragraph")
    t=d.add_table(rows=1,cols=2);t.cell(0,0).text="Name";t.cell(0,1).text="Value"
    d.save("OfficeWord.docx")
    w=Workbook();s=w.active;s.title="Data";s["A1"]=3;s["B1"]="=A1*2";s["A2"]="Flux"
    chart=BarChart();chart.add_data(Reference(s,min_col=1,min_row=1,max_row=1));s.add_chart(chart,"D2")
    w.create_sheet("Second")["A1"]="Second sheet"
    w.save("OfficeSheet.xlsx")
    p=Presentation();slide=p.slides.add_slide(p.slide_layouts[6])
    shape=slide.shapes.add_textbox(Inches(1),Inches(1),Inches(7),Inches(2))
    shape.text="Flux Slide Test"
    p.save("OfficeSlides.pptx")
    return {n:pathlib.Path(n).read_bytes() for n in ("OfficeWord.docx","OfficeSheet.xlsx","OfficeSlides.pptx")}


def tapxy(x,y):
    shell("input","tap",x,y);time.sleep(1)
def tap_any(labels,timeout=10):
    end=time.monotonic()+timeout
    while time.monotonic()<end:
        for n in nodes():
            labels_on_node=(n.get("text","").strip().lower(),n.get("content-desc","").strip().lower())
            if any(label.lower() in labels_on_node for label in labels):
                a,b,c,d=map(int,re.findall(r"\d+",n.get("bounds")))
                if d>b and c>a:
                    tapxy((a+c)//2,(b+d)//2);return True
        time.sleep(.5)
    return False
def editor_has_focus():
    return any(ADDON.encode() in line for line in shell("dumpsys","activity","activities").splitlines() if b"ResumedActivity" in line or b"mResumedActivity" in line)
def wait_editor(title):
    deadline=time.monotonic()+240
    captured=False
    beginning=time.monotonic()
    while time.monotonic()<deadline:
        if not captured and time.monotonic()-beginning>12:
            pid=shell("pidof",ADDON).decode().strip().split()
            if pid:
                (screens/(title+"-early-log.txt")).write_bytes(adb("logcat","-d","--pid="+pid[0]))
                captured=True
        if editor_has_focus():
            ns=nodes()
            if any(n.get("class")=="android.webkit.WebView" for n in ns):
                time.sleep(8);shot(title+"-view")
                return
        time.sleep(2)
    shot(title+"-stalled")
    (screens/(title+"-activity.txt")).write_bytes(shell("dumpsys","activity","activities"))
    raise AssertionError("Office activity/WebView did not open")
def open_doc(title):
    start_base();tap("Library");tap("Search documents");shell("input","text",title);shell("input","keyevent",4)
    end=time.monotonic()+45
    while time.monotonic()<end:
        candidates=[n for n in nodes() if n.get("text","").strip()==title and n.get("class")!="android.widget.EditText"]
        if candidates:
            n=max(candidates,key=lambda n:int(re.findall(r"\d+",n.get("bounds"))[1]))
            a,b,c,d=map(int,re.findall(r"\d+",n.get("bounds")));tapxy((a+c)//2,(b+d)//2);break
        time.sleep(.5)
    else:raise AssertionError("Document not discovered: "+title)
    tap("Edit a copy");wait_editor(title)
    # Clicking Edit a copy should open the actual editable state directly.
    find("Done editing",45)
    shot(title+"-edit")
    # Exercise the actual redesigned menu and return to the editor via
    # its real close control before checking document save/export.
    tap("Menu",20);find("All editor tools",20);shot(title+"-native-menu")
    tap("All editor tools",20);find("File",20);shot(title+"-menu")
    if title=="OfficeWord":
        # The real menu accessibility node retains its upstream chevron text.
        tap("Edit>",15);time.sleep(1);shot(title+"-submenu")
        submenu=[(n.get("text","")+" "+n.get("content-desc","")).strip().lower() for n in nodes()]
        assert any(any(label in entry for label in ("cut","copy","paste","select all")) for entry in submenu),submenu
    tap("Close menu",15);find("Done editing",20);shot(title+"-menu-closed")
def close_and_export(title,ext):
    # The visible top-left checkmark finishes editing and commits changes.
    # First close any soft keyboard, then use the editor's checkmark and
    # normal back navigation, not force-stop or the private app directory.
    if b"mInputShown=true" in shell("dumpsys","input_method"):
        shell("input","keyevent",4);time.sleep(1)
    if editor_has_focus():
        tap("Done editing",10);time.sleep(6)
        shot(title+"-after-save")
    # In view mode the same top-left button is the visible back/close arrow.
    # Let the editor close its native document before returning to the base,
    # rather than foregrounding Flux Docs over a still-running editor.
    if editor_has_focus():
        if not tap_any(["Back"],5):tapxy(46,96)
        time.sleep(5)
    if editor_has_focus():
        shell("input","keyevent",4)
    deadline=time.monotonic()+30
    while editor_has_focus() and time.monotonic()<deadline:time.sleep(1)
    assert not editor_has_focus(),"Editor did not close after normal navigation"
    time.sleep(4)
    find(title+" (editable copy)",45)
    tap("Save a copy")
    if not tap_any(["Show roots","Open from"],5):
        pass
    tap("Downloads",15);find("Downloads",15)
    fields=[n for n in nodes() if n.get("class")=="android.widget.EditText"]
    assert len(fields)==1,fields
    a,b,c,d=map(int,re.findall(r"\d+",fields[0].get("bounds")));tapxy((a+c)//2,(b+d)//2)
    shell("input","keyevent","KEYCODE_MOVE_END")
    for _ in range(len(fields[0].get("text",""))+2):shell("input","keyevent","KEYCODE_DEL")
    name="Signed"+title+"."+ext
    shell("input","text",name);shell("input","keyevent",4);tap("SAVE")
    local=pathlib.Path(name)
    for _ in range(45):
        try:
            adb("pull","/sdcard/Download/"+name,str(local))
            if local.stat().st_size>0:break
        except (sp.CalledProcessError,OSError):pass
        time.sleep(1)
    else:raise AssertionError("Export missing: "+name)
    shot(title+"-export")
    try:tap("Back",10)
    except AssertionError:pass
    tap("Library")
    try:tap("Clear",5)
    except AssertionError:pass
    return local

try:
    shell("wm","size","900x1920");shell("wm","density","360");shell("cmd","uimode","night","yes")
    # Clean test emulator only (never user's phone or stored files).
    for pkg in (PKG,ADDON):
        sp.run(["adb","uninstall",pkg],check=False)
    adb("install",BASE_APK);adb("install",ADDON_APK)
    if RELEASE:
        assert b"primaryCpuAbi=arm64-v8a" in shell("dumpsys","package",ADDON)
        assert b"DEBUGGABLE" not in shell("dumpsys","package",ADDON)
    print("Runtime ABI",shell("getprop","ro.product.cpu.abilist").decode().strip(),"page size",shell("getconf","PAGE_SIZE").decode().strip())
    source=make_fixtures()
    source["OfficeSlidesAgain.pptx"]=source["OfficeSlides.pptx"]
    pathlib.Path("OfficeSlidesAgain.pptx").write_bytes(source["OfficeSlidesAgain.pptx"])
    shell("mkdir","-p","/sdcard/Download")
    for n in source:adb("push",n,"/sdcard/Download/"+n)
    shell("svc","wifi","disable");shell("svc","data","disable")
    shell("appops","set","--uid",PKG,"MANAGE_EXTERNAL_STORAGE","allow")
    start_base();tap("Library")
    for title in ("OfficeWord","OfficeSheet","OfficeSlides","OfficeSlidesAgain"):find(title,60)

    kind=os.environ.get("OFFICE_TEST_FORMAT","all")
    if kind in ("all","pptx"):
        open_doc("OfficeSlides")
        # The native contextual slide action operates on the real document.
        tap("Slide",20)
        time.sleep(3);shot("slide-inserted")
        slides=close_and_export("OfficeSlides","pptx")
        assert len(Presentation(slides).slides)==2,"PowerPoint did not save two slides"

        open_doc("OfficeSlidesAgain")
        # The native contextual slide action operates on the real document.
        tap("Slide",20)
        time.sleep(3);shot("slide-inserted-again")
        slides=close_and_export("OfficeSlidesAgain","pptx")
        assert len(Presentation(slides).slides)==2,"PowerPoint did not save two slides"


    if kind in ("all","xlsx"):
        open_doc("OfficeSheet")
        # Direct native editable field for the currently selected grid cell.
        # Test actual keyboard, numeric value and a formula, then export.
        tap("Cell value",20)
        deadline=time.monotonic()+12
        while time.monotonic()<deadline and b"mInputShown=true" not in shell("dumpsys","input_method"):time.sleep(.5)
        assert b"mInputShown=true" in shell("dumpsys","input_method"),"Native Cell value field did not open keyboard"
        shot("native-cell-keyboard")
        shell("input","keyevent","KEYCODE_MOVE_END");shell("input","keyevent","KEYCODE_DEL")
        shell("input","text","7");time.sleep(.6);tap("Save cell",15);time.sleep(2)
        # Select the real adjacent B1 cell, edit its formula using the same field.
        tapxy(326,265);find("B1",20);tap("Cell value",20)
        shell("input","keyevent","KEYCODE_MOVE_END")
        for _ in range(5):shell("input","keyevent","KEYCODE_DEL")
        shell("input","text","=A1*3");time.sleep(.5);shot("native-cell-formula")
        tap("Save cell",15);time.sleep(2);shot("sheet-typed")
        sheet=close_and_export("OfficeSheet","xlsx")
        w=load_workbook(sheet);v=load_workbook(sheet,data_only=True)
        assert w["Data"]["A1"].value==7 and w["Data"]["B1"].value=="=A1*3",(w["Data"]["A1"].value,w["Data"]["B1"].value)
        assert v["Data"]["B1"].value==21 and w["Second"]["A1"].value=="Second sheet"


    if kind in ("all","docx"):
        open_doc("OfficeWord")
        # Validate a native formatting bottom sheet and real engine command.
        tap("Format",20);find("Formatting",15);shot("word-native-format")
        tap("Center",15);time.sleep(1)
        # Native text composer inserts genuine Writer content at selection.
        tap("Text",20);find("Text to insert",15);shot("word-native-text")
        tap("Text to insert",15);shell("input","text","%sNativeText");time.sleep(.5)
        draft=find("Text to insert",10)
        assert "NativeText" in draft.get("text",""),"Native text field did not receive input"
        shot("word-native-text-filled")
        tap("Insert text into document",15);time.sleep(2);shot("word-native-inserted")
        # Tap the real document canvas, then type through Android keyboard input.
        tapxy(440,600);shell("input","keyevent","KEYCODE_MOVE_END");shell("input","text","%sFluxSigned")
        time.sleep(2);shot("word-typed")
        word=close_and_export("OfficeWord","docx")
        paragraphs=Document(word).paragraphs
        assert any("FluxSigned" in p.text for p in paragraphs),"Word content was not edited/saved"
        assert any("NativeText" in p.text for p in paragraphs),"Native text insertion did not reach Writer"
        from docx.enum.text import WD_ALIGN_PARAGRAPH
        assert any(p.alignment==WD_ALIGN_PARAGRAPH.CENTER for p in paragraphs),"Native Center formatting action did not reach engine"


    for n,original in source.items():
        assert adb("exec-out","cat","/sdcard/Download/"+n)==original,"Original changed: "+n
    print("Normal UI editing/export passed for",kind,"; originals unchanged.")
finally:
    shot("final")
    (screens/"crashes.txt").write_bytes(adb("logcat","-b","crash","-d"))
    (screens/"logcat.txt").write_bytes(adb("logcat","-d","-t","4000"))
    (screens/"ui.txt").write_text(str([(n.get("text"),n.get("content-desc"),n.get("bounds")) for n in nodes()]))
