import json, sys
E = json.load(open(sys.argv[1]))
V = [
 ("Kendiparty","RedCircle","#D7263D","#FFFFFF","#8E1B2A"),
 ("Falessery","Arrow","#C8102E","#151515","#FF6B6B"),
 ("Kudehi","Sparrow","#5DADE2","#FFFFFF","#1B6FA8"),
 ("Funhilol","Elephant","#F4C542","#8E9196","#FFFFFF"),
 ("Aloodi","Dolphin","#F57C1F","#FFFFFF","#B5520C"),
 ("Sedivalu","Pineapple","#F2C12E","#2E8B3E","#1E5E2A"),
 ("Rammedu","Key","#9BD12E","#151515","#5E8A12"),
 ("Boduathiri","Horse","#F5E642","#151515","#8A7E10"),
 ("New Boduathiri","Horse","#F2C12E","#C8102E","#8E1B2A"),
 ("Aoumagu","Diamond","#1E63C8","#FFFFFF","#0E3C82"),
 ("Bada","Star","#E85A9B","#151515","#A3286A"),
]
cells=[]
for name,sym,p,s,t in V:
    col={"main":p,"detail":s,"accent":t}
    paths="".join(f'<path d="{d}" fill="{col[r]}" fill-rule="evenodd"/>' for r,d in E[sym])
    badge=f'<circle cx="50" cy="50" r="48" fill="{p}"/><circle cx="50" cy="50" r="44" fill="{s}"/>'
    # Badge: ring in primary, field in secondary, emblem in primary.
    cells.append(f'<div class="c"><svg viewBox="0 0 100 100" width="150" height="150">{badge}{paths}</svg>'
                 f'<svg viewBox="0 0 100 100" width="70" height="70" style="background:linear-gradient(135deg,{p},{s})">{paths.replace(s,"#ffffff55").replace(p,"#ffffffcc")}</svg><p>{name}</p></div>')
open(sys.argv[2],"w",encoding="utf-8").write('<html><body style="margin:0;background:#0A1620;font-family:sans-serif">'
 '<style>.g{display:grid;grid-template-columns:repeat(4,240px);gap:24px;padding:32px}.c{text-align:center;color:#eee}.c svg{margin:4px}p{margin:6px 0}</style>'
 '<div class="g">'+"".join(cells)+'</div></body></html>')
