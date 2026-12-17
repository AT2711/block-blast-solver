"""Read a dark 8x8 screenshot from stdin. Coordinates stay local to this process."""
import contextlib
import json
import os
import re
import sys

os.environ["OPENCV_IO_MAX_IMAGE_PIXELS"] = "24000000"
import cv2 as cv
import numpy as np


def square_grid(im):
    h, w = im.shape[:2]
    gray = cv.cvtColor(im, cv.COLOR_BGR2GRAY)
    edges = cv.Canny(gray, 9, 24)
    contours, _ = cv.findContours(edges, cv.RETR_LIST, cv.CHAIN_APPROX_SIMPLE)
    boxes = [cv.boundingRect(c) for c in contours]
    cells = [(x+a/2, y+b/2, (a+b)/2) for x,y,a,b in boxes
             if w*.046 <= a <= w*.14 and .82 < b/a < 1.2]
    if len(cells) < 8:
        raise ValueError("grid missing")
    pts = np.array(cells[:400])
    # Fit a regular lattice. A single contour can describe either edge of a tile.
    best = None
    for pitch in np.arange(w*.068, w*.128, .5):
        p = pts[(pts[:,2] >= pitch*.67) & (pts[:,2] <= pitch*1.1)]
        if len(p) < 8:
            continue
        for left in [w/2-4*pitch, np.min(p[:,0])-pitch/2]:
            u = (p[:,0]-left)/pitch-.5
            group = p[(np.abs(u-np.round(u))<.14)&(u>-.2)&(u<7.2)]
            if len(group)<8:
                continue
            for top in np.unique(np.round((group[:,1]-pitch/2)/3)*3):
                if top < -2 or top+8*pitch > h+3:
                    continue
                pos=(group[:,:2]-[left,top])/pitch-.5
                err=np.abs(pos-np.round(pos))
                good=(err.max(axis=1)<.14)&(pos[:,1]>-.2)&(pos[:,1]<7.2)
                count=len(set(map(tuple,np.round(pos[good]))))
                if count<8:
                    continue
                quality=count-18*err[good].mean()-abs(left+4*pitch-w/2)/w
                if best is None or quality>best[0]:
                    best=(quality,left,top,pitch)
    if best is None:
        raise ValueError("no regular grid")
    return best


def tray(im, bottom, left, pitch):
    out, unsure, empty = [], [], []
    for i in range(3):
        x = max(0, int(left+pitch*8*i/3))
        region = im[bottom+int(.14*pitch):bottom+int(2.85*pitch),x:int(left+pitch*8*(i+1)/3)]
        if not region.size:
            out.append(None)
            unsure.append(i)
            continue
        bg=np.median(region.reshape(-1,3),axis=0)
        mask=((np.linalg.norm(region-bg,axis=2)>62)*255).astype('uint8')
        gap=max(2,round(.105*pitch))
        joined=cv.morphologyEx(mask,cv.MORPH_CLOSE,np.ones((gap,gap),np.uint8))
        cs,_=cv.findContours(joined,cv.RETR_EXTERNAL,cv.CHAIN_APPROX_SIMPLE)
        if not cs or max(map(cv.contourArea,cs))<pitch*pitch*.046:
            out.append(None)
            empty.append(i)
            continue
        a,b,w,h=cv.boundingRect(max(cs,key=cv.contourArea))
        roi=mask[b:b+h,a:a+w]
        candidates=[]
        for ny in range(1,6):
            for nx in range(1,6):
                unit=(w/nx+h/ny)/2
                if not .18*pitch<unit<.68*pitch:
                    continue
                density=cv.resize(roi.astype('float32')/255,(nx,ny),interpolation=cv.INTER_AREA)
                cells=density>.41
                if not (cells[0].any() and cells[-1].any() and cells[:,0].any() and cells[:,-1].any()):
                    continue
                cost=abs(w/nx-h/ny)/unit+abs(unit/pitch-.4)*.82+np.abs(density-cells.astype(float)).mean()
                code='/'.join(''.join(str(int(v)) for v in row) for row in cells)
                candidates.append((cost,code))
        candidates.sort()
        out.append(candidates[0][1] if candidates else None)
        if not candidates or candidates[0][0]>.24 or (len(candidates)>1 and candidates[1][0]-candidates[0][0]<.12):
            unsure.append(i)
    return out,unsure,empty


def read(im, ocr=True):
    if im is None or min(im.shape[:2])<150:
        raise ValueError("invalid image")
    ratio=640/im.shape[1]
    if ratio*im.shape[0]>3200:
        raise ValueError("invalid aspect ratio")
    im=cv.resize(im,(640,round(im.shape[0]*ratio)),interpolation=cv.INTER_AREA)
    quality,left,top,pitch=square_grid(im)
    pixels=[]
    for i in range(64):
        x,y=round(left+pitch*(i%8+.5)),round(top+pitch*(i//8+.5))
        d=int(pitch*.22)
        pixels.append(np.median(im[y-d:y+d,x-d:x+d],axis=(0,1)))
    pixels=np.array(pixels)
    # The darker repeated tile colour is the empty-cell reference.
    dark=pixels[np.argsort(pixels.max(axis=1))[:6]]
    reference=np.median(dark,axis=0)
    dist=np.linalg.norm(pixels-reference,axis=1)
    uncertain=np.flatnonzero((np.abs(dist-54)<23)|(quality<26)|(reference.max()>145)).tolist()
    blocks,unsure,empty=tray(im,round(top+8*pitch),left,pitch)
    result=dict(board=''.join('1' if d>54 else '0' for d in dist),blocks=blocks,
                uncertain=uncertain,unsure=unsure,empty=empty,score=None,combo=None)
    if ocr and top>40:
        try:
            from rapidocr import RapidOCR
            engine=RapidOCR(params={"Global.log_level":"error"})
            text=engine(im[:int(top)],use_cls=False)
            options=[]
            for box,line in zip([] if text.boxes is None else text.boxes,text.txts or []):
                digits=re.sub(r'[., ]','',line)
                match=re.search(r'combo[^0-9]*(\d+)',digits,re.I)
                if match:
                    result['combo']=int(match[1])
                elif re.fullmatch(r'[0-9]{1,12}',digits):
                    options.append((np.ptp(box[:,1])-.12*abs(box[:,0].mean()-320),int(digits)))
            if options:
                result['score']=max(options)[1]
        except Exception as e:
            print(e,file=sys.stderr)
    return result


if __name__=='__main__':
    with contextlib.redirect_stdout(sys.stderr):
        data=read(cv.imdecode(np.frombuffer(sys.stdin.buffer.read(),np.uint8),cv.IMREAD_COLOR))
    print(json.dumps(data))
