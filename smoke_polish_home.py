"""Verify the requested Flux home carousel, icon preference and square FAB with actual Android UI."""
import re
import time

def verify_home_polish(h):
    adb,shell,find,tap,tap_tab,shot,back,nodes=(h[k] for k in ("adb","shell","find","tap","tap_tab","shot","back","nodes"))
    def bounds(n):
        return tuple(map(int,re.findall(r"\d+",n.get("bounds"))))
    def fab():
        n=find("Scan document")
        x,y,r,b=bounds(n)
        return r-x,b-y
    def query_prefix(prefix):
        return [n for n in nodes() if n.get("content-desc","").startswith(prefix) and bounds(n)[2]>bounds(n)[0]]
    # Prior tests have already populated PDFs and EPUBs. The carousel is a real
    # expandable PDF-only collection and both selected and peek cards respond.
    tap_tab("Home")
    find("Recent PDFs")
    first=query_prefix("Open PDF ")
    peek=query_prefix("Preview PDF ")
    assert first and peek,("Expected active PDF and next peek",[(n.get("text"),n.get("content-desc")) for n in nodes()])
    first_label=first[0].get("content-desc").split(",")[0]
    second_label=peek[0].get("content-desc").split(",")[0].replace("Preview PDF ","Open PDF ",1)
    shot("home-carousel")
    x,y,r,b=bounds(first[0])
    shell("input","swipe",r-20,(y+b)//2,x+28,(y+b)//2,450)
    time.sleep(1)
    active=find(second_label)
    assert first_label!=second_label
    shot("home-carousel-next")
    # A tap on a peek card must settle it into the large keyline, not open
    # an intermediate card or display a stale selection.
    next_peek=query_prefix("Preview PDF ")
    assert next_peek,("Missing peek after first swipe",second_label)
    third_label=next_peek[0].get("content-desc").split(",")[0].replace("Preview PDF ","Open PDF ",1)
    tap(next_peek[0].get("content-desc").split(",")[0]);third=find(third_label)
    assert bounds(third)[2]-bounds(third)[0]>bounds(next_peek[0])[2]-bounds(next_peek[0])[0]
    shot("home-carousel-tap")
    x,y,r,b=bounds(third)
    shell("input","swipe",x+28,(y+b)//2,r-20,(y+b)//2,450);time.sleep(1)
    find(second_label)
    # A click opens the selected actual PDF, not just another mock card.
    tap(second_label);find("PDF page 1",45);tap("Back")
    expanded=fab()
    assert expanded[0]>expanded[1]*1.5,expanded
    shell("input","swipe",420,1370,420,450,600)
    time.sleep(1)
    compact=fab()
    assert abs(compact[0]-compact[1])<=3 and 115<=compact[1]<=135,(expanded,compact)
    shot("fab-square")
    shell("input","swipe",430,400,430,1540,600);time.sleep(1)
    # Verify the measured FAB grows to fit enlarged system text, then restore.
    old_scale=shell("settings","get","system","font_scale").decode().strip()
    try:
        shell("settings","put","system","font_scale","1.35");time.sleep(2)
        find("Recent PDFs")
        larger=fab()
        assert larger[0]>expanded[0] and abs(larger[1]-expanded[1])<=3,(expanded,larger)
        shot("fab-large-font")
    finally:
        if old_scale in ("null",""):shell("settings","delete","system","font_scale")
        else:shell("settings","put","system","font_scale",old_scale)
        time.sleep(2)
    find("Recent PDFs")
    shot("header-standalone")
    # Click the actual app icon, then ensure the preference is persisted.
    tap("Flux Docs icon");shot("themed-header")
    prefs=shell("run-as","com.flux.docs.preview","cat","shared_prefs/settings.xml").decode()
    assert re.search(r'name="themedHeaderIcon"\s+value="true"',prefs),prefs
    tap_tab("Menu");tap("Preferences");find("Themed top icon")
    shot("themed-preferences")
    tap("Back")
    tap_tab("Library")
    tap("Document options");find("Share original");shot("document-options");back()
    # Native anchored menu retains actual sorting actions.
    tap("Name A–Z");find("Largest");shot("sort-menu");back()
    print("Flux polish: carousel swipes and opens selected PDF, anchored 56dp rounded-square FAB, themed header pref and expressive overlays verified.")
