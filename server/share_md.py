"""分享页用的 Markdown 渲染：先整体转义，再只生成白名单内的标签，笔记里夹带的 HTML 按原文显示。"""

import html
import re

HEADING = re.compile(r"^(#{1,6})\s+(.*)$")
ITEM = re.compile(r"^(\s*)([-*+]|\d{1,3}[.)])\s+(\[[ xX]]\s*)?(.*)$")
RULE = re.compile(r"^\s*([-*_])(\s*\1){2,}\s*$")
IMAGE = re.compile(r"^!\[([^\]]*)]\(([^)\s]+)\)\s*$")
TABLE_SEP = re.compile(r"^\s*\|?\s*:?-{2,}:?\s*(\|\s*:?-{2,}:?\s*)*\|?\s*$")
CALLOUT = re.compile(r"^\[!(\w+)]\s*(.*)$")
FILE_NAME = re.compile(r"^[A-Za-z0-9_\-]{8,64}\.(jpg|png|webp)$")
WIKI = re.compile(r"\[\[([^\[\]|]{1,80})(?:\|([^\[\]]{1,80}))?]]")
TAG = re.compile(
    r"(?:^|(?<=[\s，。、；：（(]))#([\w/\-]{1,24})(?=$|[\s，。、；：）)!！?？,.])"
)
INLINE_CODE = re.compile(r"`([^`\n]+)`")
LINK = re.compile(r"(?<!!)\[([^\]\n]+)]\((https?://[^)\s]+)\)")
AUTO_LINK = re.compile(r"(?<![\"'=])(https?://[^\s<>\"'）)，。]+)")
BOLD = re.compile(r"(\*\*|__)(?=\S)(.+?)(?<=\S)\1")
ITALIC = re.compile(r"(?<![\w*])\*(?!\s)([^*\n]+?)\*(?!\w)")
STRIKE = re.compile(r"~~(?=\S)(.+?)(?<=\S)~~")
MARK = re.compile(r"==(?=\S)(.+?)(?<=\S)==")

CALLOUT_NAMES = {
    "note": "注意",
    "info": "信息",
    "tip": "提示",
    "warning": "警告",
    "danger": "危险",
    "important": "重要",
    "success": "完成",
    "question": "问题",
}


def esc(s):
    return html.escape(s, quote=True)


def inline(text):
    """把一行文字转成安全的行内 HTML。代码片段先占位，避免里面的符号被当成标记。"""
    slots = []

    def keep(fragment):
        slots.append(fragment)
        return f"\x00{len(slots) - 1}\x00"

    out = INLINE_CODE.sub(lambda m: keep(f"<code>{esc(m.group(1))}</code>"), text)
    out = LINK.sub(
        lambda m: keep(
            f'<a href="{esc(m.group(2))}" target="_blank" rel="noopener noreferrer nofollow ugc">'
            f"{esc(m.group(1))}</a>"
        ),
        out,
    )
    out = AUTO_LINK.sub(
        lambda m: keep(
            f'<a href="{esc(m.group(1))}" target="_blank" rel="noopener noreferrer nofollow ugc">'
            f"{esc(m.group(1))}</a>"
        ),
        out,
    )
    out = WIKI.sub(lambda m: keep(esc((m.group(2) or m.group(1)).strip())), out)
    out = esc(out)
    out = BOLD.sub(r"<strong>\2</strong>", out)
    out = ITALIC.sub(r"<em>\1</em>", out)
    out = STRIKE.sub(r"<del>\1</del>", out)
    out = MARK.sub(r"<mark>\1</mark>", out)
    out = TAG.sub(r'<span class="tag">#\1</span>', out)
    return re.sub(r"\x00(\d+)\x00", lambda m: slots[int(m.group(1))], out)


def cells(line):
    s = line.strip()
    if s.startswith("|"):
        s = s[1:]
    if s.endswith("|"):
        s = s[:-1]
    return [c.strip() for c in s.split("|")]


def render(src, image_url):
    """返回 (正文 HTML, 正文引用的附件文件名集合)。image_url(name) 生成附件地址。"""
    lines = src.replace("\r\n", "\n").split("\n")
    out = []
    files = set()
    para = []
    lists = []  # 打开中的列表：(缩进, 标签)

    def flush_para():
        if para:
            out.append("<p>" + "<br>".join(inline(p) for p in para) + "</p>")
            para.clear()

    def close_lists(depth=-1):
        while lists and lists[-1][0] > depth:
            out.append(f"</li></{lists.pop()[1]}>")

    i = 0
    while i < len(lines):
        line = lines[i]
        t = line.lstrip()
        item = ITEM.match(line)
        if t.startswith("```") or t.startswith("~~~"):
            flush_para()
            close_lists()
            fence, lang = t[:3], t[3:].strip()
            body = []
            i += 1
            while i < len(lines) and not lines[i].lstrip().startswith(fence):
                body.append(lines[i])
                i += 1
            cls = f' class="lang-{esc(lang[:20])}"' if lang else ""
            out.append(f"<pre><code{cls}>{esc(chr(10).join(body))}</code></pre>")
        elif not t:
            flush_para()
        elif HEADING.match(t):
            flush_para()
            close_lists()
            m = HEADING.match(t)
            level = len(m.group(1))
            out.append(f"<h{level}>{inline(m.group(2).rstrip('# '))}</h{level}>")
        elif RULE.match(line):
            flush_para()
            close_lists()
            out.append("<hr>")
        elif IMAGE.match(t):
            flush_para()
            close_lists()
            m = IMAGE.match(t)
            src_name = m.group(2)
            if FILE_NAME.match(src_name):
                files.add(src_name)
                out.append(
                    f'<figure><img src="{esc(image_url(src_name))}" alt="" loading="lazy"></figure>'
                )
        elif t.startswith(">"):
            flush_para()
            close_lists()
            quote = []
            while i < len(lines) and lines[i].lstrip().startswith(">"):
                q = lines[i].lstrip()[1:]
                quote.append(q[1:] if q.startswith(" ") else q)
                i += 1
            i -= 1
            first = CALLOUT.match(quote[0])
            if first:
                kind = first.group(1).lower()
                body = [first.group(2)] + quote[1:]
                name = CALLOUT_NAMES.get(kind, kind)
                text = "<br>".join(inline(q) for q in body if q.strip())
                out.append(
                    f'<aside class="callout callout-{esc(kind[:16])}">'
                    f'<div class="callout-title">{esc(name)}</div>'
                    f"<div>{text}</div></aside>"
                )
            else:
                out.append(
                    "<blockquote>"
                    + "<br>".join(inline(q) for q in quote)
                    + "</blockquote>"
                )
        elif t.startswith("|") and i + 1 < len(lines) and TABLE_SEP.match(lines[i + 1]):
            flush_para()
            close_lists()
            head = cells(line)
            aligns = []
            for c in cells(lines[i + 1]):
                c = c.strip()
                aligns.append(
                    "center"
                    if c.startswith(":") and c.endswith(":")
                    else "right" if c.endswith(":") else ""
                )
            i += 2
            rows = []
            while i < len(lines) and lines[i].lstrip().startswith("|"):
                rows.append(cells(lines[i]))
                i += 1
            i -= 1

            def cell(tag, idx, value):
                a = aligns[idx] if idx < len(aligns) else ""
                style = f' class="align-{a}"' if a else ""
                return f"<{tag}{style}>{inline(value)}</{tag}>"

            parts = ['<div class="table"><table><thead><tr>']
            parts += [cell("th", k, v) for k, v in enumerate(head)]
            parts.append("</tr></thead><tbody>")
            for r in rows:
                parts.append(
                    "<tr>"
                    + "".join(cell("td", k, v) for k, v in enumerate(r))
                    + "</tr>"
                )
            parts.append("</tbody></table></div>")
            out.append("".join(parts))
        elif item:
            flush_para()
            depth = len(item.group(1).replace("\t", "    ")) // 2
            tag = "ol" if item.group(2)[0].isdigit() else "ul"
            box = item.group(3)
            li = '<li class="task">' if box else "<li>"
            close_lists(depth)
            if lists and lists[-1][0] == depth and lists[-1][1] != tag:
                close_lists(depth - 1)
            if lists and lists[-1][0] == depth:
                out.append("</li>" + li)
            else:
                start = ""
                if tag == "ol":
                    n = int(re.sub(r"\D", "", item.group(2)) or 1)
                    start = f' start="{n}"' if n != 1 else ""
                out.append(f"<{tag}{start}>{li}")
                lists.append((depth, tag))
            text = inline(item.group(4))
            if box:
                done = "x" in box.lower()
                state = "checked " if done else ""
                cls = ' class="done"' if done else ""
                text = (
                    f'<input type="checkbox" {state}disabled><span{cls}>{text}</span>'
                )
            out.append(text)
        else:
            close_lists()
            para.append(line)
        i += 1
    flush_para()
    close_lists()
    return "\n".join(out), files


def plain_problem(src):
    """直链只放纯文本：含图片、表格或 Markdown 标记时返回 True。规则与客户端 ShareText.isPlain 一致。"""
    for line in src.split("\n"):
        t = line.lstrip()
        if not t:
            continue
        if (
            t.startswith(("```", "~~~", ">", "|", "<"))
            or HEADING.match(t)
            or ITEM.match(line)
            or RULE.match(line)
            or IMAGE.match(t)
        ):
            return True
        if (
            INLINE_CODE.search(t)
            or re.search(r"!?\[[^\]]*]\([^)]*\)", t)
            or WIKI.search(t)
            or BOLD.search(t)
            or STRIKE.search(t)
            or MARK.search(t)
            or ITALIC.search(t)
        ):
            return True
    return False


def word_count(title, body):
    text = title + "\n" + body
    cjk = len(re.findall(r"[\u3400-\u9fff\uf900-\ufaff]", text))
    latin = len(re.findall(r"[A-Za-z0-9]+(?:['’][A-Za-z]+)?", text))
    return cjk + latin


def summary(body, limit=80):
    text = re.sub(r"[#>*_`~|\-\[\]()!=]+", " ", body)
    text = re.sub(r"\s+", " ", text).strip()
    return text[:limit]
