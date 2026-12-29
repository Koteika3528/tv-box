#!/usr/bin/env python3
"""Update packages. Root, after image/all.sh.
release.py "what is new"     takes the version in sys.img and makes signed packages to it from every older version in the store
BASES=20270101.1,20270102.1  before it: only from these versions, much faster

Results, in the work folder:
  ota/VERSION/{m.txt,m.sig,pkg.tgz}   put the whole ota folder on any web server; its address goes to keys/server (one line)
  store/                              all versions so far, needed for the next packages: keep it
A box of version X asks for ADDRESS/X/m.txt. No such folder (404) means that X is the last one."""
import os,sys,json,hashlib,subprocess,shutil,tempfile
from concurrent.futures import ThreadPoolExecutor
HERE=os.path.dirname(os.path.realpath(__file__)); ROOT=os.path.dirname(os.path.dirname(HERE))
W=os.environ.get('TVBOX_WORK',ROOT+'/work')+'/'; K=os.environ.get('TVBOX_KEYS',ROOT+'/keys')+'/'
ST=W+'store/'; PUB=W+'ota/'; M=W+'mnt'
def sha(p):
    h=hashlib.sha256()
    with open(p,'rb') as f:
        for b in iter(lambda:f.read(1<<20),b''): h.update(b)
    return h.hexdigest()
def keep(p,h):
    if not os.path.exists(ST+'f/'+h): shutil.copyfile(p,ST+'f/'+h+'.t'); os.rename(ST+'f/'+h+'.t',ST+'f/'+h)
def snap(notes):
    v=open(W+'version').read().strip(); os.makedirs(ST+'f',exist_ok=True); os.makedirs(M,exist_ok=True)
    subprocess.run(['mount','-o','ro,loop',W+'sys.img',M],check=True)
    try:
        assert f'ro.tv.build={v}\n' in open(M+'/system/build.prop').read(),'sys.img is another version'
        r={'ver':v,'notes':notes,'f':{},'d':{},'l':{},'k':{}}; todo=[]
        for d,ds,fs in os.walk(M):
            for n in ds+fs:
                a=os.path.join(d,n); k=os.path.relpath(a,M); s=os.lstat(a)
                if k.split('/')[0]=='lost+found': continue
                if os.path.islink(a): r['l'][k]=[s.st_uid,s.st_gid,os.readlink(a)]; continue
                m=[s.st_uid,s.st_gid,f'{s.st_mode&0o7777:o}',os.getxattr(a,'security.selinux').decode().rstrip('\0')]
                if os.path.isdir(a): r['d'][k]=m
                else: todo.append((k,a,m))
        with ThreadPoolExecutor(6) as ex:
            for (k,a,m),h in zip(todo,ex.map(lambda x:sha(x[1]),todo)): r['f'][k]=m+[h]; keep(a,h)
    finally: subprocess.run(['umount',M])
    for n,p in (('kernel','iso21/kernel'),('initrd','initrd.img')): r['k'][n]=h=sha(W+p); keep(W+p,h)
    json.dump(r,open(ST+v+'.json','w')); print('version',v,'files',len(todo)); return r
def sign(d): subprocess.run(['openssl','dgst','-sha256','-sign',K+'ota.pem','-out',d+'/m.sig',d+'/m.txt'],check=True)
def publish(old,new):
    L=[]; need=set()
    for k in sorted(set(old['f'])-set(new['f'])): L.append(f'D 0 0 0 - - {k}')
    for k in sorted(set(old['l'])-set(new['l'])): L.append(f'D 0 0 0 - - {k}')
    for k,v in sorted(new['d'].items()):
        if old['d'].get(k)!=v: L.append('M %s %s %s %s - '%tuple(v)+k)
    for k,v in sorted(new['f'].items()):
        if old['f'].get(k)!=v: L.append('F %s %s %s %s %s '%tuple(v)+k); need.add(v[4])
    for k,v in sorted(new['l'].items()):
        if old['l'].get(k)!=v: L.append(f'L {v[0]} {v[1]} 0 - {v[2]} {k}')
    for n,h in new['k'].items():
        if old['k'][n]!=h: L.append(f'K 0 0 0 - {h} {n}'); need.add(h)
    assert not any('\n' in x for x in L)
    d=PUB+old['ver']+'/'; t=tempfile.mkdtemp(dir=W); os.makedirs(t+'/p/f')
    open(t+'/p/list','w').write('\n'.join(L)+'\n'); open(t+'/p/base','w').write(old['ver']+'\n'); shutil.copy(HERE+'/apply.sh',t+'/p/')
    for h in need: shutil.copyfile(ST+'f/'+h,t+'/p/f/'+h)
    subprocess.run(['tar','-I','gzip -9','-cf',t+'/pkg.tgz','-C',t+'/p','--owner=0','--group=0','.'],check=True)
    n=new['notes'].replace('\\','').replace('\n','\\n')
    open(t+'/m.txt','w').write(f"device=tvbox\nbase={old['ver']}\nver={new['ver']}\nsize={os.path.getsize(t+'/pkg.tgz')}\nsha256={sha(t+'/pkg.tgz')}\nnotes={n}\n")
    sign(t); os.makedirs(d,exist_ok=True)
    for x in (PUB,d): os.chmod(x,0o755)
    for x in ('pkg.tgz','m.sig','m.txt'): os.chmod(t+'/'+x,0o644); os.replace(t+'/'+x,d+x)
    shutil.rmtree(t); print(old['ver'],'->',new['ver'],'files',len(need),'lines',len(L),round(os.path.getsize(d+'pkg.tgz')/1048576,2),'MiB')
key=lambda v:[int(x) for x in v.split('.')]
load=lambda v:json.load(open(ST+v+'.json'))
def vers(): return sorted((f[:-5] for f in os.listdir(ST) if f.endswith('.json')),key=key)
if __name__=='__main__':
    if len(sys.argv)!=2 or sys.argv[1].startswith('-'): sys.exit(__doc__)
    new=snap(sys.argv[1])
    for v in vers():
        if key(v)<key(new['ver']) and v in os.environ.get('BASES',v).split(','): publish(load(v),new)
    shutil.rmtree(PUB+new['ver'],ignore_errors=True)
