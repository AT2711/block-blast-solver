import cv2 as cv
import numpy as np
from read import read

image=np.full((1100,640,3),(117,70,41),np.uint8)
cv.putText(image,'1234',(240,125),cv.FONT_HERSHEY_SIMPLEX,2,(255,255,255),4)
board=('10100010'+'00111000')*3+'10100010'+'00011000'
color=(40,174,249)
for i,v in enumerate(board):
    x,y=32+72*(i%8),195+72*(i//8)
    image[y:y+68,x:x+68]=color if v=='1' else (64,35,19)
blocks=['111/010','10/10/11','11/11']
for i,code in enumerate(blocks):
    for j,row in enumerate(code.split('/')):
        for k,c in enumerate(row):
            x,y=90+192*i+k*29,835+j*29
            if c=='1':
                image[y:y+27,x:x+27]=color
for w in [360,640,1080]:
    d=read(cv.resize(image,(w,round(w*1100/640))),ocr=w==640)
    print(w,d)
    assert d['board']==board and d['blocks']==blocks
    if w==640:
        assert d['score']==1234
image[800:,400:]=(117,70,41)
assert 2 in read(image,False)['empty']
print('Vision tests OK')
