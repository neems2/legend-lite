import java.nio.file.*;
public class ToJson {
    static String of(com.legend.server.LiteV1Api.Answer a) { return a.status() + "" == null ? "" : a.bytes() != null ? new String(a.bytes(), java.nio.charset.StandardCharsets.UTF_8) : a.json(); }
    public static void main(String[] a) throws Exception {
        for (int i = 1; i < a.length; i++) {
            String text = Files.readString(Path.of(a[i]));
            com.legend.server.LiteV1Api.Answer answer = com.legend.edge.wasm.EdgeBoundary.pureV1("/api/pure/v1/grammar/grammarToJson/model", "", text);
            String s = of(answer);
            Path to = Path.of(a[0], Path.of(a[i]).getFileName().toString().replace(".pure", ".json")); Files.writeString(to, s);
            String back = of(com.legend.edge.wasm.EdgeBoundary.pureV1("/api/pure/v1/compilation/compile", "", s));
            System.out.println(to.getFileName() + " " + s.length() + " compile: " + back.substring(0, Math.min(90, back.length())) + " index:" + s.indexOf("\"_type\":\"sectionIndex\",\"name\":\"SectionIndex"));
        }
    }
}
