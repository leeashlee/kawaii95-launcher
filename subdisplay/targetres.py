"""How our overlay layout refers to com.hnlens.app.subdisplay's resources.

Android loads an overlay as its own runtime package and rewrites every 0x7f reference inside
the overlay's XML: either to the TARGET resource of the same name (through the idmap, when the
overlay declares that name), or else to the overlay's own runtime package. So, tested on the
phone (Android 14):
  - our own resources (fonts, pet, chrome drawables) are plain overlay resources, named k95_*;
  - every OEM id and attr the layout uses is DECLARED in the overlay under the same name and
    listed in the overlay's resourcesMap by reference (resources_map), so Android rewrites our
    layout's references to the OEM's numbers (that's what the OEM code looks up);
  - OEM strings are inlined (English, the phone's locale): declaring them would replace the
    OEM's text in every language;
  - ids whose names R8 stripped can't be mapped; the code never looks them up (only
    layout_below/above use them), so they become our own `k95_h7f......` ids.
"""
import re


def parse_dump(text):
    """aapt2 `dump resources` -> {"attr/x": {"id", "type", "name", "fmt", "values", "default"}}"""
    res, cur, multi = {}, None, None
    for line in text.splitlines():
        if multi is not None:   # a default string that spans lines
            if line.endswith('"'):
                cur["default"] = "\n".join(multi + [line.strip()[:-1]]); multi = None
            else:
                multi.append(line.strip())
            continue
        m = re.match(r'\s+\(\) "([^"]*)$', line)
        if m and cur is not None and cur["type"] == "string":
            multi = [m.group(1)]
            continue
        m = re.match(r"\s+resource (0x[0-9a-f]{8}) (\w+)/(\S+)", line)
        if m:
            cur = {"id": m.group(1), "type": m.group(2), "name": m.group(3), "fmt": None, "values": [],
                   "default": None}
            res[f"{m.group(2)}/{m.group(3)}"] = cur
            continue
        if cur is None:
            continue
        m = re.match(r"\s+\(\) \(attr\) type=([\w|]+)", line)
        if m:
            cur["fmt"] = m.group(1)
            continue
        m = re.match(r'\s+\(\) "(.*)"$', line)
        if m and cur["type"] == "string":
            cur["default"] = m.group(1)
            continue
        m = re.match(r"\s+(?:(\w+)\()?(0x[0-9a-f]{8})\)?=(0x[0-9a-f]{8})$", line)
        if m and cur["type"] == "attr":
            name = m.group(1) or ("v" + str(int(m.group(3), 16)))
            cur["values"].append((name, int(m.group(3), 16)))
    return res


def resources_map(res, own_and_declared):
    """res/xml/k95_overlays.xml for <overlay android:resourcesMap>: every resource of ours whose
    name exists in the target is mapped by REFERENCE. Only reference mappings make Android rewrite
    our layout's @id/main, app:textSize, ... to the OEM's numbers; plain name matching overlays
    the values but leaves our layout pointing at our own copies (findViewById(R.id.main) == null)."""
    items = [f'  <item target="{r}" value="@{r}"/>' for r in sorted(own_and_declared) if r in res]
    return '<overlay>\n' + "\n".join(items) + "\n</overlay>\n"


def declarations(xml, res, own):
    """values XML declaring every OEM id/attr the layout references (so the idmap maps them)."""
    out = []
    ids = sorted(set(re.findall(r'"@\+?id/(\w+)"', xml)))
    for name in ids:
        if not name.startswith("k95_") and f"id/{name}" not in res:
            raise SystemExit(f"id/{name} is not in the target")
        out.append(f'  <item type="id" name="{name}"/>')
    for name in sorted(set(re.findall(r"\bapp:(\w+)=", xml))):
        e = res.get(f"attr/{name}")
        if e is None:
            raise SystemExit(f"attr/{name} is not in the target")
        fmt = e["fmt"] or "reference"
        kinds = [f for f in fmt.split("|") if f not in ("enum", "flags")]
        tag = "flag" if "flags" in fmt else "enum"
        inner = "".join(f'<{tag} name="{n}" value="{v}"/>' for n, v in e["values"])
        fa = f' format="{"|".join(kinds)}"' if kinds else ""
        out.append(f'  <attr name="{name}"{fa}>{inner}</attr>')
    # every other @type/name must be one we define ourselves
    for typ, name in set(re.findall(r'"@(color|drawable|string|dimen|style|font|raw)/(\w+)"', xml)):
        if f"{typ}/{name}" not in own:
            raise SystemExit(f"@{typ}/{name} is neither ours nor declared: it would point nowhere")
    return "<resources>\n" + "\n".join(out) + "\n</resources>\n"
