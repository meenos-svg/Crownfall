# Cut the realm map's scenery sheets (magenta backdrop) into decals and make the ground textures seamless (part 101).
# Paths are set for the session's working folder; the purple-flower sprite (det10) was re-keyed by hand with a gentler threshold.
import numpy as np
from PIL import Image
from scipy import ndimage
D='/tmp/art2/'
# ---- textures: seamless by blending with a half-shifted copy, 512 px
for n in ['dirt','sand','water','lava','savanna','grass']:
    a=np.asarray(Image.open(D+n+'.jpg').convert('RGB'),dtype=np.float32)
    H,W=a.shape[:2]
    y=np.abs(np.linspace(-1,1,H))[:,None]; x=np.abs(np.linspace(-1,1,W))[None,:]
    w=np.clip((1-np.maximum(x,y))/0.35,0,1); w=w*w*(3-2*w)            # 1 in the middle, 0 at the edges
    r=np.roll(np.roll(a,H//2,0),W//2,1)
    o=a*w[...,None]+r*(1-w[...,None])
    Image.fromarray(o.clip(0,255).astype(np.uint8)).resize((512,512),Image.LANCZOS).save(D+'out/tex_'+n+'.webp',quality=88)
# ---- decals: key out magenta, split into pieces
def key(img):
    a=np.asarray(img.convert('RGB'),dtype=np.float32); r,g,b=a[...,0],a[...,1],a[...,2]
    m=np.minimum(r,b)-g                         # magenta-ness
    bg=(m>140)|((m>45)&(r>=b-8)&(r-b<45))
    band=ndimage.binary_dilation(bg,iterations=9)&~bg
    alpha=np.where(bg,0.0,1.0)
    alpha=np.where(band,np.clip((70-m)/45,0,1),alpha)       # in the fringe, anything magenta-ish fades out
    alpha=ndimage.minimum_filter(alpha,size=2)*0.5+alpha*0.5 # pull the edge in a hair
    spill=np.clip(np.minimum(r,b)-g+10,0,None)*1.0
    r2=np.where(band,r-spill,r); b2=np.where(band,b-spill,b)
    return np.dstack([r2,g,b2,alpha*255]).clip(0,255).astype(np.uint8)
def pieces(name, minpx=1500, gap=12):
    rgba=key(Image.open(D+name+'.jpg'))
    solid=rgba[...,3]>40
    lab,n=ndimage.label(ndimage.binary_dilation(solid,iterations=gap))
    boxes=ndimage.find_objects(lab); res=[]
    for i,sl in enumerate(boxes):
        if (lab[sl]==i+1).sum()<minpx: continue
        sub=rgba[sl].copy(); sub[...,3]=np.where(lab[sl]==i+1,sub[...,3],0)
        res.append((sl[1].start,sl[0].start,Image.fromarray(sub)))
    res.sort(key=lambda t:(t[1]//200,t[0]))
    return [p for _,_,p in res]
for name,prefix in [('mountains','mtn'),('trees','tree'),('details','det')]:
    ps=pieces(name, gap=(3 if name=='trees' else 12))
    for i,p in enumerate(ps):
        bb=p.getbbox(); p=p.crop(bb)
        s=min(1.0, (360 if prefix=='mtn' else 220)/p.width)
        p=p.resize((max(1,int(p.width*s)),max(1,int(p.height*s))),Image.LANCZOS)
        p.save(D+f'out/{prefix}{i+1}.webp',quality=90)
    print(name,len(ps),[ (p.getbbox()) for p in ps][:2])
