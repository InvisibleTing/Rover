"""Dice qué pistas trae un MP4 (vide/soun), sin ffprobe."""
import re, sys
d = open(sys.argv[1], "rb").read()
print("  pistas:", [m.group(1).decode() for m in re.finditer(rb"hdlr.{8}(vide|soun)", d, re.S)], len(d), "bytes")
