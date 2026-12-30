f='/home/user/ll2/core/src/test/java/com/legend/server/KerberosDataCubePostgresTest.java'
s=open(f).read()
def r(a,b):
    global s
    assert s.count(a)==1,(a,s.count(a)); s=s.replace(a,b)
r("""given.items.add(new File([file], 'stock.csv', { type: 'text/csv' }));""","""for (const f of typeof file === 'string' ? [{ name: 'stock.csv', text: file }] : file) given.items.add(new File([f.text], f.name, { type: 'text/csv' }));""")
r("""            DataProduct desk::Desk
""","""            Ingest desk::Trades Delta<CSV(parseHeader=true, quoteCharacter='"')> writeMode=BatchMilestoned datasetGroup=words
            [ TRADE( ID: Varchar(20)[1], DAY: StrictDate[1], BOOK: Varchar(12), QTY: BigInt[1] ) pk=[ ID ]; ]
            Deployment desk::Words { deploys: [ desk::Trades ]; history: desk::Lake; }

            DataProduct desk::Desk
""")
r("""    private static String deploys(""","""    @Test
    void words() throws Exception {
        String on = "desk::Words (Postgres, through lite's server)";
        try (Firefox hers = browser("alice", true)) {
            opened(hers, "");
            System.out.println("WORDS deploy " + does(hers, "asks", on, "Deploy", ""));
            for (Json.Node c : ((Json.Arr) Json.parse(Files.readString(Path.of("/tmp/claude-0/s/873238964811/scratchpad/words/cases.json")))).items()) {
                Json.Obj o = (Json.Obj) c;
                System.out.println("WORDS " + does(hers, "asks", on, "Load a file\\u2026", ((Json.Arr) o.get("files")).items().stream().map(n -> Map.of("name", ((Json.Str) ((Json.Obj) n).get("name")).value(), "text", ((Json.Str) ((Json.Obj) n).get("text")).value())).toList(), "Load"));
            }
        }
    }

    private static String deploys(""")
open(f,'w').write(s)
