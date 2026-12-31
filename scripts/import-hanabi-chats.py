#!/usr/bin/env python3
"""Copy Hanabi's Muse side chats (and Spaces) to the R1 over USB.

The Gadget history route imports the main chat only, with no list of side
chats. Hanabi (github.com/gabeochoa/hanabi) knows them -- its web import
stored each chat under its Muse session id -- so this reads that store,
writes the last 100 messages of each chat in the R1's display-history
format, plus a chats-import.json the app folds in when Chats is opened.
Chat text goes straight from this computer to the R1; nothing is printed.
"""
import json, os, re, subprocess, sys, tarfile, tempfile
from pathlib import Path

home = Path.home()
store = Path(os.environ.get("HANABI_CHAT_PROVIDER_DIR") or home / "Library/Application Support/hanabi/chat-providers") / "muse"
state_path = Path(os.environ.get("HANABI_MUSE_CONFIG_DIR") or home / ".config/hanabi") / "muse-gadget-state.json"
state = json.loads(state_path.read_text()) if state_path.exists() else {}
sessions = state.get("sessions") or {}
ok = re.compile(r"[A-Za-z0-9][A-Za-z0-9._-]{0,127}\Z")
uuid = re.compile(r"[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\Z", re.I)
chats = []
with tempfile.TemporaryDirectory() as tmp:
    out = Path(tmp); (out / "no_backup/chats").mkdir(parents=True)
    docs = []
    for f in store.glob("*.json"):
        if f.stem == "muse-main": continue
        session = sessions.get(f.stem) or (f.stem[5:] if f.stem.startswith("muse-") and uuid.match(f.stem[5:]) else "")
        if not ok.match(session): continue
        docs.append((session, json.loads(f.read_text())))
    # Live web order + pins when a Hanabi checkout is named; else last-scraped order/state.
    web = []; cookies = []
    hanabi = os.environ.get("HANABI_DIR")
    if hanabi:
        sys.path.insert(0, str(Path(hanabi) / "scripts"))
        import muse_bridge, run_muse
        cfg = muse_bridge.Config(); proc = None
        try:
            if not muse_bridge.cdp_up(cfg): proc = run_muse.launch_chrome(cfg, headless=True)
            with muse_bridge.browser_lock(cfg):
                with muse_bridge.Browser(cfg) as b:
                    b.threads()
                    b.page.call("Network.enable")
                    cookies = [c for c in b.page.call("Network.getAllCookies").get("cookies", []) if c["domain"].endswith(("muse.ai", "meta.ai"))]
                    web = b.page.evaluate("""(() => {let sec='',out=[];let r=document.querySelector('[data-testid=hatch-thread-row]');let p=r;for(let i=0;i<6;i++)p=p.parentElement;for(let e of p.querySelectorAll('*')){if(e.children.length===0&&['Channels','Side chats'].includes(e.innerText))sec=e.innerText;if(e.dataset&&e.dataset.testid==='hatch-thread-row')out.push({title:e.querySelector('[title]')?.title||'',channel:sec==='Channels',pinned:!!e.querySelector('p svg'),unread:e.innerText.includes('Unread updates')})}return out})()""") or []
        finally:
            if proc: run_muse.stop(proc)
        (home / ".config/hanabi/r1-web-order.json").write_text(json.dumps(web))
    elif (home / ".config/hanabi/r1-web-order.json").exists():
        web = json.loads((home / ".config/hanabi/r1-web-order.json").read_text())
    by = {x["title"]: (i, x) for i, x in enumerate(web)}
    docs.sort(key=lambda d: by.get(d[1].get("title"), (9999, {}))[0] if web else -(d[1].get("updated_at") or 0))
    for session, doc in docs:
        turns = []
        for m in (doc.get("messages") or [])[-100:]:
            text = m.get("text") or ""
            if not text: continue
            if m.get("role") == "user": turns.append({"translation_target": None, "user": text, "replies": []})
            elif m.get("role") == "assistant":
                if not turns: turns.append({"translation_target": None, "user": None, "replies": []})
                turns[-1]["replies"].append({"id": str(m.get("id") or len(turns[-1]["replies"])), "text": text})
        (out / "no_backup/chats" / (session + ".json")).write_text(json.dumps(turns))
        x = by.get(doc.get("title"), (0, {}))[1]
        chats.append({"session": session, "title": doc.get("title") or "Chat", "pinned": bool(x.get("pinned")), "channel": bool(x.get("channel")), "unread": bool(x.get("unread"))})
    if cookies: (out / "no_backup/web-cookies.json").write_text(json.dumps(cookies))
    (out / "no_backup/chats-import.json").write_text(json.dumps({"chats": chats, "spaces": state.get("spaces") or {}}))
    if not chats: sys.exit("No Hanabi Muse side chats found.")
    tar = out / "in.tar"
    with tarfile.open(tar, "w") as t: t.add(out / "no_backup", arcname="no_backup")
    r = subprocess.run([os.environ.get("ADB", "adb"), "shell", "run-as", "dev.cameronpak.muser1", "tar", "-xf", "-"], stdin=open(tar, "rb"))
    if r.returncode: sys.exit("Copy failed (is the R1 plugged in, with a debug build?).")
print(f"Copied {len(chats)} side chats. On the R1: swipe up, Conversation.")
