#!/usr/bin/env python3
"""Prepare an internal, source-matched Collabora Android integration prototype.

Uses verified upstream, openly licensed snapshot binaries to avoid rebuilding
LibreOffice during the experiment. Do not distribute as a production branded
release: replace with a reproducible unbranded upstream source build and review
all bundled licensing notices first.
"""
import argparse, hashlib, pathlib, re, shutil, subprocess, tempfile, urllib.request, zipfile

REV = "83914ad49fd69f354adfcf0e218f4043d199a7bd"
UPSTREAM = "https://github.com/CollaboraOnline/online.mirror.git"
BASE = "https://www.collaboraoffice.com/downloads/fdroid/repo/"
PREFIX = "collabora-office-mobile-26.04.8.0-1064-snapshot"
SUFFIX = f"2027-01-01-{REV}.apk"
DIGESTS = {
    "x86_64": "a19ec6bad567af6bbf5f47effad62dce56db64fbbe50a021311bd468c497c167",
    "arm64-v8a": "18635f63ad85cf2019e6390b604bc9aa6affe39fe83a1c04b8ec7f9ad28bdf45",
}
R8_URL = "https://storage.googleapis.com/r8-releases/raw/9.3.16/keepanno-annotations.jar"
R8_SHA = "52b4929e72b3098f5742570bf3b4d21e6e7312d2587f3b5c7597a41f42721062"

def sha(path):
    digest=hashlib.sha256()
    with path.open("rb") as f:
        for b in iter(lambda:f.read(1024*1024),b""):digest.update(b)
    return digest.hexdigest()

def verified_download(url, target, expected):
    if target.exists() and sha(target)==expected:return
    tmp=target.with_suffix(target.suffix+".part")
    try:
        subprocess.run(["curl","-fL","--retry","3","--max-time","600",url,"-o",str(tmp)],check=True)
        if sha(tmp)!=expected:raise RuntimeError("Upstream artifact SHA-256 mismatch")
        tmp.replace(target)
    finally:tmp.unlink(missing_ok=True)

def clone_sparse(directory):
    directory.mkdir(parents=True)
    subprocess.run(["git","init","-q",str(directory)],check=True)
    subprocess.run(["git","-C",str(directory),"remote","add","origin",UPSTREAM],check=True)
    subprocess.run(["git","-C",str(directory),"config","core.sparseCheckout","true"],check=True)
    (directory/".git/info/sparse-checkout").write_text(
        "/android/lib/src/main/java/\n/android/lib/src/main/res/\n/COPYING\n/README.md\n")
    subprocess.run(["git","-C",str(directory),"fetch","--depth","1","--filter=blob:none","origin",REV],check=True)
    subprocess.run(["git","-C",str(directory),"checkout","--detach","FETCH_HEAD"],check=True)

def extract_safe(apk,generated,abi):
    with zipfile.ZipFile(apk) as z:
        for member in z.infolist():
            name=member.filename
            parts=pathlib.PurePosixPath(name).parts
            if name.endswith("/") or not parts or any(x in ("..",".","/") for x in parts) or name.startswith("/") or "\\" in name:
                continue
            if parts[0]=="assets" and len(parts)>1 and parts[1]!="dexopt":
                dest=generated.joinpath(*parts)
            elif len(parts)==3 and parts[0] in ("lib","jni") and parts[1]==abi and name.endswith(".so"):
                dest=generated/"jni"/abi/parts[2]
            else:continue
            dest.parent.mkdir(parents=True,exist_ok=True)
            with z.open(member) as src,dest.open("wb") as out:shutil.copyfileobj(src,out,1024*1024)
    if not (generated/"jni"/abi/"liblo-native-code.so").is_file():raise RuntimeError("Missing actual LibreOffice native engine")
    if not (generated/"assets/dist/cool.html").is_file():raise RuntimeError("Missing editor UI")
    if not (generated/"assets/license.html").is_file() or not (generated/"assets/notice.txt").is_file():
        raise RuntimeError("Missing upstream license materials")

def main():
    p=argparse.ArgumentParser()
    p.add_argument("--abi",choices=DIGESTS,required=True)
    p.add_argument("--application-id",default="com.flux.docs.office.preview")
    p.add_argument("--apk",type=pathlib.Path)
    p.add_argument("--built-aar",type=pathlib.Path,help="AAR compiled locally by build_source_engine.sh")
    p.add_argument("--source",type=pathlib.Path)
    p.add_argument("--keepanno",type=pathlib.Path)
    args=p.parse_args()
    if not re.fullmatch(r"[A-Za-z0-9_.]+",args.application_id):raise ValueError("Invalid application ID")
    addon=pathlib.Path(__file__).resolve().parent.parent
    cache=addon/"build/upstream";cache.mkdir(parents=True,exist_ok=True)
    output=addon/"build/prepared"
    if args.built_aar and (args.apk or not args.source):
        raise ValueError("Provide exact source checkout and one locally built AAR")
    apk=args.built_aar or args.apk or cache/f"{PREFIX}-{args.abi}-{SUFFIX}"
    if args.built_aar:
        record=apk.with_suffix(".provenance.txt")
        if not record.is_file() or record.read_text().splitlines()[:3]!=[REV,args.abi,sha(apk)]:
            raise RuntimeError("Missing source build provenance / AAR checksum mismatch")
    elif args.apk:
        if sha(apk)!=DIGESTS[args.abi]:raise RuntimeError("Supplied APK checksum mismatch")
    else:verified_download(BASE+f"{PREFIX}-{args.abi}-{SUFFIX}",apk,DIGESTS[args.abi])
    source=args.source or cache/"source"
    if not source.exists():clone_sparse(source)
    actual=subprocess.check_output(["git","-C",str(source),"rev-parse","HEAD"],text=True).strip()
    if actual!=REV:raise RuntimeError("Upstream source revision mismatch")
    keep=args.keepanno or cache/"keepanno-annotations.jar"
    if args.keepanno:
        if sha(keep)!=R8_SHA:raise RuntimeError("Annotation dependency checksum mismatch")
    else:verified_download(R8_URL,keep,R8_SHA)
    # Entire generated directory is private build output and rebuildable.
    if output.exists():shutil.rmtree(output)
    output.mkdir(parents=True)
    shutil.copytree(source/"android/lib/src/main/java",output/"java")
    shutil.copytree(source/"android/lib/src/main/res",output/"res")
    # Upstream locale files retain this label although default strings omit it.
    values=output/"res/values"
    if not any(re.search(r'<string\s+name="saving"(?:\s|>)',p.read_text()) for p in values.glob("*.xml")):
        (values/"flux_saving.xml").write_text('<?xml version="1.0" encoding="utf-8"?>\n<resources><string name="saving">Saving…</string></resources>\n')
    # Given an explicit content URI grant, broad legacy storage permission is unnecessary.
    lo=output/"java/org/libreoffice/androidlib/LOActivity.java"
    text=lo.read_text()
    needle="if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU && ContextCompat.checkSelfPermission"
    assert text.count(needle)==1,"Expected upstream read-storage check"
    text=text.replace(needle,"if ((getIntent().getFlags() & Intent.FLAG_GRANT_READ_URI_PERMISSION) == 0 && Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU && ContextCompat.checkSelfPermission")
    lo.write_text(text)
    extract_safe(apk,output,args.abi)
    subprocess.run(["python3",str(addon/"tools/apply_flux_ui.py"),str(output)],check=True)
    shutil.copyfile(keep,output/"keepanno-annotations.jar")
    shutil.copyfile(source/"COPYING",output/"assets/upstream-source-license.txt")
    fonts=output/"assets/unpack/etc/fonts/fonts.conf"
    if fonts.exists():
        text=fonts.read_text()
        text=re.sub(r"/data/data/com\.collabora\.libreoffice(?:\.snapshot)?/",f"/data/data/{args.application_id}/",text)
        fonts.write_text(text)
    if args.built_aar:
        provenance="Locally compiled unbranded Office engine\n"+record.read_text()
        mode="source-built"
    else:
        provenance=f"Internal prototype using official Collabora snapshot {REV}\nArtifact SHA-256: {DIGESTS[args.abi]}\n"
        mode="snapshot-prototype"
    (output/"assets/flux-engine-provenance.txt").write_text(provenance+f"Source: {UPSTREAM[:-4]}/tree/{REV}\nUpstream MPL and third-party notices included.\n")
    (output/".prepared").write_text(f"{REV}\n{args.abi}\n{args.application_id}\n{mode}\n")
    print("Prepared actual LibreOffice native engine, matching editor code and assets for",args.abi)
if __name__=="__main__": main()
