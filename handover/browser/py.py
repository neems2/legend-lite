"""python py.py <db>: what Python says of each case."""
import json, os, sys
sys.path.insert(0, os.path.dirname(__file__) + "/../story")
from desk import *
M = open(os.path.dirname(__file__) + "/model.pure").read().replace("GROUP", G).replace("CONNECTION", conn)
out=[]
try:
    ll.deploy(M,"desk::D",opens=opens)
    for c in json.load(open(os.path.dirname(__file__)+"/cases.json")):
        files=[file(f["name"],f["text"],folder=str(i)+str(len(out))) for i,f in enumerate(c["files"])]
        try: said=rows(ll.load(M,"desk::D","desk::Trades",{"TRADE":files},opens=opens))
        except Exception as e: said=str(e).replace(str(D),"<folder>")
        out.append({"what":c["what"],"said":said}); print("-",c["what"],"\n    ",said)
finally: drop()
json.dump(out,open(os.path.dirname(__file__)+f"/python-{ON}.json","w"))
