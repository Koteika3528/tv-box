#!/usr/bin/env python3
"""gperm.py OURS THEIRS OUT PACKAGE...: adds to our list of permissions for system apps what THEIRS allows these packages.
The services from the phone image ask for more than the TV ones; with one permission missing Android does not start at all."""
import sys,xml.etree.ElementTree as E
o,t,out,*P=sys.argv[1:]; a=E.parse(o); r=a.getroot(); b=E.parse(t).getroot()
for p in P:
    s=[x for x in b.iter('privapp-permissions') if x.get('package')==p]
    if not s: continue
    d=[x for x in r.iter('privapp-permissions') if x.get('package')==p]
    d=d[0] if d else E.SubElement(r,'privapp-permissions',package=p)
    have={x.get('name') for x in d}
    for x in s:
        for y in x:
            if y.tag=='permission' and y.get('name') not in have: d.append(y); have.add(y.get('name'))
a.write(out,encoding='utf-8',xml_declaration=True)
