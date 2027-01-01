"""Reader-specific Android emulator checks; call run(globals()) from smoke.py."""
import pathlib
import subprocess
import os
import re
import tempfile
import time

def make_reader_pdf(path):
    """Four numbered, searchable pages, preserving distinct page geometry."""
    pages=[]
    for i in range(4):
        content=f"BT /F1 30 Tf 60 740 Td (Flux Reader Page {i+1}) Tj ET".encode()
        pages.append((content,3+2*i,4+2*i))
    kids=" ".join(f"{p} 0 R" for _,p,_ in pages)
    objects=[b"<< /Type /Catalog /Pages 2 0 R >>",
             f"<< /Type /Pages /Kids [{kids}] /Count 4 >>".encode()]
    for content,page,stream in pages:
        objects.append(f"<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Resources << /Font << /F1 11 0 R >> >> /Contents {stream} 0 R >>".encode())
        objects.append(f"<< /Length {len(content)} >>\nstream\n".encode()+content+b"\nendstream")
    objects.append(b"<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>")
    b=b"%PDF-1.4\n";offsets=[]
    for i,o in enumerate(objects,1):
        offsets.append(len(b));b+=f"{i} 0 obj\n".encode()+o+b"\nendobj\n"
    xref=len(b);b+=f"xref\n0 {len(objects)+1}\n0000000000 65535 f \n".encode()+b"".join(f"{o:010d} 00000 n \n".encode() for o in offsets)+f"trailer\n<< /Size {len(objects)+1} /Root 1 0 R >>\nstartxref\n{xref}\n%%EOF\n".encode()
    pathlib.Path(path).write_bytes(b)

# Uses actual injected MotionEvents on the emulator, not a simulated Compose state change.
# Android's shell process is authorized to inject input just as shell 'input swipe' does.
_TOUCH_JAVA = """
import android.os.SystemClock;
import android.view.InputDevice;
import android.view.InputEvent;
import android.view.MotionEvent;
import java.lang.reflect.Method;
public final class ReaderTouch {
    private static Object manager;
    private static Method inject;
    private static long down;
    private static void init() throws Exception {
        Class<?> cls;
        try { cls=Class.forName("android.hardware.input.InputManagerGlobal"); }
        catch(ClassNotFoundException e) { cls=Class.forName("android.hardware.input.InputManager"); }
        manager=cls.getMethod("getInstance").invoke(null);
        inject=cls.getMethod("injectInputEvent",InputEvent.class,int.class);
    }
    private static void send(int action,float... xy) throws Exception {
        int n=xy.length/2;
        MotionEvent.PointerProperties[] props=new MotionEvent.PointerProperties[n];
        MotionEvent.PointerCoords[] coords=new MotionEvent.PointerCoords[n];
        for(int i=0;i<n;i++){
            props[i]=new MotionEvent.PointerProperties();
            props[i].id=i;props[i].toolType=MotionEvent.TOOL_TYPE_FINGER;
            coords[i]=new MotionEvent.PointerCoords();
            coords[i].x=xy[2*i];coords[i].y=xy[2*i+1];
            coords[i].pressure=1f;coords[i].size=1f;
        }
        MotionEvent e=MotionEvent.obtain(down,SystemClock.uptimeMillis(),action,n,props,coords,
            0,0,1f,1f,0,0,InputDevice.SOURCE_TOUCHSCREEN,0);
        try { if(!(Boolean)inject.invoke(manager,e,2))throw new IllegalStateException("Input injection rejected"); }
        finally { e.recycle(); }
    }
    private static void tap(float x,float y) throws Exception {
        down=SystemClock.uptimeMillis();
        send(MotionEvent.ACTION_DOWN,x,y);SystemClock.sleep(45);send(MotionEvent.ACTION_UP,x,y);
    }
    public static void main(String[] a) throws Exception {
        init();
        float x=Float.parseFloat(a[1]),y=Float.parseFloat(a[2]);
        if(a[0].equals("double")) {
            tap(x,y);SystemClock.sleep(85);tap(x,y);
        } else {
            float start=Float.parseFloat(a[3]),end=Float.parseFloat(a[4]);
            down=SystemClock.uptimeMillis();
            send(MotionEvent.ACTION_DOWN,x-start,y);
            send(MotionEvent.ACTION_POINTER_DOWN|(1<<MotionEvent.ACTION_POINTER_INDEX_SHIFT),x-start,y,x+start,y);
            for(int i=1;i<=16;i++){
                SystemClock.sleep(28);
                float span=start+(end-start)*i/16f;
                send(MotionEvent.ACTION_MOVE,x-span,y,x+span,y);
            }
            send(MotionEvent.ACTION_POINTER_UP|(1<<MotionEvent.ACTION_POINTER_INDEX_SHIFT),x-end,y,x+end,y);
            send(MotionEvent.ACTION_UP,x-end,y);
        }
    }
}
"""
def setup_touch(adb):
    sdk=pathlib.Path(os.environ.get("ANDROID_HOME") or os.environ["ANDROID_SDK_ROOT"])
    platform=sdk/"platforms/android-35/android.jar"
    d8=sdk/"build-tools/35.0.0/d8"
    with tempfile.TemporaryDirectory() as tmp:
        tmp=pathlib.Path(tmp)
        source=tmp/"ReaderTouch.java"
        source.write_text(_TOUCH_JAVA)
        subprocess.run(["javac","-source","8","-target","8","-cp",str(platform),"-d",str(tmp),str(source)],check=True)
        jar=tmp/"reader-touch.jar"
        subprocess.run([str(d8),"--lib",str(platform),"--output",str(jar),str(tmp/"ReaderTouch.class")],check=True)
        adb("push",str(jar),"/data/local/tmp/reader-touch.jar")

def run(h):
    adb,shell,find,tap,tap_tab,shot,open_picker=(h[k] for k in ("adb","shell","find","tap","tap_tab","shot","open_picker"))
    setup_touch(adb)
    def touch(*args):
        shell("CLASSPATH=/data/local/tmp/reader-touch.jar","app_process","/system/bin","ReaderTouch",*args)
        time.sleep(.7)
    def bounds(label):
        return tuple(map(int,re.findall(r"\d+",find(label).get("bounds"))))
    def center(label):
        x,y,r,b=bounds(label)
        return (x+r)//2,(y+b)//2
    def horizontal(label,direction):
        x,y,r,b=bounds(label);dy=(y+b)//2
        left=x+(r-x)*15//100;right=x+(r-x)*85//100
        shell("input","swipe",right if direction>0 else left,dy,left if direction>0 else right,dy,500)
        time.sleep(.9)
    make_reader_pdf("ReaderGesture.pdf")
    adb("push","ReaderGesture.pdf","/sdcard/Download/ReaderGesture.pdf")
    tap_tab("Home");tap("Import document");open_picker("ReaderGesture.pdf")
    find("PDF page 1",45);find("1 / 4")
    horizontal("PDF page 1",1)
    find("2 / 4");find("PDF page 2",45)
    horizontal("PDF page 2",-1)
    find("1 / 4")
    cx,cy=center("PDF page 1")
    touch("double",cx,cy);find("200%")
    shot("reader-double-zoom")
    touch("double",cx,cy);find("100%")
    # A real two-finger spread and contraction, with the zoom label checked after each.
    touch("pinch",cx,cy,45,105)
    z=next((n.get("text") for n in h["nodes"]() if re.fullmatch(r"\d+%",n.get("text","") or "")),None)
    assert z and int(z[:-1])>=150,("pinch did not increase zoom",z)
    shot("reader-pinch")
    touch("pinch",cx,cy,110,25);find("100%")
    tap("Reader menu");tap("Continuous vertical scrolling")
    find("PDF page 1",45)
    x,y,r,b=bounds("PDF page 1");cx=(x+r)//2
    shell("input","swipe",cx,y+(b-y)*83//100,cx,y+(b-y)*13//100,700)
    time.sleep(.75);find("2 / 4")
    shot("reader-continuous")
    tap("Bookmark page")
    # Switching layout keeps the current page. Returning opens the saved page.
    tap("Reader menu");tap("Horizontal swipe paging");find("2 / 4");find("PDF page 2",45)
    shot("reader-horizontal")
    tap("Reader menu");tap("Bookmarks and notes");find("Bookmark · 2");tap("Close")
    tap("Back")
    # Verify the last selected page and bookmark were persisted, not just rendered.
    import json
    index=json.loads(shell("run-as","com.flux.docs.preview","cat","files/documents/index.json"))
    d=next(d for d in index if d["title"]=="ReaderGesture" and not d.get("externalPath"))
    assert d.get("position")==1 and 1 in d.get("bookmarks",[]),d
    print("Reader horizontal swipes, double-tap zoom, two-finger pinch, continuous scrolling, layout switch and page/bookmark persistence verified.")
