"""Prototype only: exercise the real Collabora native engine from Flux Docs.

The fixtures are synthetic and generated in the CI runner. No user documents
and no external office server are involved.
"""
import hashlib
import io
import json
import os
import pathlib
import re
import subprocess as sp
import time
import urllib.request
import xml.etree.ElementTree as ET
import zipfile

from docx import Document
from openpyxl import Workbook, load_workbook
from openpyxl.chart import BarChart, Reference
from pptx import Presentation
from pptx.util import Inches
import websocket

PKG="com.flux.docs.preview"
ADDON="com.flux.docs.office.preview"
screens=pathlib.Path("office-screens")
screens.mkdir(exist_ok=True)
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
def index():
    return json.loads(shell("run-as",PKG,"cat","files/documents/index.json"))
def copy_bytes(doc):
    return adb("exec-out","run-as",PKG,"cat","files/documents/"+doc["id"]+"."+doc["type"])

class Editor:
    def __init__(self):
        deadline=time.monotonic()+210
        self.port=None; self.ws=None; self.serial=0
        while time.monotonic()<deadline:
            pid=shell("pidof",ADDON).decode().strip().split()
            if pid:
                try:
                    self.port=adb("forward","tcp:0","localabstract:webview_devtools_remote_"+pid[0]).decode().strip()
                    with urllib.request.urlopen("http://127.0.0.1:"+self.port+"/json",timeout=5) as res:
                        targets=json.load(res)
                    target=next((t for t in targets if "cool.html" in t.get("url","")),None)
                    if target:
                        endpoint=target["webSocketDebuggerUrl"]
                        self.ws=websocket.create_connection(endpoint,timeout=30,suppress_origin=True)
                        if self.evaluate("!!(window.app && app.map && app.map._docLayer && app.map._docLoaded && app.map.sendUnoCommand)"):
                            return
                except (OSError,ValueError,websocket.WebSocketException,sp.SubprocessError):
                    pass
                self.close()
            time.sleep(2)
        raise AssertionError("Embedded native Office editor never became ready")
    def evaluate(self,expression):
        self.serial+=1
        self.ws.send(json.dumps({"id":self.serial,"method":"Runtime.evaluate","params":{"expression":expression,"returnByValue":True,"awaitPromise":True}}))
        while True:
            r=json.loads(self.ws.recv())
            if r.get("id")!=self.serial:continue
            if "error" in r or r.get("result",{}).get("exceptionDetails"):
                raise AssertionError(r)
            return r["result"]["result"].get("value")
    def enter_edit(self):
        # Mobile opens writable documents in view mode by design. Click the
        # actual pencil control rather than modifying editor permissions.
        deadline=time.monotonic()+45
        while time.monotonic()<deadline:
            if self.evaluate("app.map.isEditMode()"):
                time.sleep(2)
                return
            clicked=self.evaluate("""(() => {
                const b=document.getElementById('mobile-edit-button');
                if (!b || !b.getClientRects().length ||
                    getComputedStyle(b).visibility==='hidden') return false;
                b.click(); return true;
            })()""")
            if clicked:
                time.sleep(3)
            else:
                time.sleep(.5)
        raise AssertionError("Native document did not enter edit mode: "+str(self.evaluate("app.map._permission")))
    def save(self):
        # Collabora's toolbar uses this native save protocol, not .uno:Save.
        assert self.evaluate("app.map.isEditMode()")
        self.evaluate("app.map.save(false,false); true")
        time.sleep(2)
    def uno(self,command,args=None):
        self.evaluate("app.map.sendUnoCommand("+json.dumps(command)+(","+json.dumps(args) if args else "")+"); true")
        time.sleep(1)
    def close(self):
        if self.ws:
            self.ws.close();self.ws=None
        if self.port:
            adb("forward","--remove","tcp:"+self.port);self.port=None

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

def wait_change(doc,src,timeout=70):
    end=time.monotonic()+timeout
    while time.monotonic()<end:
        data=copy_bytes(doc)
        if data!=src and data.startswith(b"PK"):
            return data
        time.sleep(1)
    raise AssertionError("Native editor did not save changed Office file to the Flux copy: "+doc["title"])

def open_doc(title,source):
    start_base();tap("Library");tap("Search documents");shell("input","text",title);shell("input","keyevent",4)
    # The query field itself contains the same text as the result row.
    # Select the actual document card (a non-editable text node below the field).
    result=None
    deadline=time.monotonic()+45
    while time.monotonic()<deadline:
        candidates=[n for n in nodes() if n.get("text","").strip()==title and n.get("class")!="android.widget.EditText"]
        if candidates:
            result=max(candidates,key=lambda n:int(re.findall(r"\d+",n.get("bounds"))[1]))
            break
        time.sleep(.4)
    assert result is not None,("Missing document row",title)
    a,b,c,d=map(int,re.findall(r"\d+",result.get("bounds")))
    shell("input","tap",(a+c)//2,(b+d)//2);time.sleep(.75)
    find("Edit a copy",60);shot("office-panel-"+title);tap("Edit a copy")
    editor=Editor()
    copies=[d for d in index() if d["title"]==title+" (editable copy)" and not d.get("externalPath")]
    assert len(copies)==1,copies
    doc=copies[0]
    assert copy_bytes(doc)==source,"Initial edit copy differs from source"
    editor.enter_edit()
    return doc,editor

def close_editor(editor,export_doc=None):
    editor.close()
    shell("input","keyevent",4);time.sleep(3)
    start_base()
    if export_doc is not None:
        # Export the final native save after returning from the editor;
        # closing can trigger a second serialization with different ZIP metadata.
        find(export_doc["title"],20)
        current=copy_bytes(export_doc)
        assert current.startswith(b"PK") and current!=source["OfficeWord.docx"]
        with zipfile.ZipFile(io.BytesIO(current)) as z:
            xml=z.read("word/document.xml")
            assert b"Editable native paragraph" in xml and b"<w:b" in xml
        tap("Save a copy")
        # Explicitly choose Downloads and a simple unique filename rather
        # than guessing a provider-generated name or accepting another folder.
        try:
            tap("Show roots",5)
        except AssertionError:
            try:tap("Open from",5)
            except AssertionError:pass
        tap("Downloads",15)
        find("Downloads",15)
        picker_nodes=nodes()
        fields=[n for n in picker_nodes if n.get("class")=="android.widget.EditText"]
        assert len(fields)==1,[(n.get("text"),n.get("resource-id")) for n in picker_nodes]
        a,b,c,d=map(int,re.findall(r"\d+",fields[0].get("bounds")))
        shell("input","tap",(a+c)//2,(b+d)//2)
        shell("input","keyevent","KEYCODE_MOVE_END")
        for _ in range(len(fields[0].get("text",""))+2):shell("input","keyevent","KEYCODE_DEL")
        shell("input","text","FluxOfficeExport.docx")
        shell("input","keyevent",4)
        shot("office-export-picker")
        tap("SAVE")
        exported="/sdcard/Download/FluxOfficeExport.docx"
        local_export=pathlib.Path("verified-export.docx")
        last_error=""
        for _ in range(30):
            try:
                adb("pull",exported,str(local_export))
                actual=local_export.read_bytes()
                current=copy_bytes(export_doc)
                if actual==current and actual.startswith(b"PK"):
                    # Reopen the exported document, independently of its private copy.
                    reopened=Document(local_export)
                    with zipfile.ZipFile(local_export) as z:
                        xml=z.read("word/document.xml")
                        assert b"Editable native paragraph" in xml and b"<w:b" in xml
                    assert any("Editable native paragraph" in p.text for p in reopened.paragraphs)
                    break
                last_error=f"actual={len(actual)}/{hashlib.sha256(actual).hexdigest()}, private={len(current)}/{hashlib.sha256(current).hexdigest()}"
            except (sp.CalledProcessError,OSError) as exc:last_error=str(exc)
            time.sleep(1)
        else:
            print("Downloads contents:",shell("ls","-la","/sdcard/Download").decode())
            print("Final picker/UI:",[(n.get("text"),n.get("content-desc")) for n in nodes() if n.get("text") or n.get("content-desc")])
            raise AssertionError("SAF exported Office file differs from native editor save: "+last_error)
        shot("office-exported")
    # Close the base Office panel to return to the library for the next file.
    try:tap("Back",10)
    except AssertionError:pass
    # Reset the retained search field.
    tap("Library")
    try:tap("Clear",5)
    except AssertionError:pass

try:
    shell("wm","size","900x2000");shell("wm","density","360")
    shell("cmd","uimode","night","yes")
    adb("install","app/build/outputs/apk/debug/app-debug.apk")
    adb("install","office-addon/build/outputs/apk/debug/office-addon-debug.apk")
    source=make_fixtures()
    for n in source:adb("push",n,"/sdcard/Download/"+n)
    # The add-on has no Internet permission; explicitly disconnect the test
    # device as an independent check that the engine and all editing are local.
    shell("svc","wifi","disable");shell("svc","data","disable")
    shell("appops","set","--uid",PKG,"MANAGE_EXTERNAL_STORAGE","allow")
    start_base();tap("Library")
    for title in ("OfficeWord","OfficeSheet","OfficeSlides"):find(title,60)
    shot("office-device-discovery")
    # Word: the normal toolbar dispatch path applies rich bold formatting,
    # then the native office save serializes a real DOCX into the granted copy.
    doc,editor=open_doc("OfficeWord",source["OfficeWord.docx"])
    shot("word-native")
    editor.uno(".uno:SelectAll");editor.uno(".uno:Bold");editor.save()
    edited=wait_change(doc,source["OfficeWord.docx"])
    pathlib.Path("edited-docx.docx").write_bytes(edited)
    with zipfile.ZipFile("edited-docx.docx") as z:
        xml=z.read("word/document.xml")
        assert b"Editable native paragraph" in xml and b"<w:b" in xml,xml[:1200]
    shot("word-formatted");close_editor(editor,doc)
    # Calc: actual native cell entry and formula recalculation, not an XML stub.
    doc,editor=open_doc("OfficeSheet",source["OfficeSheet.xlsx"])
    shot("excel-native")
    editor.uno(".uno:GoToCell",{"ToPoint":{"type":"string","value":"A1"}})
    editor.uno(".uno:EnterString",{"StringName":{"type":"string","value":"7"}})
    editor.save();edited=wait_change(doc,source["OfficeSheet.xlsx"])
    pathlib.Path("edited-xlsx.xlsx").write_bytes(edited)
    normal=load_workbook("edited-xlsx.xlsx",data_only=False)
    cached=load_workbook("edited-xlsx.xlsx",data_only=True)
    assert normal["Data"]["A1"].value==7 and normal["Data"]["B1"].value=="=A1*2"
    assert cached["Data"]["B1"].value==14,cached["Data"]["B1"].value
    assert normal["Second"]["A1"].value=="Second sheet"
    shot("excel-formula");close_editor(editor)
    # Impress: insert a real new slide in the existing deck and serialize PPTX.
    doc,editor=open_doc("OfficeSlides",source["OfficeSlides.pptx"])
    shot("powerpoint-native")
    editor.uno(".uno:InsertPage");editor.save()
    edited=wait_change(doc,source["OfficeSlides.pptx"])
    pathlib.Path("edited-pptx.pptx").write_bytes(edited)
    assert len(Presentation("edited-pptx.pptx").slides)==2
    shot("powerpoint-edit");close_editor(editor)
    for n,original in source.items():
        assert adb("exec-out","cat","/sdcard/Download/"+n)==original,"Original device file changed: "+n
    print("Integrated on-device Collabora proof passed Word rich formatting, Excel cell edit and native formula recalculation, PowerPoint insert slide, saved Word copy exported with SAF, all original files unchanged, offline.")
finally:
    shot("office-final")
    (screens/"crashes.txt").write_bytes(adb("logcat","-b","crash","-d"))
    (screens/"office-log.txt").write_bytes(adb("logcat","-d","-t","2500"))
