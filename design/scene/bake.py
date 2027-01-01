#!/usr/bin/env python3
"""홈 장면의 그림 조각을 굽는다: 가지 고리, 둥지 앞쪽, 달, 새, 금빛 알·열매, 열두 달 꽃.

원본은 design/art/source-1.0/*.webp(마젠타 배경)이고, 안드로이드 drawable-nodpi 와 웹 src/scene/art 에
같은 그림을 넣는다. 좌표는 scene.json 한 곳에 적어 Kotlin 과 TypeScript 가 같은 값을 쓴다.

  python design/scene/bake.py            # 전부
  python design/scene/bake.py flowers 01 # 한 달만
"""
import sys, os, json, math
import numpy as np
from PIL import Image
from scipy import ndimage as ndi
HERE=os.path.dirname(os.path.abspath(__file__)); ROOT=os.path.dirname(os.path.dirname(HERE))
sys.path.insert(0,HERE)
from key import key
SRC=os.path.join(ROOT,'design/art/source-1.0')
AND=os.path.join(ROOT,'android/app/src/main/res/drawable-nodpi')
WEB=os.path.join(ROOT,'web/src/scene/art')

def save(im,name,q=86):
    for d in (AND,WEB):
        os.makedirs(d,exist_ok=True); im.save(os.path.join(d,name+'.webp'),quality=q,method=6,alpha_quality=92)
    print(name,im.size,os.path.getsize(os.path.join(WEB,name+'.webp'))//1024,'KB')

def src(n): return os.path.join(SRC,n+'.webp')
def resize(im,wh):
    """투명한 곳의 색이 번지지 않게 알파를 곱해 줄인다."""
    a=np.asarray(im).astype(np.float32)/255; a[...,:3]*=a[...,3:]
    ch=[Image.fromarray(a[...,i]).resize(wh,Image.LANCZOS) for i in range(4)]
    o=np.stack([np.asarray(c) for c in ch],-1); o[...,:3]/=np.maximum(o[...,3:],1e-3)
    return Image.fromarray((np.clip(o,0,1)*255).astype(np.uint8),'RGBA')

# ── 가지 고리 ──────────────────────────────────────────────
CX,CY,R=507.5,518.7,447.9   # 원본에서 잰 고리의 중심선
EXT=220                      # 오른쪽으로 더 뻗는 만큼(거울로 이어 붙인다)
def ring():
    im=key(src('ring'),warm=True); w,h=im.size
    o=Image.new('RGBA',(w+EXT,h)); o.paste(im,(0,0))
    o.paste(im.crop((w-EXT,700,w,h)).transpose(Image.FLIP_LEFT_RIGHT),(w,700))
    a=np.asarray(o).astype(np.float32)/255
    # 이음매를 조금 섞는다
    al=a[...,3]; lum=a[...,:3]@np.array([.3,.55,.15],np.float32)
    yy,xx=np.mgrid[0:h,0:w+EXT].astype(np.float32)
    dx,dy=CX-xx,CY-60-yy; n=np.hypot(dx,dy)+1e-3; dx/=n; dy/=n
    # 달 쪽을 보는 가장자리에만 빛이 걸린다
    rim=np.zeros_like(al); sm=ndi.gaussian_filter(al,1.2)
    for s,wt in((4,.30),(8,.28),(13,.24),(20,.18)):
        rim+=wt*np.clip(al-ndi.map_coordinates(sm,[yy+dy*s,xx+dx*s],order=1,mode='constant'),0,1)
    # 결: 밝은 껍질과 잔가지가 빛을 더 받는다
    tex=np.clip((lum-ndi.gaussian_filter(lum,6))*3.2+.75,0.15,1.6)
    near=np.clip(1.25-n/620,0.25,1)
    g=np.clip(rim*tex*near*1.5,0,1)*al
    light=np.dstack([np.full_like(g,1),np.full_like(g,.93),np.full_like(g,.74),g])
    save(o,'scene_ring',88)
    save(Image.fromarray((light*255).astype(np.uint8),'RGBA'),'scene_ring_light',80)
    # 둥지 앞쪽: 알과 새의 아랫도리를 가린다
    X0,Y0,X1,Y1=290,700,720,1000
    c=np.asarray(o).astype(np.float32)[Y0:Y1,X0:X1].copy()
    y,x=np.mgrid[Y0:Y1,X0:X1].astype(np.float32)
    ex,ey,rx,ry=NEST['x'],NEST['y'],NEST['rx'],NEST['ry']
    u=(x-ex)/rx; edge=ey+ry*np.sqrt(np.clip(1-u*u,0,1))
    m=np.clip((y-edge)/5+.5,0,1); m=np.where(np.abs(u)>1,np.clip((y-ey)/5+.5,0,1),m)
    c[...,3]*=m
    save(Image.fromarray(c.astype(np.uint8),'RGBA'),'scene_nest_front',88)
    return (X0,Y0,X1,Y1)
NEST=dict(x=527,y=782,rx=122,ry=50)

# ── 달 ────────────────────────────────────────────────────
def moon():
    im=Image.open(src('moon')).convert('RGB'); a=np.asarray(im).astype(np.float32)
    m=a.max(-1)>40; ys,xs=np.where(ndi.binary_opening(m,iterations=3))
    x0,x1,y0,y1=xs.min(),xs.max(),ys.min(),ys.max(); cx,cy=(x0+x1)/2,(y0+y1)/2; r=(x1-x0+y1-y0)/4-3
    S=720; box=(cx-r,cy-r,cx+r,cy+r); d=im.transform((S,S),Image.EXTENT,box,Image.BICUBIC)
    f=np.asarray(d).astype(np.float32)/255
    yy,xx=np.mgrid[0:S,0:S]; q=np.hypot(xx-S/2+.5,yy-S/2+.5)/(S/2)
    l=f.mean(-1,keepdims=True)
    # 바다는 남기고 전체를 밝은 상아색으로 당긴다
    l=np.clip((l-.30)/(.80-.30),0,1)**.75; l=.60+.43*l
    col=np.stack([l[...,0]*1.0,l[...,0]**1.10*.975,l[...,0]**1.35*.90],-1)
    limb=np.clip(1-q**6*.10,0,1)[...,None]; col*=limb
    al=np.clip((1-q)*S/2/1.3,0,1)
    save(Image.fromarray((np.dstack([np.clip(col,0,1),al])*255).astype(np.uint8),'RGBA'),'scene_moon',86)

# ── 칸이 나뉜 그림 ─────────────────────────────────────────
def cells(im,cols,rows,cell,scale,anchor='bottom',pad=4):
    """칸마다 그림을 꺼내 밑동(또는 가운데)을 같은 자리에 맞춰 다시 담는다."""
    W,H=im.size; cw,ch=W/cols,H/rows; out=Image.new('RGBA',(cell*cols,cell*rows)); A=np.asarray(im)[...,3]
    lab,n=ndi.label(ndi.binary_dilation(A>24,iterations=3)); objs=ndi.find_objects(lab); got={}
    for i,o in enumerate(objs):
        sz=(lab[o]==i+1).sum()
        if sz<250: continue
        cyx=ndi.center_of_mass(lab==i+1) if sz<1e6 else (0,0)
        c,r=int(cyx[1]//cw),int(cyx[0]//ch); got.setdefault((min(r,rows-1),min(c,cols-1)),[]).append(i+1)
    for (r,c),ids in got.items():
        m=np.isin(lab,ids); ys,xs=np.where(m&(A>24)); x0,x1,y0,y1=xs.min(),xs.max()+1,ys.min(),ys.max()+1
        px=np.asarray(im).copy(); px[...,3]=np.where(m,px[...,3],0)
        sp=Image.fromarray(px,'RGBA').crop((x0,y0,x1,y1)); w2,h2=max(1,round(sp.width*scale)),max(1,round(sp.height*scale))
        k=min(1,(cell-2)/w2,(cell-pad)/h2); w2,h2=round(w2*k),round(h2*k); sp=resize(sp,(w2,h2)); a=np.asarray(sp)[...,3]
        if anchor=='bottom':
            band=a[-max(3,h2//28):]; fx=(band.sum(0)*np.arange(w2)).sum()/max(band.sum(),1)
            x=min(max(cell/2-fx,0),cell-w2); y=cell-pad-h2
        elif anchor=='top':
            band=a[:max(3,h2//28)]; fx=(band.sum(0)*np.arange(w2)).sum()/max(band.sum(),1); x=min(max(cell/2-fx,0),cell-w2); y=pad
        elif anchor=='feet':
            x=(cell-w2)/2; y=cell-pad-h2
        else: x=(cell-w2)/2; y=(cell-h2)/2
        out.alpha_composite(sp,(round(c*cell+x),round(r*cell+y)))
    return out
def birds():
    for k,sheet in enumerate(('birds-a','birds-b')):
        im=key(src(sheet)); W,H=im.size
        for r in range(3):
            row=im.crop((0,round(H*r/3),W,round(H*(r+1)/3)))
            save(cells(row,4,1,256,0.76,'feet'),f'scene_bird_{k*3+r}',88)
def gold():
    im=key(src('gold')); W,H=im.size
    a=np.asarray(im).astype(np.float32).copy(); fy,fx=slice(H*2//3,H),slice(0,W//3)
    f=a[fy,fx]; g=f[...,1:2]; white=np.minimum(f[...,0:1],f[...,2:3]); mg=np.clip((white-g)/60,0,1)
    v=np.clip(g*.35+white*.65,0,255); f[...,:3]=f[...,:3]*(1-mg)+np.concatenate([v,v*.965,v*.92],-1)*mg; a[fy,fx]=f
    im=Image.fromarray(a.astype(np.uint8),'RGBA')
    o=Image.new('RGBA',(200*3,200*3))
    o.paste(cells(im.crop((0,0,W,H//3)),3,1,200,.62,'mid'),(0,0))
    o.paste(cells(im.crop((0,H//3,W,H*2//3)),3,1,200,.62,'top'),(0,200))
    o.paste(cells(im.crop((0,H*2//3,W,H)),3,1,200,.62,'mid'),(0,400))
    save(o,'scene_gold',88)
def flower(m): save(cells(key(src('flower-'+m)),3,3,212,.64,'bottom'),'scene_flower_'+m,86)

def wood():
    # 나이테(통계 그래프): 껍질까지 꽉 차게 잘라 정사각형으로. 색은 앱이 곱해서 입힌다.
    im=key(src('wood-slice')); save(resize(im.crop(im.getbbox()),(760,760)),'scene_wood',84)

if __name__=='__main__':
    a=sys.argv[1:] or ['all']
    if a[0] in('all','ring'): print('둥지 앞쪽 자리',ring())
    if a[0] in('all','moon'): moon()
    if a[0] in('all','birds'): birds()
    if a[0] in('all','gold'): gold()
    if a[0] in('all','wood'): wood()
    if a[0] in('all','flowers'):
        for m in (a[1:] or [f'{i:02d}' for i in range(1,13)]):
            if os.path.exists(src('flower-'+m)): flower(m)
