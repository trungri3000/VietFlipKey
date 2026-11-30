"""Vẽ bộ GIF sticker riêng cho VietFlipKey (nhân vật tròn "Bánh Bao" tự thiết kế).

Mỗi sticker: thẻ bo góc 200x200, nhân vật ở giữa, chữ tiếng Việt bên dưới, 12 khung hình.
Chạy: python3 make_gifs.py <thư mục đầu ra>
"""
import math
import os
import sys

from PIL import Image, ImageDraw, ImageFont

S = 200          # kích thước cuối
SS = 2           # vẽ gấp đôi rồi thu nhỏ cho mượt
W = S * SS
FRAMES = 12
FONT = "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf"
SKIN = (255, 214, 102)
SKIN_DARK = (240, 180, 60)
INK = (60, 40, 30)


def font(px):
    return ImageFont.truetype(FONT, px * SS)


def card(bg):
    im = Image.new("RGBA", (W, W), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    d.rounded_rectangle([4 * SS, 4 * SS, W - 4 * SS, W - 4 * SS], radius=36 * SS, fill=bg)
    return im, d


def caption(d, text, color=(255, 255, 255), y=168):
    f = font(22)
    tw = d.textlength(text, font=f)
    x = (W - tw) / 2
    # viền chữ cho dễ đọc
    for dx in (-3, 0, 3):
        for dy in (-3, 0, 3):
            d.text((x + dx, y * SS - 13 * SS + dy), text, font=f, fill=INK)
    d.text((x, y * SS - 13 * SS), text, font=f, fill=color)


def face(d, cx, cy, r, eyes="dot", mouth="smile", blush=True, color=SKIN):
    s = SS
    d.ellipse([cx - r, cy - r, cx + r, cy + r], fill=color, outline=SKIN_DARK, width=3 * s)
    ex, ey, er = r * 0.38, cy - r * 0.15, r * 0.11
    for sx in (-1, 1):
        x = cx + sx * ex
        if eyes == "dot":
            d.ellipse([x - er, ey - er, x + er, ey + er], fill=INK)
        elif eyes == "happy":
            d.arc([x - er * 1.6, ey - er, x + er * 1.6, ey + er * 1.8], 200, 340, fill=INK, width=4 * s)
        elif eyes == "closed":
            d.line([x - er * 1.4, ey + er * 0.4, x + er * 1.4, ey + er * 0.4], fill=INK, width=4 * s)
        elif eyes == "angry":
            d.ellipse([x - er, ey - er * 0.5, x + er, ey + er * 1.2], fill=INK)
            d.line([x - er * 1.8 * sx, ey - er * 2.2, x + er * 1.2 * sx, ey - er * 0.9], fill=INK, width=5 * s)
        elif eyes == "big":
            d.ellipse([x - er * 1.6, ey - er * 1.6, x + er * 1.6, ey + er * 1.6], fill=(255, 255, 255), outline=INK, width=3 * s)
            d.ellipse([x - er * 0.8, ey - er * 0.8, x + er * 0.8, ey + er * 0.8], fill=INK)
        elif eyes == "heart":
            heart(d, x, ey, er * 2.2, (230, 40, 80))
        elif eyes == "sad":
            d.ellipse([x - er, ey - er, x + er, ey + er], fill=INK)
            d.line([x - er * 1.6 * sx, ey - er * 1.6, x + er * 1.4 * sx, ey - er * 2.4], fill=INK, width=4 * s)
        elif eyes == "glasses":
            pass
    if eyes == "glasses":
        gy = ey
        for sx in (-1, 1):
            x = cx + sx * ex
            d.rounded_rectangle([x - er * 2.4, gy - er * 1.4, x + er * 2.4, gy + er * 1.6], radius=er, fill=(20, 20, 30))
        d.line([cx - ex + er * 2.4, gy, cx + ex - er * 2.4, gy], fill=(20, 20, 30), width=5 * s)
    my = cy + r * 0.32
    mw = r * 0.32
    if mouth == "smile":
        d.arc([cx - mw, my - mw * 0.7, cx + mw, my + mw * 0.7], 20, 160, fill=INK, width=4 * s)
    elif mouth == "open":
        d.chord([cx - mw, my - mw * 0.6, cx + mw, my + mw * 0.9], 0, 180, fill=(170, 50, 60), outline=INK, width=3 * s)
    elif mouth == "o":
        d.ellipse([cx - mw * 0.45, my - mw * 0.3, cx + mw * 0.45, my + mw * 0.6], fill=(170, 50, 60), outline=INK, width=3 * s)
    elif mouth == "sad":
        d.arc([cx - mw, my, cx + mw, my + mw * 1.2], 200, 340, fill=INK, width=4 * s)
    elif mouth == "flat":
        d.line([cx - mw * 0.7, my + mw * 0.2, cx + mw * 0.7, my + mw * 0.2], fill=INK, width=4 * s)
    elif mouth == "kiss":
        heart(d, cx + mw * 0.2, my + mw * 0.2, mw * 0.8, (230, 60, 100))
    if blush:
        for sx in (-1, 1):
            bx = cx + sx * r * 0.62
            d.ellipse([bx - r * 0.14, my - r * 0.12, bx + r * 0.14, my + r * 0.04], fill=(255, 150, 150))


def heart(d, x, y, size, color):
    r = size / 2
    d.ellipse([x - r, y - r * 0.8, x, y + r * 0.2], fill=color)
    d.ellipse([x, y - r * 0.8, x + r, y + r * 0.2], fill=color)
    d.polygon([(x - r * 0.98, y - r * 0.2), (x + r * 0.98, y - r * 0.2), (x, y + r * 1.1)], fill=color)


def sparkle(d, x, y, size, color=(255, 255, 255)):
    d.polygon([(x, y - size), (x + size * 0.25, y), (x, y + size), (x - size * 0.25, y)], fill=color)
    d.polygon([(x - size, y), (x, y + size * 0.25), (x + size, y), (x, y - size * 0.25)], fill=color)


def t(i):
    return i / FRAMES * 2 * math.pi


C = W // 2
CY = 82 * SS
R = 56 * SS


def st_chao(i, d):
    face(d, C, CY, R, "happy", "open")
    a = math.sin(t(i)) * 25
    hx, hy = C + R * 1.05, CY + R * 0.1
    ang = math.radians(-60 + a)
    ex, ey = hx + math.cos(ang) * 40 * SS, hy + math.sin(ang) * 40 * SS
    d.line([hx, hy, ex, ey], fill=SKIN_DARK, width=12 * SS)
    d.ellipse([ex - 14 * SS, ey - 14 * SS, ex + 14 * SS, ey + 14 * SS], fill=SKIN, outline=SKIN_DARK, width=3 * SS)


def st_hihi(i, d):
    dy = abs(math.sin(t(i))) * -14 * SS
    face(d, C, CY + dy + 7 * SS, R, "happy", "open")
    for k, (x, y) in enumerate([(40, 40), (160, 50)]):
        if (i + k * 3) % 6 < 4:
            d.text((x * SS, y * SS + dy), "ha", font=font(18), fill=(255, 255, 255))


def st_yeu(i, d):
    sc = 1 + 0.18 * abs(math.sin(t(i)))
    face(d, C, CY, R, "heart", "smile")
    for k in range(3):
        p = ((i + k * 4) % FRAMES) / FRAMES
        heart(d, (50 + k * 50) * SS, (130 - p * 110) * SS, 18 * SS * sc, (255, 80, 120))


def st_camon(i, d):
    tilt = math.sin(t(i)) * 8 * SS
    face(d, C, CY + abs(tilt), R, "closed", "smile")
    for k, (x, y) in enumerate([(35, 35), (165, 45), (150, 130), (45, 125)]):
        if (i + k * 3) % 6 < 3:
            sparkle(d, x * SS, y * SS, 10 * SS, (255, 255, 210))


def st_ok(i, d):
    face(d, C - 22 * SS, CY + 4 * SS, R * 0.85, "happy", "smile")
    bounce = abs(math.sin(t(i))) * -10 * SS
    x, y, r = C + 52 * SS, CY - 22 * SS + bounce, 24 * SS
    d.ellipse([x - r, y - r, x + r, y + r], fill=(40, 200, 90), outline=(255, 255, 255), width=4 * SS)
    f = font(17)
    tw = d.textlength("OK", font=f)
    d.text((x - tw / 2, y - 11 * SS), "OK", font=f, fill=(255, 255, 255))


def st_buon(i, d):
    face(d, C, CY, R, "sad", "sad", blush=False, color=(180, 210, 255))
    for k, sx in enumerate((-1, 1)):
        p = ((i + k * 6) % FRAMES) / FRAMES
        x = C + sx * R * 0.38
        y = CY + R * 0.05 + p * 60 * SS
        d.ellipse([x - 6 * SS, y - 8 * SS, x + 6 * SS, y + 8 * SS], fill=(80, 160, 255))


def st_gian(i, d):
    sx = math.sin(t(i) * 2) * 5 * SS
    face(d, C + sx, CY, R, "angry", "flat", blush=False, color=(255, 120, 100))
    if i % 4 < 2:
        x, y = C + R * 0.9, CY - R * 0.9
        for a in range(4):
            ang = math.radians(45 + a * 90)
            d.line([x, y, x + math.cos(ang) * 14 * SS, y + math.sin(ang) * 14 * SS], fill=(200, 0, 0), width=5 * SS)


def st_ngungon(i, d):
    face(d, C, CY + 6 * SS, R, "closed", "flat", color=(255, 230, 160))
    for k in range(3):
        p = ((i + k * 4) % FRAMES) / FRAMES
        d.text(((120 + k * 18 + p * 20) * SS, (60 - k * 18 - p * 25) * SS), "z", font=font(16 + k * 4), fill=(255, 255, 255))


def st_doi(i, d):
    face(d, C, CY - 10 * SS, R * 0.85, "big", "o")
    bx, by = C, CY + 40 * SS
    d.chord([bx - 44 * SS, by - 30 * SS, bx + 44 * SS, by + 30 * SS], 0, 180, fill=(255, 255, 255), outline=INK, width=3 * SS)
    for k in range(3):
        off = math.sin(t(i) + k) * 5 * SS
        x = bx - 20 * SS + k * 20 * SS
        d.arc([x - 6 * SS + off, by - 45 * SS, x + 6 * SS + off, by - 25 * SS], 90, 270, fill=(255, 255, 255), width=3 * SS)


def st_dangtoi(i, d):
    x = C - 30 * SS + (i % FRAMES) * 5 * SS
    face(d, x, CY, R * 0.85, "dot", "open")
    for k in range(3):
        d.line([x - R - (10 + k * 10) * SS, CY - 20 * SS + k * 20 * SS, x - R - (30 + k * 10) * SS, CY - 20 * SS + k * 20 * SS],
               fill=(255, 255, 255), width=4 * SS)


def st_wow(i, d):
    sc = 1 + 0.12 * abs(math.sin(t(i) * 2))
    face(d, C, CY, int(R * sc), "big", "o")
    for a in range(8):
        ang = math.radians(a * 45 + i * 6)
        r1, r2 = R * 1.25, R * 1.5
        d.line([C + math.cos(ang) * r1, CY + math.sin(ang) * r1, C + math.cos(ang) * r2, CY + math.sin(ang) * r2],
               fill=(255, 255, 255), width=4 * SS)


def st_anmung(i, d):
    dy = abs(math.sin(t(i))) * -10 * SS
    face(d, C, CY + dy, R, "happy", "open")
    colors = [(255, 90, 90), (90, 200, 255), (255, 220, 60), (120, 230, 120), (220, 120, 255)]
    for k in range(10):
        x = (20 + (k * 37) % 170) * SS
        y = ((k * 23 + i * 9) % 150 + 10) * SS
        d.rectangle([x, y, x + 8 * SS, y + 4 * SS], fill=colors[k % 5])


def st_xinloi(i, d):
    face(d, C, CY + 4 * SS, R, "closed", "sad")
    p = (i % FRAMES) / FRAMES
    x, y = C + R * 0.75, CY - R * 0.6 + p * 20 * SS
    d.ellipse([x - 7 * SS, y - 4 * SS, x + 7 * SS, y + 14 * SS], fill=(120, 190, 255))
    d.polygon([(x - 6 * SS, y + 2 * SS), (x + 6 * SS, y + 2 * SS), (x, y - 12 * SS)], fill=(120, 190, 255))


def st_oknhe(i, d):
    dy = math.sin(t(i) * 2) * 8 * SS
    face(d, C, CY + dy, R, "happy", "smile")
    x, y = C + 62 * SS, 40 * SS
    d.line([x - 14 * SS, y, x - 4 * SS, y + 12 * SS], fill=(40, 200, 90), width=7 * SS)
    d.line([x - 4 * SS, y + 12 * SS, x + 16 * SS, y - 12 * SS], fill=(40, 200, 90), width=7 * SS)


def st_honne(i, d):
    face(d, C, CY, R, "closed", "kiss")
    for k in range(3):
        p = ((i + k * 4) % FRAMES) / FRAMES
        heart(d, (C / SS + 30 + p * 40) * SS, (CY / SS + 10 - p * 60 - k * 4) * SS, (12 + p * 10) * SS, (255, 70, 110))


def st_chill(i, d):
    face(d, C, CY, R, "glasses", "smile")
    if i % 6 < 3:
        sparkle(d, C + R * 0.55, CY - R * 0.35, 9 * SS)


STICKERS = [
    ("chao", "Chào nha!", (86, 160, 255), st_chao),
    ("hihi", "Hihi", (255, 140, 60), st_hihi),
    ("yeu", "Yêu lắm", (255, 100, 150), st_yeu),
    ("camon", "Cảm ơn", (120, 200, 120), st_camon),
    ("ok", "OK luôn", (70, 190, 170), st_ok),
    ("buon", "Buồn ghê", (110, 130, 200), st_buon),
    ("gian", "Giận rồi", (230, 80, 70), st_gian),
    ("ngungon", "Ngủ ngon", (80, 80, 160), st_ngungon),
    ("doi", "Đói quá", (240, 160, 60), st_doi),
    ("dangtoi", "Đang tới", (60, 170, 230), st_dangtoi),
    ("wow", "Wow!", (170, 100, 230), st_wow),
    ("anmung", "Ăn mừng", (255, 120, 120), st_anmung),
    ("xinloi", "Xin lỗi", (150, 160, 180), st_xinloi),
    ("oknhe", "Ok nhé", (90, 200, 120), st_oknhe),
    ("honne", "Hôn nè", (255, 130, 170), st_honne),
    ("chill", "Chill", (60, 200, 220), st_chill),
]


def render(name, text, bg, fn, out):
    frames = []
    for i in range(FRAMES):
        im, d = card(bg)
        fn(i, d)
        caption(d, text)
        im = im.resize((S, S), Image.LANCZOS)
        # Nền trong suốt ở góc: alpha cứng để GIF giữ được trong suốt
        alpha = im.getchannel("A").point(lambda a: 255 if a > 128 else 0)
        rgb = Image.new("RGB", im.size, (255, 255, 255))
        rgb.paste(im, mask=im.getchannel("A"))
        p = rgb.quantize(colors=127, method=Image.MEDIANCUT)
        pal = p.getpalette()[:127 * 3] + [0, 255, 0]
        p.putpalette(pal + [0] * (768 - len(pal)))
        px = p.load()
        am = alpha.load()
        for y in range(S):
            for x in range(S):
                if am[x, y] == 0:
                    px[x, y] = 127
        frames.append(p)
    path = os.path.join(out, name + ".gif")
    frames[0].save(path, save_all=True, append_images=frames[1:], duration=90, loop=0,
                   transparency=127, disposal=2, optimize=False)
    return path


if __name__ == "__main__":
    out = sys.argv[1]
    os.makedirs(out, exist_ok=True)
    for name, text, bg, fn in STICKERS:
        p = render(name, text, bg, fn, out)
        print(p, os.path.getsize(p))
