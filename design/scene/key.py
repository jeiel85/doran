# 마젠타 배경을 지우고 가장자리 번짐까지 걷어 낸다
import numpy as np, sys
from PIL import Image
from scipy import ndimage as ndi
def key(path, band=5, warm=False, tips=0):
    im=np.asarray(Image.open(path).convert('RGB')).astype(np.float32)
    R,G,B=im[...,0],im[...,1],im[...,2]
    k=np.minimum(R,B)-G
    bg=(k>185)&(G<70)
    M=np.median(im[bg],axis=0) if bg.sum()>100 else np.array([255,0,255],np.float32)
    kb=min(M[0],M[2])-M[1]
    dist=ndi.distance_transform_edt(~bg)
    core=dist>band
    # 가는 부분은 배경에서 가장 먼 점(등뼈)을 속으로 쳐서 색을 빌린다
    mx=ndi.maximum_filter(dist,size=5)
    ridge=(~bg)&(dist>=mx-0.01)&(k<kb*0.45)
    src=core|ridge
    idx=ndi.distance_transform_edt(~src,return_distances=False,return_indices=True)
    fg=im[idx[0],idx[1]]; kf=np.minimum(k[idx[0],idx[1]],kb*0.4)
    a=np.clip((kb-k)/(kb-kf),0,1)
    a[core]=1; a[bg]=0
    un=(im-(1-a[...,None])*M)/np.maximum(a[...,None],0.05)
    w=np.clip((a[...,None]-0.35)/0.5,0,1)
    f=np.clip(un,0,255)*w+fg*(1-w)
    # 남은 마젠타 기운 빼기(가장자리만)
    kk=np.minimum(f[...,0],f[...,2])-f[...,1]; lim=np.maximum(np.minimum(fg[...,0],fg[...,2])-fg[...,1],0)
    over=np.clip(kk-lim,0,None)*(~core)
    f[...,0]-=over*0.6; f[...,2]-=over*0.9
    if warm: # 갈색·초록뿐인 그림: 속에 남은 마젠타는 전부 그늘로 바꾼다
        kk=np.minimum(f[...,0],f[...,2])-f[...,1]; m=np.clip((kk-6)/40,0,1)[...,None]
        lum=f@np.array([.3,.5,.2],np.float32); sh=np.stack([lum*.55+14,lum*.42+10,lum*.33+8],-1)
        f=f*(1-m)+sh*m; a=np.where((kk>70)&(~core),a*0.6,a)
    if tips: # 깃털 끝에 배경이 배어 자줏빛으로 남은 것: 가장자리 tips 픽셀 안에서 자주색일수록 지운다
        m=np.clip((k-48)/40,0,1)*(dist<=tips)
        a=a*(1-m); b=dist<=tips; kk=np.minimum(f[...,0],f[...,2])-f[...,1]; f[...,2]-=np.clip(kk-20,0,None)*b*0.9
    out=np.dstack([np.clip(f,0,255),a*255]).astype(np.uint8)
    # 투명한 곳의 색을 이웃 색으로 채워 축소할 때 테가 안 생기게
    far=a<=0.02
    out[far,:3]=fg[far]
    return Image.fromarray(out,'RGBA')
def over(img,bgc):
    b=Image.new('RGBA',img.size,bgc+(255,)); b.alpha_composite(img); return b.convert('RGB')
if __name__=='__main__':
    i=key(sys.argv[1]); i.save(sys.argv[2])
