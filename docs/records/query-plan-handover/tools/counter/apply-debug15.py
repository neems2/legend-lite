# puts the throwaway counter into $S/wt (Plan.java, Lowerer.java); strip with git checkout of the two files
import subprocess
S='/tmp/claude-0/s/729287805208/scratchpad'
print(subprocess.run(['python3',S+'/apply-debug.py',S+'/dbg4/a'],capture_output=True,text=True).stdout[:600])
a=open(S+'/dbg4/a/core/src/main/java/com/legend/lowering/Lowerer.java').read().split('\n')
road=a[873]; assert 'ROAD' in road
old='(!shared.isEmpty() ? "shared" : plan == null ? String.valueOf(Plan.why) : "")'
assert road.count(old)==1
road=road.replace(old,'((shared.isEmpty() ? "" : "shared: ") + (plan == null ? String.valueOf(Plan.why) : ""))')
p=S+'/wt/core/src/main/java/com/legend/lowering/Lowerer.java'; s=open(p).read()
k='        Plan plan = Plan.of(this, root, shared);\n'; assert s.count(k)==1
s=s.replace(k,'        Plan.why = null; // DEBUG-TRIAL3\n'+k+road+'\n'); open(p,'w').write(s)
b=open(S+'/dbg4/a/core/src/main/java/com/legend/lowering/Plan.java').read().split('\n')
dq=b[581]; assert 'debugQueries' in dq
p=S+'/wt/core/src/main/java/com/legend/lowering/Plan.java'; s=open(p).read()
k='    /** How many tables the plan reads. */\n'; assert s.count(k)==1
s=s.replace(k,dq+'\n'+k)
# the gate after a sort by a value / groups / a total of ordered rows: one label each
old='why("after sortBy " + kind(node)); // DEBUG-TRIAL3'
print('gate label lines', s.count(old))
s=s.replace(old,'why((keyed && !ofKeyed ? "keyed then " : held.grouped && !(node instanceof TypedAggregate && !held.order.isEmpty()) ? "groups then " : "ordered then ") + kind(node)); // DEBUG-TRIAL3')
k='''            Plan plan = java.util.Objects.requireNonNull(shares).of(lowerer, node);
            if (plan == null || !plan.named()) {
'''
assert s.count(k)==1
s=s.replace(k,k+'                why("a shared node " + (plan == null ? "has no plan: " : "may be written where read: ") + kind(node)); // DEBUG-TRIAL3\n')
open(p,'w').write(s)
# the line that says what lies under a plan no longer takes the refusal's place
p=S+'/wt/core/src/main/java/com/legend/lowering/Lowerer.java'; s=open(p).read()
n=s.count('} else // DEBUG-TRIAL3')
s=s.replace('} else // DEBUG-TRIAL3','} // DEBUG-TRIAL3'); open(p,'w').write(s)
print('refusal kept:', n)
