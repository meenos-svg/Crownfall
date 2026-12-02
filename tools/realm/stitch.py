import numpy as np
from PIL import Image
N=300; PXS=15; S=N*PXS; step=N/3; ov=step*0.12
T=np.load("/tmp/newmap/terrain.npy"); water_l=np.isin(T,[0,1,2])
acc=np.zeros((S,S,3),np.float64); wsum=np.zeros((S,S),np.float64)
for n in range(1,10):
    r,c=(n-1)//3,(n-1)%3
    x0=max(0,c*step-ov); y0=max(0,r*step-ov); x1=min(N,(c+1)*step+ov); y1=min(N,(r+1)*step+ov)
    W=round((x1-x0)*PXS); H=round((y1-y0)*PXS)
    im=Image.open(f"/tmp/newmap/painted/part{n}.jpg").convert("RGB")
    # align: try small shifts/scales of the painted water against the layout water (at 1 px = 1 square)
    sub=water_l[int(round(y0)):int(round(y1)),int(round(x0)):int(round(x1))]
    best=(-1,0,0,1.0)
    for sc in (0.97,0.985,1.0,1.015,1.03):
        p=np.asarray(im.resize((round(sub.shape[1]*sc*4),round(sub.shape[0]*sc*4)))).astype(int)
        wp=(p[...,2]>p[...,0]+25)&(p[...,2]>p[...,1]+5)
        for dy in range(-8,9):
            for dx in range(-8,9):
                # place painted (4x res) with offset, compare at 4x res of layout
                L=np.kron(sub,np.ones((4,4),bool))
                ys=slice(max(0,dy),min(L.shape[0],wp.shape[0]+dy)); xs=slice(max(0,dx),min(L.shape[1],wp.shape[1]+dx))
                a=L[ys,xs]; b=wp[ys.start-dy:ys.stop-dy, xs.start-dx:xs.stop-dx]
                if a.size==0 or a.shape!=b.shape: continue
                sc_=(a==b).mean()
                if sc_>best[0]: best=(sc_,dx,dy,sc)
    score,dx,dy,sc=best
    w2=round(W*sc); h2=round(H*sc)
    p=np.asarray(im.resize((w2,h2),Image.LANCZOS)).astype(np.float64)
    ox=round(x0*PXS)+round(dx*PXS/4); oy=round(y0*PXS)+round(dy*PXS/4)
    # feathered weight: 1 inside, falls to 0 over the overlap band at each edge
    fb=ov*PXS*0.9
    yy,xx=np.mgrid[0:h2,0:w2]
    wgt=np.minimum.reduce([np.clip((xx+1)/fb,0,1),np.clip((w2-xx)/fb,0,1),np.clip((yy+1)/fb,0,1),np.clip((h2-yy)/fb,0,1)])
    if c==0: wgt=np.maximum(wgt,np.clip((w2-xx)/fb,0,1)*(xx<w2/2))
    if c==2: wgt=np.maximum(wgt,np.clip((xx+1)/fb,0,1)*(xx>w2/2))
    if r==0: wgt=np.maximum(wgt,np.clip((h2-yy)/fb,0,1)*(yy<h2/2))
    if r==2: wgt=np.maximum(wgt,np.clip((yy+1)/fb,0,1)*(yy>h2/2))
    wgt=wgt**3+1e-6
    X0,Y0=max(0,ox),max(0,oy); X1,Y1=min(S,ox+w2),min(S,oy+h2)
    pw=wgt[Y0-oy:Y1-oy,X0-ox:X1-ox]; pp=p[Y0-oy:Y1-oy,X0-ox:X1-ox]
    acc[Y0:Y1,X0:X1]+=pp*pw[...,None]; wsum[Y0:Y1,X0:X1]+=pw
    print(f"part{n}: best water match {score*100:.1f}% shift ({dx/4:+.2f},{dy/4:+.2f}) sq, scale {sc}")
out=(acc/np.maximum(wsum,1e-6)[...,None]).clip(0,255).astype(np.uint8)
Image.fromarray(out).save("/tmp/newmap/realm1_full.png")
Image.fromarray(out).resize((1200,1200),Image.LANCZOS).save("/tmp/newmap/realm1_preview.jpg",quality=88)
print("gaps:", int((wsum<0.01).sum()))
