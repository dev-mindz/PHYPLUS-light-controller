"""make-profile.py <profman dump> <out> : keeps what ran often or at start, drops compiler-made lambda names (R8 adds them back)."""
import sys,re
o=set()
for l in open(sys.argv[1],encoding='utf8'):
    l=l.strip()
    if 'ExternalSynthetic' in l or not l: continue
    if l[0]=='L': o.add(l); continue
    m=re.match(r'([HSP]+)(L[^+]*)',l)
    if m and 'H' in m[1]: o.add('HSP'+m[2])
head='''# Baseline Profile: what BeamCtl runs at start and on the main screen.
# Android compiles this to native code on the phone, instead of the libraries' own, much longer lists.
# How it was recorded and when to do that again: docs/BASELINE_PROFILE.md.
# The Bluetooth code needs real lamps, which the recording did not have, so it is listed as a whole.
HSPLcom/h4control/ble/**;->**(**)**
'''
open(sys.argv[2],'w',newline='\n',encoding='utf8').write(head+'\n'.join(sorted(o))+'\n');print(len(o))
