"""Pack the same Android web assets as one self-contained browser build."""
from pathlib import Path
from base64 import b64encode
import re,sys
root=Path(__file__).resolve().parents[1]/'www'
def uri(path,mime):
 return 'data:'+mime+';base64,'+b64encode((root/path).read_bytes()).decode()
def script(match):
 js=(root/match[1]).read_text()
 return '<script>'+js.replace('</script','<\\/script')+'</script>'
def sheet(match):
 css=(root/match[1]).read_text()
 css=re.sub(r'url\(\.\./(fonts/[^)]+)\)',lambda m:'url('+uri(m[1],'font/ttf')+')',css)
 return '<style>'+css+'</style>'
page=(root/'index.html').read_text()
page=page.replace('<script src="js/core.js">','<script src="js/vendor/three.rig.min.js"></script>\n<script src="js/core.js">')
page=re.sub(r'<script src="([^"]+)"></script>',script,page)
page=re.sub(r'<link rel="stylesheet" href="([^"]+)">',sheet,page)
for path in ('img/icon-192.png','img/logo.png'):
 page=page.replace(path,uri(path,'image/png'))
assert '<script src=' not in page and 'href="css/' not in page
Path(sys.argv[1]).write_text(page)
