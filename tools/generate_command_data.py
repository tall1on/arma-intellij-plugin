#!/usr/bin/env python3
"""Regenerate the bundled SQF command syntax definitions and documentation.

Sources (both public, no credentials needed):
  * Upstream syntax XML (2020, battle-tested against this plugin's format):
    https://github.com/kayler-renslow/arma-commands-syntax  (command_xml/*.xml)
  * Current Arma 3 command list with typed signatures, scraped from the wiki
    mirror: data/wiki_index.json in
    https://github.com/Mallen-git/Arma-3-SQF-Linter (meta.version = Arma 3 ver)

Behaviour:
  * Copies every upstream <command>.xml into syntax/ (operators/ untouched).
  * For commands present in the current wiki data but missing upstream
    (i.e. added after 2020), generates an equivalent syntax XML from the
    typed signatures.
  * Regenerates raw_doc/commands-doc/ and raw_doc/bis-functions-doc/
    (lookup.list + one HTML fragment per command/function) from the wiki data.

Run from the repository root:
    python tools/generate_command_data.py [--wiki-index PATH] [--upstream DIR]
"""

import argparse
import atexit
import json
import re
import shutil
import subprocess
import sys
import tempfile
import urllib.request
import xml.etree.ElementTree as ET
from pathlib import Path

REPO = Path(__file__).resolve().parent.parent
SYNTAX_DIR = REPO / "syntax"
RAW_DOC_DIR = REPO / "raw_doc"
WIKI_INDEX_URL = (
    "https://raw.githubusercontent.com/Mallen-git/Arma-3-SQF-Linter"
    "/main/data/wiki_index.json"
)
UPSTREAM_REPO = "https://github.com/kayler-renslow/arma-commands-syntax"

# Mallen wiki_index type names -> plugin ValueType.BaseType enum names.
# HashMap (Arma 3 2.14+) and TryType are additions to ValueType.BaseType.
TYPE_MAP = {
    "Nothing": "NOTHING",
    "Anything": "ANYTHING",
    "Array": "ARRAY",
    "Boolean": "BOOLEAN",
    "Code": "CODE",
    "Config": "CONFIG",
    "Control": "CONTROL",
    "Display": "DISPLAY",
    "Group": "GROUP",
    "HashMap": "HASHMAP",
    "Location": "LOCATION",
    "Namespace": "NAMESPACE",
    "Number": "NUMBER",
    "Object": "OBJECT",
    "ScriptHandle": "SCRIPT_HANDLE",
    "Side": "SIDE",
    "String": "STRING",
    "StructuredText": "STRUCTURED_TEXT",
    "Task": "TASK",
    "TeamMember": "TEAM_MEMBER",
    "DiaryRecord": "DIARY_RECORD",
    "NetObject": "NET_OBJECT",
    "ForType": "FOR",
    "IfType": "IF",
    "SwitchType": "SWITCH",
    "TryType": "TRY",
    "WhileType": "WHILE",
    "WithType": "WITH",
}

IDENT_RE = re.compile(r"^[A-Za-z_][A-Za-z0-9_]*$")
NAME_IN_SIG_RE = re.compile(r"([A-Za-z_][A-Za-z0-9_]*)\s*:")


def plugin_type(mallen_type):
    try:
        return TYPE_MAP[mallen_type]
    except KeyError:
        raise ValueError(f"Unmapped Mallen type: {mallen_type!r} (add to TYPE_MAP)")


def xml_escape(text):
    return (
        text.replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace('"', "&quot;")
    )


def xml_escape_attr(text):
    """Escape for a single-quoted XML attribute value."""
    return xml_escape(text).replace("'", "&apos;")


def param_element(types, name, optional, order, indent="        "):
    """Build a <param> element (with alt-types for polymorphic types)."""
    if not types:
        types = ["Anything"]
    opt = "t" if optional else "f"
    head = (
        f"{indent}<param type='{plugin_type(types[0])}' name='{xml_escape_attr(name)}' "
        f"optional='{opt}' order='{order}'>"
    )
    if len(types) == 1:
        return f"{head}</param>\n"
    alts = "".join(
        f"<t type='{plugin_type(t)}'/>" for t in types[1:]
    )
    return f"{head}<alt-types>{alts}</alt-types></param>\n"


def side_element(types, tuple_spec, names, order, default_names, owner):
    """Build param/array XML for one side (left/right) of a signature."""
    if tuple_spec:
        elems = tuple_spec.get("elems", [])
        parts = [f"        <array unbounded='f' optional='f' order='{order}'>\n"]
        for i, elem in enumerate(elems):
            name = names[i] if i < len(names) and names[i] else f"arg{i + 1}"
            parts.append(
                param_element(
                    elem.get("types") or ["Anything"],
                    name,
                    bool(elem.get("optional")),
                    i,
                    indent="          ",
                )
            )
        parts.append("        </array>\n")
        return "".join(parts)
    name = names[0] if names else default_names
    return param_element(types, name, False, order)


def generate_syntax_xml(command):
    """Generate syntax XML text for one Mallen command entry, or None."""
    typed_sigs = command.get("typed_signatures") or []
    if not typed_sigs:
        return None

    name = command["name"]
    since = command.get("since") or ""
    version_match = re.search(r"(\d+\.\d+)", since)
    version = version_match.group(1) if version_match else ""

    # Align text signatures with typed signatures by arity occurrence order.
    text_by_arity = {}
    for sig in command.get("signatures") or []:
        text_by_arity.setdefault(sig.get("arity"), []).append(sig.get("signature", ""))
    arity_seen = {}

    seen = set()
    syntax_blocks = []
    for sig in typed_sigs:
        key = json.dumps(sig, sort_keys=True)
        if key in seen:
            continue
        seen.add(key)

        arity = sig.get("arity")
        idx = arity_seen.get(arity, 0)
        arity_seen[arity] = idx + 1
        text_sig = ""
        candidates = text_by_arity.get(arity) or []
        if idx < len(candidates):
            text_sig = candidates[idx]
        sig_names = NAME_IN_SIG_RE.findall(text_sig)

        block = ["    <syntax>\n"]
        # Return value. SQFCommandSyntaxXMLLoader reads <alt-types> as a child of
        # <value> (not of <return>), so nest polymorphic types inside <value>.
        ret_types = sig.get("ret") or ["Nothing"]
        block.append("      <return>")
        value_open = f"<value type='{plugin_type(ret_types[0])}' order='0'>"
        if len(ret_types) > 1:
            alts = "".join(f"<t type='{plugin_type(t)}'/>" for t in ret_types[1:])
            block.append(f"{value_open}<alt-types>{alts}</alt-types></value>")
        else:
            block.append(f"{value_open}</value>")
        block.append("</return>\n")

        if arity == "binary":
            left_names = sig_names[:1]
            right_names = sig_names[1:]
            block.append(
                side_element(
                    sig.get("left") or ["Anything"], None, left_names, 0, "left", name
                )
            )
            block.append(
                side_element(
                    sig.get("right") or ["Anything"],
                    sig.get("right_tuple"),
                    right_names,
                    1,
                    "right",
                    name,
                )
            )
        elif arity == "unary":
            block.append(
                side_element(
                    sig.get("right") or ["Anything"],
                    sig.get("right_tuple"),
                    sig_names,
                    1,
                    "right",
                    name,
                )
            )
        elif arity == "nular":
            pass
        else:
            continue
        block.append("    </syntax>\n")
        syntax_blocks.append("".join(block))

    if not syntax_blocks:
        return None
    return (
        "<?xml version='1.0' encoding='UTF-8'?>\n"
        f"<command name='{xml_escape_attr(name)}' version='{version}' game='arma3' format='1'>"
        + "".join(syntax_blocks)
        + "</command>\n"
    )


def md_lite_to_html(text):
    """Escape HTML, then convert the small markdown subset used in descriptions."""
    escaped = xml_escape(text or "")
    escaped = re.sub(r"\[([^\]]+)\]\(([^)\s]+)\)", r'<a href="\2">\1</a>', escaped)
    escaped = escaped.replace("`", "")
    escaped = re.sub(r"\*\*([^*]+)\*\*", r"<b>\1</b>", escaped)

    out = []
    in_list = False
    for line in escaped.split("\n"):
        stripped = line.strip()
        if stripped.startswith("* ") or stripped.startswith("- "):
            if not in_list:
                out.append("<ul>")
                in_list = True
            out.append(f"<li>{stripped[2:].strip()}</li>")
            continue
        if in_list:
            out.append("</ul>")
            in_list = False
        if stripped:
            out.append(stripped + "<br/>")
    if in_list:
        out.append("</ul>")
    return "\n".join(out)


def doc_html(entry, kind_label):
    name = entry.get("name", "?")
    parts = [f"<b>{xml_escape(name)}</b><br/>"]
    for sig in entry.get("signatures") or []:
        parts.append(f"<code>{xml_escape(sig.get('signature', ''))}</code><br/>")
    desc = md_lite_to_html(entry.get("desc") or "")
    if desc:
        parts.append(desc)
    meta_bits = []
    if entry.get("since"):
        meta_bits.append(f"Since: {entry['since']}")
    groups = entry.get("groups") or []
    if groups:
        meta_bits.append("Groups: " + ", ".join(groups))
    if entry.get("effect_loc") and entry["effect_loc"] != "Unspecified":
        meta_bits.append(f"Effect: {entry['effect_loc']}")
    if entry.get("arg_loc") and entry["arg_loc"] != "Unspecified":
        meta_bits.append(f"Arguments: {entry['arg_loc']}")
    if kind_label:
        meta_bits.append(kind_label)
    if meta_bits:
        parts.append("<p><i>" + xml_escape(" | ".join(meta_bits)) + "</i></p>")
    if entry.get("wiki_url"):
        parts.append(f'<p><a href="{xml_escape(entry["wiki_url"])}">Wiki page</a></p>')
    return "\n".join(parts) + "\n"


def load_wiki_index(path):
    if path:
        return json.loads(Path(path).read_text(encoding="utf-8-sig"))
    with tempfile.TemporaryDirectory() as td:
        cache = Path(td) / "wiki_index.json"
        print(f"Downloading {WIKI_INDEX_URL} ...")
        with urllib.request.urlopen(WIKI_INDEX_URL, timeout=60) as resp:  # noqa: S310 (trusted URL)
            cache.write_bytes(resp.read())
        return json.loads(cache.read_text(encoding="utf-8"))


def upstream_dir(path):
    if path:
        return Path(path)
    td = Path(tempfile.mkdtemp(prefix="arma-commands-syntax-"))
    atexit.register(shutil.rmtree, td, ignore_errors=True)
    print(f"Cloning {UPSTREAM_REPO} into {td} ...")
    subprocess.run(
        ["git", "clone", "--depth", "1", UPSTREAM_REPO, str(td / "repo")],
        check=True,
        stdout=subprocess.DEVNULL,
    )
    return td / "repo" / "command_xml"


def prune_stale_files(directory, keep_names, suffix=None):
    """Delete files in directory whose names are not in keep_names.

    Regeneration overwrites current entries but previously left orphan files
    behind when a command/function was removed or renamed upstream.
    """
    removed = 0
    for f in directory.iterdir():
        if not f.is_file() or f.name in keep_names:
            continue
        if suffix is not None and f.suffix != suffix:
            continue
        f.unlink()
        removed += 1
    return removed


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--wiki-index", help="Local wiki_index.json (default: download)")
    parser.add_argument("--upstream", help="Local arma-commands-syntax/command_xml dir (default: clone)")
    args = parser.parse_args()

    index = load_wiki_index(args.wiki_index)
    meta = index.get("meta", {})
    print(f"Wiki index meta: {meta}")
    mallen_commands = index.get("commands") or {}
    # Canonical (display-case) command entries keyed by lowercase name.
    mallen_by_lower = {}
    for entry in mallen_commands.values():
        if entry.get("name"):
            mallen_by_lower[entry["name"].lower()] = entry

    up_dir = upstream_dir(args.upstream)
    upstream_files = {}  # lowercase stem -> Path
    for f in sorted(up_dir.glob("*.xml")):
        upstream_files[f.stem.lower()] = f
    print(f"Upstream syntax files: {len(upstream_files)}")

    SYNTAX_DIR.mkdir(parents=True, exist_ok=True)
    # 1. Copy upstream syntax definitions.
    copied = 0
    upstream_names = {}  # lowercase -> canonical name from XML
    for lower, src in upstream_files.items():
        dest = SYNTAX_DIR / f"{lower}.xml"
        dest.write_bytes(src.read_bytes())
        copied += 1
        try:
            root = ET.parse(src).getroot()
            upstream_names[lower] = root.get("name") or lower
        except ET.ParseError:
            upstream_names[lower] = lower
    print(f"Copied upstream syntax: {copied}")

    # 2. Generate syntax for wiki commands missing upstream.
    generated = []
    generated_lowers = []
    no_sig = []
    for lower, entry in sorted(mallen_by_lower.items()):
        if lower in upstream_files:
            continue
        if not IDENT_RE.match(entry["name"]):
            continue  # operators are covered by syntax/operators/*.xml
        xml_text = generate_syntax_xml(entry)
        if xml_text is None:
            no_sig.append(entry["name"])
            continue
        (SYNTAX_DIR / f"{lower}.xml").write_text(xml_text, encoding="utf-8", newline="\n")
        generated.append(entry["name"])
        generated_lowers.append(lower)
    print(f"Generated new syntax ({len(generated)}): {generated}")
    if no_sig:
        print(f"WARNING no typed signatures, skipped ({len(no_sig)}): {no_sig[:20]}")

    # Prune top-level syntax files left over from previous runs (the
    # operators/ subdirectory is not managed here and is left untouched).
    valid_syntax_files = {f"{lower}.xml" for lower in set(upstream_files) | set(generated_lowers)}
    removed = prune_stale_files(SYNTAX_DIR, valid_syntax_files, suffix=".xml")
    if removed:
        print(f"Pruned stale syntax files: {removed}")

    # 3. Command documentation + lookup list (union of wiki + upstream).
    commands_doc_dir = RAW_DOC_DIR / "commands-doc"
    commands_doc_dir.mkdir(parents=True, exist_ok=True)
    doc_names = {}  # lowercase -> canonical
    for lower, entry in mallen_by_lower.items():
        if IDENT_RE.match(entry["name"]):
            doc_names[lower] = entry["name"]
    for lower, canonical in upstream_names.items():
        if IDENT_RE.match(canonical) and lower not in doc_names:
            doc_names[lower] = canonical

    for lower, canonical in doc_names.items():
        entry = mallen_by_lower.get(lower)
        dest = commands_doc_dir / canonical
        if entry is not None:
            dest.write_text(doc_html(entry, "SQF command"), encoding="utf-8", newline="\n")
        else:
            dest.write_text(
                f"<b>{xml_escape(canonical)}</b>\n"
                f'<p>Syntax definition bundled with the plugin; see the '
                f'<a href="https://community.bohemia.net/wiki/{xml_escape(canonical)}">'
                f"Arma 3 wiki page</a>.</p>\n",
                encoding="utf-8",
                newline="\n",
            )
    lookup = sorted(doc_names.values(), key=str.lower)
    (commands_doc_dir / "lookup.list").write_text(
        "\n".join(lookup) + "\n", encoding="utf-8", newline="\n"
    )
    removed = prune_stale_files(
        commands_doc_dir, set(doc_names.values()) | {"lookup.list"}
    )
    if removed:
        print(f"Pruned stale command doc files: {removed}")
    upstream_only = sorted(
        c for low, c in doc_names.items() if low not in mallen_by_lower
    )
    print(f"Command docs: {len(lookup)} (upstream-only: {len(upstream_only)})")

    # 4. BIS function documentation.
    bis_doc_dir = RAW_DOC_DIR / "bis-functions-doc"
    bis_doc_dir.mkdir(parents=True, exist_ok=True)
    bis_entries = [
        e
        for e in (index.get("functions") or {}).values()
        if (e.get("name") or "").lower().startswith("bis_fnc_")
    ]
    bis_names = []
    for entry in bis_entries:
        bis_names.append(entry["name"])
        dest = bis_doc_dir / entry["name"]
        dest.write_text(doc_html(entry, "BIS function"), encoding="utf-8", newline="\n")
    bis_names = sorted(set(bis_names), key=str.lower)
    (bis_doc_dir / "lookup.list").write_text(
        "\n".join(bis_names) + "\n", encoding="utf-8", newline="\n"
    )
    removed = prune_stale_files(bis_doc_dir, set(bis_names) | {"lookup.list"})
    if removed:
        print(f"Pruned stale BIS function doc files: {removed}")
    print(f"BIS function docs: {len(bis_names)}")

    print("Done.")


if __name__ == "__main__":
    sys.exit(main())
