import sys,re; sys.path.insert(0,'/tmp/claude-0/s/042001204567/scratchpad/s6/s2')
from lib import *
B=N.replace('/normalizer/','/')
p=F('ViewRelation'); p.r("import java.util.LinkedHashMap;\n",""); p.r("import java.util.Map;\n",""); p.save()
p=F('SemiStructuredArrays'); p.r("import java.util.List;\n",""); p.save()
p=F('DeclaredCoercions'); p.r("import com.legend.builtin.Pure;\n",""); p.r("import java.util.List;\n",""); p.save()
p=F('Declared')
i=p.s.index("    ClassDefinition.@Nullable PropertyDefinition storedNamed(String name, int[] from) {"); k=p.s.rfind("    /**",0,i); j=p.s.index("\n    }\n",i)+7
p.s=p.s[:k]+p.s[j:].lstrip('\n'); p.save()
p=F('BodyBuilder',B+'compiler/spec/')
p.r("    /** The platform's primitive {@code name} names, by its simple name. */","    /** The platform's primitive {@code name} names, by its simple name: its name alone or the platform's path, so that a\n     *  person's own {@code model::Integer} is none. */")
i=p.s.index("    /** A row's variable") if "    /** A row's variable" in p.s else None
print(i, [l for l in p.s.split('\n') if 'Row.own' in l])
p.save()
