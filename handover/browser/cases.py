"""The same deliveries for Python and for the page: python cases.py writes cases.json."""
import json
H="ID,DAY,BOOK,QTY\n"
def rows(p,n,**at): 
    r=[f"{p}{i},2026-11-02,b,{i}" for i in range(1,n+1)]
    for k,v in at.items(): r[int(k[1:])-1]=v
    return H+"\n".join(r)+"\n"
cases=[
 ("a good file",[("emea.csv",rows("r",199))]),
 ("a wrong date on line 118",[("emea.csv",rows("r",199,r117="r117,11/02/2026,b,1"))]),
 ("an empty file",[("emea.csv",H)]),
 ("a file of 0 bytes",[("emea.csv","")]),
 ("several at once",[("emea.csv",rows("e",3)),("amer.csv",rows("a",2)),("apac.csv",rows("p",1))]),
 ("several, a wrong number in the second",[("emea.csv",rows("e",5)),("amer.csv",rows("a",2,r2="a2,2026-11-02,b,1.5")),("apac.csv",rows("p",1))]),
 ("several, one empty",[("emea.csv",rows("e",6)),("amer.csv",H)]),
 ("one trade in two files",[("emea.csv",rows("e",3)),("amer.csv",H+"e2,2026-11-02,c,9\n")]),
 ("a column that is missing",[("emea.csv","ID,DAY,QTY\nr1,2026-11-02,1\n")]),
 ("a column more, and one with no name",[("emea.csv",",ID,DAY,BOOK,QTY,VENUE\n0,v1,2026-11-02,b,1,NY\n")]),
 ("a row cut short",[("emea.csv",rows("r",20,r9="r9,2026-11-02"))]),
 ("Windows line ends, a line break in a value, a wrong number",[("emea.csv",(H+'w1,2026-11-02,"a|b",1\nw2,2026-11-02,b,x\n').replace("\n","\r\n").replace("|","\n"))]),
 ("a text too long",[("emea.csv",H+"r1,2026-11-02,a book with a long name,1\n")]),
 ("no key",[("emea.csv",H+"r1,2026-11-02,b,1\n,2026-11-02,b,1\n")]),
]
json.dump([{"what":w,"files":[{"name":n,"text":t} for n,t in f]} for w,f in cases],open("cases.json","w"))
