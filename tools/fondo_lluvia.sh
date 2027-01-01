#!/bin/bash
# Fondo de lluvia: escena alejada (1600 px del original, 16:9) arriba y, debajo, el cielo lluvioso del lado derecho del mismo video.
# El original ya se repite sin corte: no fundir el final con el principio. Uso: fondo_lluvia.sh original.mp4 salida.mp4
python3 - <<'P'
import numpy as np
from PIL import Image
y=np.arange(1166)/1166; t=np.clip((y-.62)/.365,0,1); m=1-t*t*(3-2*t)
Image.fromarray((np.repeat(m[:,None],864,1)*255).astype('uint8')).save('/tmp/mask.png')
P
ffmpeg -v error -y -i "$1" -loop 1 -i /tmp/mask.png -filter_complex "[0:v]fps=30,split=2[a][b];[b]crop=972:2160:2300:0,scale=864:1920,eq=brightness=-0.02[bg];[a]crop=1600:2160:60:0,scale=864:1166:flags=lanczos,split=2[s1][s2];[s2]crop=864:62:0:0,vflip[top];[s1]format=yuva420p[sc];[1:v]format=gray[m];[sc][m]alphamerge[fg];[bg][fg]overlay=0:62:shortest=1[x];[x][top]overlay=0:0,format=yuv420p[v]" -map "[v]" -an -c:v libx264 -profile:v high -preset slow -crf 26 -g 60 -movflags +faststart "$2"
