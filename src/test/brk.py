#!/usr/bin/env python3
"""brk.py BASE: a broken update BASE -> 20991231.900 (app_process64 is garbage), to see that the box comes back by itself.
brk.py BASE off removes it. Root. Never on a server that real boxes use."""
import sys,os,copy,shutil,tempfile
sys.path.insert(0,os.path.join(os.path.dirname(os.path.realpath(__file__)),'../ota')); from release import *
b=sys.argv[1]
if len(sys.argv)>2: shutil.rmtree(PUB+b); sys.exit('removed '+PUB+b)
old=load(b); new=copy.deepcopy(old); new['ver']='20991231.900'; new['notes']='Проверка возврата: нарочно сломанная сборка'
with tempfile.NamedTemporaryFile() as t:
    t.write(b'broken\n'*100); t.flush(); h=sha(t.name); keep(t.name,h)
k=[x for x in new['f'] if x.endswith('bin/app_process64')][0]; new['f'][k][4]=h; print(k)
publish(old,new); os.unlink(ST+'f/'+h)
