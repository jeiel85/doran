#!/usr/bin/env python3
"""Pretendard 가변 글꼴에서 KS X 1001 한글 2,350자와 라틴·기호만 남긴다(SIL OFL 1.1, design/fonts/OFL-Pretendard.txt).
빠진 글자는 폰·브라우저의 기본 글꼴이 대신 그린다.   python design/make_font.py <PretendardVariable.ttf>"""
import sys, os
from fontTools import subset
from fontTools.ttLib import TTFont
ROOT=os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
hangul=[]
for hi in range(0xB0,0xC9):
    for lo in range(0xA1,0xFF):
        hangul.append(bytes([hi,lo]).decode('euc-kr'))
uni=[ord(c) for c in hangul]+list(range(0x20,0x7F))+list(range(0xA0,0x180))+list(range(0x2010,0x2040))+list(range(0x3131,0x318F))+\
    [0x20A9,0x20AC,0x2190,0x2191,0x2192,0x2193,0x2212,0x00D7,0x00F7,0x2248,0x2260,0x2264,0x2265,0x25CB,0x25CF,0x2713,0x300C,0x300D,0x300E,0x300F,0x3001,0x3002,0xFF5E]
for flavor,out in ((None,'android/app/src/main/res/font/pretendard.ttf'),('woff2','web/src/fonts/pretendard.woff2')):
    f=TTFont(sys.argv[1]); o=subset.Options(); o.layout_features=['kern','tnum','ccmp','locl','mark','mkmk','calt','case']; o.flavor=flavor; o.name_IDs=['*']; o.notdef_outline=True; o.hinting=False
    for r in f['name'].names:
        if r.nameID in (1,3,4,6,16,25): r.string='DoongjiSans' if r.nameID==6 else 'Doongji Sans'   # 고친 글꼴에는 원래 이름을 쓰지 않는다(OFL 예약 이름)
    s=subset.Subsetter(o); s.populate(unicodes=uni); s.subset(f); f.flavor=flavor; p=os.path.join(ROOT,out); os.makedirs(os.path.dirname(p),exist_ok=True); f.save(p)
    print(out,os.path.getsize(p)//1024,'KB',[ (a.axisTag,a.minValue,a.maxValue) for a in f['fvar'].axes], 'tnum' in {r.FeatureTag for r in f['GSUB'].table.FeatureList.FeatureRecord})
