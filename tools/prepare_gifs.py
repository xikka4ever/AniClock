"""Extract full composited frames without changing color, timing, or dimensions."""
from pathlib import Path
from PIL import Image
from functools import reduce
from math import gcd
import json
ROOT=Path(__file__).resolve().parents[1]
res=ROOT/'app/src/main/res'
assets=ROOT/'app/src/main/assets/digits'
for folder in ('drawable-nodpi', 'drawable', 'layout'):
    (res/folder).mkdir(parents=True,exist_ok=True)
stats={}
for digit in range(10):
    im=Image.open(assets/f'{digit}.gif')
    assert im.size==(45,100)
    durations=[]
    for frame in range(im.n_frames):
        im.seek(frame)
        name=f'digit_{digit}_frame_{frame}'
        im.convert('RGBA').save(res/'drawable-nodpi'/f'{name}.png')
        # Bitmap wrapper disables bilinear filtering for sharp pixel art.
        (res/'drawable'/f'pixel_{name}.xml').write_text(f'<bitmap xmlns:android="http://schemas.android.com/apk/res/android" android:src="@drawable/{name}" android:filter="false" android:antialias="false" />\n')
        durations.append(im.info.get('duration',100) or 100)
    step=100
    assert all(d%step==0 for d in durations)
    children=[]
    def image(frame):
        return f'<ImageView android:layout_width="match_parent" android:layout_height="match_parent" android:src="@drawable/pixel_digit_{digit}_frame_{frame}" android:scaleType="fitCenter" android:importantForAccessibility="no"/>'
    for frame,duration in enumerate(durations):
        children += [image(frame)]*(duration//step)
    (res/'layout'/f'digit_{digit}_animated.xml').write_text(f'<ViewFlipper xmlns:android="http://schemas.android.com/apk/res/android" android:layout_width="match_parent" android:layout_height="match_parent" android:autoStart="true" android:flipInterval="{step}">\n'+'\n'.join(children)+'\n</ViewFlipper>')
    (res/'layout'/f'digit_{digit}_static.xml').write_text(image(0).replace('<ImageView','<ImageView xmlns:android="http://schemas.android.com/apk/res/android"',1))
    stats[str(digit)]={'frames':im.n_frames,'durationMs':durations,'periodMs':sum(durations),'flipperIntervalMs':step,'flipperChildren':len(children)}
(ROOT/'tools'/'gif_info.json').write_text(json.dumps(stats,indent=2)+'\n')
preview = Image.new('RGBA',(216,108),'#161921')
for i,digit in enumerate([1,7,1,0]):
    im=Image.open(assets/f'{digit}.gif').convert('RGBA')
    preview.alpha_composite(im,(9+45*i+(18 if i>=2 else 0),4))
from PIL import ImageDraw
draw=ImageDraw.Draw(preview)
draw.rectangle((103,43,108,48), fill='white')
draw.rectangle((103,58,108,63), fill='white')
preview.resize((648,324),Image.Resampling.NEAREST).save(res/'drawable-nodpi'/'widget_preview.png')
