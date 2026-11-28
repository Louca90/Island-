"""Build helper: writes pc/icon.ico (same drawing as the tray icon)."""
from PIL import Image, ImageDraw

size = 256
im = Image.new("RGBA", (size, size), (0, 0, 0, 0))
d = ImageDraw.Draw(im)
d.rounded_rectangle((8, 8, size - 8, size - 8), radius=size // 4, fill=(18, 18, 22, 255))
w, h = size * 0.62, size * 0.24
d.rounded_rectangle(((size - w) / 2, (size - h) / 2, (size + w) / 2, (size + h) / 2), radius=h / 2, fill=(30, 215, 96, 255))
im.save("pc/icon.ico", sizes=[(16, 16), (32, 32), (48, 48), (256, 256)])
