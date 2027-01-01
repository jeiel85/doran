#!/usr/bin/env python3
"""만든 원본 PNG 를 design/art/source-1.0 에 무손실에 가까운 webp 로 넣는다. import_source.py <이름> <png>"""
import sys,os
from PIL import Image
d=os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))),'art/source-1.0'); os.makedirs(d,exist_ok=True)
for n,p in zip(sys.argv[1::2],sys.argv[2::2]):
    Image.open(p).convert('RGB').save(os.path.join(d,n+'.webp'),quality=95,method=6); print(n,os.path.getsize(os.path.join(d,n+'.webp'))//1024,'KB')
