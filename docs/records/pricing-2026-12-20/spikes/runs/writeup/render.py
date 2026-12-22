"""Render WRITEUP.md to a self-contained HTML page and a PDF (Chromium through Playwright).
usage: render.py <in.md> <out.html> <out.pdf> <github blob base for relative links>"""
import re
import subprocess
import sys

from markdown_it import MarkdownIt
from mdit_py_plugins.anchors import anchors_plugin

src, out_html, out_pdf, base = sys.argv[1:5]


def gh_slug(value, separator="-"):
    value = value.strip().lower()
    value = re.sub(r"[^\w\- ]", "", value)
    return value.replace(" ", separator)


text = open(src, encoding="utf-8").read()


def relink(m):
    label, target = m.group(1), m.group(2)
    if re.match(r"^(https?:|#|mailto:)", target):
        return m.group(0)
    return "[%s](%s/%s)" % (label, base.rstrip("/"), target)


text = re.sub(r"\[([^\]]+)\]\(([^)\s]+)\)", relink, text)
# CommonMark with GitHub's tables and heading anchors: the page renders as GitHub renders it.
md = (MarkdownIt("commonmark", {"html": False}).enable("table")
      .use(anchors_plugin, max_level=6, slug_func=lambda t: gh_slug(re.sub(r"`", "", t))))
body = md.render(text)
css = """
@page { size: A4; margin: 16mm 14mm 16mm 14mm; }
body { font-family: "DejaVu Sans", "Liberation Sans", Arial, sans-serif; font-size: 10pt; line-height: 1.42;
       color: #1a1a1a; max-width: 182mm; margin: 0 auto; }
h1 { font-size: 19pt; margin: 0 0 8pt 0; line-height: 1.2; }
h2 { font-size: 14pt; margin: 20pt 0 6pt 0; padding-top: 4pt; border-top: 1px solid #bbb; page-break-after: avoid; }
h3 { font-size: 11.5pt; margin: 14pt 0 4pt 0; page-break-after: avoid; }
p { margin: 5pt 0; }
ul, ol { margin: 4pt 0 4pt 0; padding-left: 18pt; }
li { margin: 1.5pt 0; }
table { border-collapse: collapse; margin: 7pt 0; font-size: 8.6pt; width: 100%; page-break-inside: auto; }
tr { page-break-inside: avoid; }
th, td { border: 1px solid #bdbdbd; padding: 3pt 5pt; vertical-align: top; text-align: left; }
th { background: #f0f0f0; }
code { font-family: "DejaVu Sans Mono", "Liberation Mono", monospace; font-size: 8.6pt; background: #f4f4f4;
       padding: 0 2pt; border-radius: 2px; }
pre { background: #f4f4f4; padding: 6pt; font-size: 8.4pt; overflow-wrap: anywhere; white-space: pre-wrap; }
a { color: #0b57d0; text-decoration: none; }
em { color: #333; }
"""
html = ("<!DOCTYPE html><html lang=\"en\"><head><meta charset=\"utf-8\"><title>Pricing spikes: the write-up</title>"
        "<style>%s</style></head><body>%s</body></html>") % (css, body)
open(out_html, "w", encoding="utf-8").write(html)

js = """
const { chromium } = require('playwright');
(async () => {
  const b = await chromium.launch();
  const p = await b.newPage();
  await p.goto('file://' + process.argv[1], { waitUntil: 'load' });
  await p.pdf({ path: process.argv[2], format: 'A4', printBackground: true,
    displayHeaderFooter: true, headerTemplate: '<div></div>',
    footerTemplate: '<div style="font-size:7pt;width:100%;text-align:center;color:#888">'
      + 'Pricing spikes: the write-up, page <span class="pageNumber"></span> of <span class="totalPages"></span></div>',
    margin: { top: '14mm', bottom: '16mm', left: '12mm', right: '12mm' } });
  await b.close();
})();
"""
subprocess.run(["node", "-e", js, "--", out_html, out_pdf], check=True)
print("wrote", out_html, out_pdf)
