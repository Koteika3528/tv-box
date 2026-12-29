#!/usr/bin/env python3
"""waitbar.py OUT_DIR: the waiting bar (see launcher Wait.java) as the start-up animation. The same bar for the waiting circles of all apps is in image/overlay."""
import os,sys,zipfile,io
from PIL import Image,ImageDraw
K=[(0,0,2),(270,2,5),(430,5,11),(600,11,22),(770,25,47),(870,34,60),(950,49,93),(1000,75,99.5),(1050,88,100),(1100,95,100),(1150,98,100),(1170,99,100)]
CYCLE,SEEN=1500,1170
out=sys.argv[1]
# start-up: the bar in the middle of a black screen, 1.5 s, repeated until the system is up. 60 fps would double the size for nothing
W,H,R,TR,FPS,Q=780,24,7.5,3,30,4
N=CYCLE*FPS//1000
def at(ms):
    for a,b in zip(K,K[1:]):
        if ms<=b[0]: f=(ms-a[0])/(b[0]-a[0]); return [W*(a[i]+(b[i]-a[i])*f)/100 for i in (1,2)]
z=zipfile.ZipFile(out+'/bootanimation.zip','w',zipfile.ZIP_STORED)
z.writestr('desc.txt',f'{W} {H} {FPS}\nc 0 0 part0\n')
for n in range(N):
    im=Image.new('RGB',(W*Q,H*Q)); g=ImageDraw.Draw(im); m=H/2
    g.rounded_rectangle([0,(m-TR)*Q,W*Q-1,(m+TR)*Q],TR*Q,fill=(140,140,140))
    ms=n*1000/FPS
    if ms<SEEN:
        a,b=at(ms)
        if b-a<2*R: b=max(b,2*R); a=b-2*R
        g.rounded_rectangle([a*Q,(m-R)*Q,b*Q-1,(m+R)*Q],R*Q,fill=(250,250,250))
    o=io.BytesIO(); im.resize((W,H),Image.LANCZOS).save(o,'PNG',optimize=True); z.writestr(f'part0/{n:03d}.png',o.getvalue())
z.close(); print('bootanimation',N,'frames',os.path.getsize(out+'/bootanimation.zip'))
