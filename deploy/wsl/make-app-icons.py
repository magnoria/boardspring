# 앱 아이콘 만들기: 여우 캐릭터(public/mascot/wave.webp)를 보라색 배경 위에 올린다
#   실행: python deploy/wsl/make-app-icons.py   (Pillow 필요)
#   그림을 바꾸면 휴대폰이 옛 아이콘을 계속 쓸 수 있으므로 파일 이름의 v1 도 올린다
#   (manifest.json, index.html 의 이름도 함께)
from pathlib import Path
from PIL import Image

PUBLIC = Path(__file__).resolve().parents[2] / 'src/main/reactapp/public'
SIZE = 1024
TOP, BOTTOM = (142, 114, 255), (58, 36, 150)


def background():
    column = Image.new('RGB', (1, SIZE))
    for y in range(SIZE):
        t = y / (SIZE - 1)
        column.putpixel((0, y), tuple(round(a + (b - a) * t) for a, b in zip(TOP, BOTTOM)))
    return column.resize((SIZE, SIZE))


def icon(height_ratio):
    # 그림이 허리에서 잘려 있으므로 아이콘 아래쪽에 붙인다
    fox = Image.open(PUBLIC / 'mascot/wave.webp').convert('RGBA')
    height = round(SIZE * height_ratio)
    fox = fox.resize((round(fox.width * height / fox.height), height), Image.LANCZOS)
    image = background()
    image.paste(fox, ((SIZE - fox.width) // 2, SIZE - fox.height), fox)
    return image


def save(image, name, size):
    image.resize((size, size), Image.LANCZOS).save(PUBLIC / 'icons' / name, optimize=True)


(PUBLIC / 'icons').mkdir(exist_ok=True)
normal = icon(0.9)
save(normal, 'app-v1-192.png', 192)
save(normal, 'app-v1-512.png', 512)
save(normal, 'apple-v1-180.png', 180)
# maskable: 안드로이드가 동그라미 등으로 잘라도 얼굴이 남도록 가운데 80% 원 안에 얼굴을 넣는다
save(icon(0.78), 'app-v1-maskable-512.png', 512)

# badge: 안드로이드 화면 맨 위 줄의 작은 표시. 색은 무시되고 모양만 쓰므로 얼굴 윤곽을 흰색으로 만든다
fox = Image.open(PUBLIC / 'mascot/wave.webp').convert('RGBA')
head = fox.crop((10, 0, 161, 136)).getchannel('A')
badge = Image.new('RGBA', (160, 160), (255, 255, 255, 0))
badge.paste(Image.new('RGBA', head.size, 'white'), ((160 - head.width) // 2, (160 - head.height) // 2), head)
save(badge, 'badge-v1-96.png', 96)
